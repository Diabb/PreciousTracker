package com.diabb.precioustracker.mobile.core.update

import android.content.Context
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.shared.protocol.WearProtocol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
)

data class GitHubReleaseInfo(
    val tagName: String,
    val htmlUrl: String,
    val asset: GitHubReleaseAsset?,
)

sealed interface ReleaseCheckResult {
    data class Available(val release: GitHubReleaseInfo) : ReleaseCheckResult

    data object NetworkError : ReleaseCheckResult

    data object NoReleaseFound : ReleaseCheckResult
}

sealed interface ReleaseDownloadResult {
    data class Downloaded(val file: File, val fileSha256: String, val sizeBytes: Long) : ReleaseDownloadResult

    data object TooLarge : ReleaseDownloadResult

    data object Failed : ReleaseDownloadResult
}

interface ReleaseUpdateClient {
    suspend fun fetchLatestRelease(): ReleaseCheckResult

    suspend fun downloadAsset(asset: GitHubReleaseAsset, onProgress: (Float) -> Unit): ReleaseDownloadResult
}

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
)

@Singleton
class GitHubReleaseClient @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ReleaseUpdateClient {
    private val stagingDir: File
        get() = File(context.cacheDir, UPDATE_CACHE_DIR).apply { mkdirs() }

    private val stagedFile: File
        get() = File(stagingDir, STAGED_APK_NAME)

    override suspend fun fetchLatestRelease(): ReleaseCheckResult = withContext(ioDispatcher) {
        try {
            val connection = openHttpsConnection(LATEST_RELEASE_URL, ACCEPT_GITHUB_JSON)
            try {
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) return@withContext ReleaseCheckResult.NoReleaseFound
                if (code !in HTTP_OK_RANGE) return@withContext ReleaseCheckResult.NetworkError
                val body = connection.inputStream.use { stream ->
                    readBoundedText(stream, MAX_JSON_BYTES)
                } ?: return@withContext ReleaseCheckResult.NetworkError
                val info = parseReleaseJson(body) ?: return@withContext ReleaseCheckResult.NoReleaseFound
                ReleaseCheckResult.Available(info)
            } finally {
                connection.disconnect()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Timber.w(error, "Failed to check latest GitHub release")
            ReleaseCheckResult.NetworkError
        }
    }

    override suspend fun downloadAsset(asset: GitHubReleaseAsset, onProgress: (Float) -> Unit): ReleaseDownloadResult = withContext(ioDispatcher) {
        if (!isAllowedDownloadUrl(asset.downloadUrl)) return@withContext ReleaseDownloadResult.Failed
        if (asset.sizeBytes > WearProtocol.MAX_APK_TRANSFER_BYTES) return@withContext ReleaseDownloadResult.TooLarge
        val target = stagedFile
        try {
            val connection = openHttpsConnection(asset.downloadUrl, ACCEPT_OCTET_STREAM)
            try {
                if (connection.responseCode !in HTTP_OK_RANGE) return@withContext ReleaseDownloadResult.Failed
                val expectedBytes = connection.contentLengthLong.takeIf { it > 0L } ?: asset.sizeBytes
                if (expectedBytes > WearProtocol.MAX_APK_TRANSFER_BYTES) return@withContext ReleaseDownloadResult.TooLarge
                val result = connection.inputStream.use { input ->
                    downloadBounded(input, target, expectedBytes, WearProtocol.MAX_APK_TRANSFER_BYTES.toLong(), onProgress)
                }
                if (result == null) {
                    target.delete()
                }
                result ?: ReleaseDownloadResult.Failed
            } finally {
                connection.disconnect()
            }
        } catch (error: CancellationException) {
            target.delete()
            throw error
        } catch (error: Exception) {
            target.delete()
            Timber.w(error, "Failed to download release APK asset")
            ReleaseDownloadResult.Failed
        }
    }

    private suspend fun downloadBounded(
        input: InputStream,
        target: File,
        expectedBytes: Long,
        maxBytes: Long,
        onProgress: (Float) -> Unit,
    ): ReleaseDownloadResult? {
        target.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        var lastPercent = -1
        FileOutputStream(target).use { output ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    return ReleaseDownloadResult.TooLarge
                }
                digest.update(buffer, 0, read)
                output.write(buffer, 0, read)
                if (expectedBytes > 0L) {
                    val progress = (total.toFloat() / expectedBytes).coerceIn(0f, 1f)
                    val percent = (progress * PERCENT_SCALE).toInt()
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(progress)
                    }
                }
            }
            output.flush()
        }
        if (total <= 0L) return null
        val sha256 = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        return ReleaseDownloadResult.Downloaded(target, sha256, total)
    }

    private fun openHttpsConnection(urlString: String, acceptHeader: String): HttpURLConnection {
        val url = URL(urlString)
        require(url.protocol.equals("https", ignoreCase = true)) { "Only HTTPS URLs are allowed" }
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", acceptHeader)
            setRequestProperty("User-Agent", USER_AGENT)
        }
    }

    private fun readBoundedText(input: InputStream, maxBytes: Int): String? {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/Diabb/PreciousTracker/releases/latest"
        private const val UPDATE_CACHE_DIR = "watch_update"
        private const val STAGED_APK_NAME = "staged.apk"
        private const val ACCEPT_GITHUB_JSON = "application/vnd.github+json"
        private const val ACCEPT_OCTET_STREAM = "application/octet-stream"
        private const val USER_AGENT = "PreciousTracker-Phone"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val COPY_BUFFER_BYTES = 16 * 1024
        private const val MAX_JSON_BYTES = 512 * 1024
        private const val PERCENT_SCALE = 100
        private val HTTP_OK_RANGE = 200..299

        internal fun parseReleaseJson(rawJson: String): GitHubReleaseInfo? = runCatching {
            val dto = WearProtocol.JsonFormat.decodeFromString(GitHubReleaseDto.serializer(), rawJson)
            if (dto.tagName.isBlank()) return@runCatching null
            val apkAssets = dto.assets
                .filter { it.name.endsWith(".apk", ignoreCase = true) && isAllowedDownloadUrl(it.browserDownloadUrl) }
            val chosen = apkAssets.firstOrNull {
                it.name.contains("wear", ignoreCase = true) || it.name.contains("watch", ignoreCase = true)
            } ?: apkAssets.firstOrNull()
            GitHubReleaseInfo(
                tagName = dto.tagName,
                htmlUrl = dto.htmlUrl,
                asset = chosen?.let {
                    GitHubReleaseAsset(
                        name = it.name,
                        downloadUrl = it.browserDownloadUrl,
                        sizeBytes = it.size,
                    )
                },
            )
        }.getOrNull()

        internal fun isAllowedDownloadUrl(rawUrl: String): Boolean {
            val uri = runCatching { URL(rawUrl) }.getOrNull() ?: return false
            if (!uri.protocol.equals("https", ignoreCase = true)) return false
            val host = uri.host.lowercase()
            return host == "github.com" || host == "api.github.com" || host.endsWith(".githubusercontent.com")
        }
    }
}
