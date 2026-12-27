package com.diabb.precioustracker.core.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

internal data class TextCandidate(val content: String, val modifiedEpochMs: Long)

internal class BackupFileStore(private val context: Context, private val maxImportBytes: Int = DEFAULT_MAX_IMPORT_BYTES) {
    fun saveText(fileName: String, mimeType: String, content: String, prefix: String, suffix: String): Boolean {
        val mediaSaved = saveToMediaStore(fileName, mimeType, content, prefix, suffix)
        val localSaved = saveToLocalExports(fileName, content, prefix, suffix)
        return mediaSaved || localSaved
    }

    fun readLatestText(prefix: String, suffix: String): String? {
        val mediaCandidate = readLatestFromMediaStore(prefix, suffix)
        val localCandidate = readLatestFromLocalExports(prefix, suffix)
        return listOfNotNull(mediaCandidate, localCandidate)
            .maxByOrNull { it.modifiedEpochMs }
            ?.content
    }

    fun deleteAllExportFiles() {
        deleteFromMediaStore()
        deleteFromLocalExports()
    }

    private fun saveToMediaStore(fileName: String, mimeType: String, content: String, prefix: String, suffix: String): Boolean {
        val resolver = context.contentResolver
        val pendingValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/$BACKUP_FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching {
            resolver.insert(MediaStore.Files.getContentUri("external"), pendingValues)
        }.onFailure { Timber.w(it, "MediaStore insert failed") }.getOrNull() ?: return false

        val saved = runCatching {
            val stream = resolver.openOutputStream(uri) ?: error("Null output stream for $uri")
            stream.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val publishedValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, publishedValues, null, null)
            true
        }.onFailure { error ->
            Timber.w(error, "MediaStore backup write failed; falling back to app external files")
            runCatching { resolver.delete(uri, null, null) }
        }.getOrDefault(false)

        if (saved) {
            pruneOldMediaStoreExports(prefix, suffix)
        }
        return saved
    }

    private fun pruneOldMediaStoreExports(prefix: String, suffix: String) {
        runCatching {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(MediaStore.MediaColumns._ID)
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
            val selectionArgs = arrayOf("$prefix%$suffix")
            val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC, ${MediaStore.MediaColumns._ID} DESC"
            val idsToDelete = mutableListOf<Long>()
            context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                var index = 0
                while (cursor.moveToNext()) {
                    if (index >= MAX_EXPORTS_PER_FORMAT) {
                        idsToDelete.add(cursor.getLong(idCol))
                    }
                    index++
                }
            }
            idsToDelete.forEach { id ->
                val uri = ContentUris.withAppendedId(collection, id)
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
        }.onFailure { Timber.w(it, "MediaStore prune failed") }
    }

    private fun saveToLocalExports(fileName: String, content: String, prefix: String, suffix: String): Boolean = runCatching {
        val baseDir = context.getExternalFilesDir(null) ?: error("External files dir unavailable")
        val dir = File(baseDir, EXPORTS_DIR_NAME)
        check(dir.exists() || dir.mkdirs()) { "Unable to create exports directory" }
        check(dir.isDirectory) { "Exports path is not a directory" }
        val target = File(dir, fileName)
        val temp = File(dir, "$fileName.tmp")
        runCatching {
            FileOutputStream(temp).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (!temp.renameTo(target)) {
                // Fallback for non-POSIX filesystems (e.g., Windows JVM tests) where renameTo fails over an existing target.
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
            }
        }.onFailure {
            runCatching { temp.delete() }
        }.getOrThrow()
        pruneOldLocalExports(dir, prefix, suffix)
        true
    }.onFailure { Timber.w(it, "Local export copy failed") }.getOrDefault(false)

    private fun pruneOldLocalExports(dir: File, prefix: String, suffix: String) {
        dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(suffix) }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            ?.drop(MAX_EXPORTS_PER_FORMAT)
            ?.forEach { old -> runCatching { old.delete() } }
    }

    private fun readLatestFromLocalExports(prefix: String, suffix: String): TextCandidate? {
        val candidates = listOfNotNull(
            context.getExternalFilesDir(null)?.let { File(it, EXPORTS_DIR_NAME) },
            context.getExternalFilesDir(null),
        )
        return candidates
            .flatMap { dir -> dir.listFiles()?.toList().orEmpty() }
            .filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(suffix) && it.length() in 1L..maxImportBytes.toLong() }
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            .firstNotNullOfOrNull { file ->
                runCatching { file.inputStream().use(::readBoundedUtf8) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { TextCandidate(content = it, modifiedEpochMs = file.lastModified()) }
            }
    }

    private fun readLatestFromMediaStore(prefix: String, suffix: String): TextCandidate? = runCatching {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.SIZE,
        )
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        val selectionArgs = arrayOf("$prefix%$suffix")
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC, ${MediaStore.MediaColumns._ID} DESC"
        var found: TextCandidate? = null
        context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            while (cursor.moveToNext() && found == null) {
                val reportedSize = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                if (reportedSize <= maxImportBytes.toLong()) {
                    val id = cursor.getLong(idCol)
                    val modifiedEpochMs = cursor.getLong(dateCol) * MILLIS_PER_SECOND
                    val uri = ContentUris.withAppendedId(collection, id)
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)?.use(::readBoundedUtf8)
                    }.getOrNull()
                    if (!text.isNullOrBlank()) {
                        found = TextCandidate(content = text, modifiedEpochMs = modifiedEpochMs)
                    }
                }
            }
        }
        found
    }.onFailure { Timber.w(it, "MediaStore query failed") }.getOrNull()

    private fun readBoundedUtf8(input: InputStream): String? {
        val buffer = ByteArray(IO_BUFFER_BYTES)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxImportBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun deleteFromMediaStore() {
        runCatching {
            val collection = MediaStore.Files.getContentUri("external")
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            val selectionArgs = arrayOf("precious_%.json", "precious_%.csv")
            context.contentResolver.delete(collection, selection, selectionArgs)
        }.onFailure { Timber.w(it, "MediaStore backup deletion failed") }
    }

    private fun deleteFromLocalExports() {
        runCatching {
            val baseDir = context.getExternalFilesDir(null) ?: return
            File(baseDir, EXPORTS_DIR_NAME).deleteRecursively()
            baseDir.listFiles()
                ?.filter {
                    it.isFile &&
                        it.name.startsWith("precious_") &&
                        (it.name.endsWith(".json") || it.name.endsWith(".csv"))
                }
                ?.forEach { old -> runCatching { old.delete() } }
        }.onFailure { Timber.w(it, "Local export deletion failed") }
    }

    companion object {
        internal const val DEFAULT_MAX_IMPORT_BYTES = 2 * 1024 * 1024
        private const val BACKUP_FOLDER = "PreciousTracker"
        private const val EXPORTS_DIR_NAME = "exports"
        private const val MAX_EXPORTS_PER_FORMAT = 5
        private const val IO_BUFFER_BYTES = 8_192
        private const val MILLIS_PER_SECOND = 1_000L
    }
}
