package com.diabb.precioustracker.feature.update

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.domain.WatchUpdateValidation
import com.diabb.precioustracker.surfaces.update.WatchAppInfoProvider
import com.diabb.precioustracker.surfaces.update.WatchInstallFeedback
import com.diabb.precioustracker.surfaces.update.WatchUpdateManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class WatchUpdateActivity : ComponentActivity() {
    @Inject
    lateinit var watchUpdateManager: WatchUpdateManager

    @Inject
    lateinit var appInfoProvider: WatchAppInfoProvider

    private var currentVersion by mutableStateOf("")
    private var pendingApk by mutableStateOf<StagedApkInfo?>(null)
    private var canInstall by mutableStateOf(false)
    private var canPostNotif by mutableStateOf(true)
    private var installErrorRes by mutableStateOf<Int?>(null)
    private var isInstalling by mutableStateOf(false)
    private var isLoading by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                watchUpdateManager.installFeedback.collect { feedback ->
                    if (feedback != null) {
                        isInstalling = false
                        installErrorRes = mapFeedbackErrorRes(feedback)
                        if (feedback is WatchInstallFeedback.Success) {
                            pendingApk = null
                        }
                        watchUpdateManager.consumeInstallFeedback()
                    }
                }
            }
        }
        refreshState()
        setContent {
            PreciousTheme {
                WatchUpdateScreen(
                    state = WatchUpdateScreenState(
                        currentVersion = currentVersion,
                        pendingApk = pendingApk,
                        canInstall = canInstall,
                        canPostNotif = canPostNotif,
                        isLoading = isLoading,
                        isInstalling = isInstalling,
                        installErrorRes = installErrorRes,
                    ),
                    onAuthorizeClick = ::openUnknownSourcesSettings,
                    onInstallClick = ::startInstall,
                    onDismissClick = {
                        watchUpdateManager.clearPendingUpdate()
                        finish()
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isInstalling = false
        refreshState()
    }

    private fun startInstall() {
        if (isInstalling) return
        isInstalling = true
        installErrorRes = null
        lifecycleScope.launch {
            val started = withContext(Dispatchers.IO) {
                watchUpdateManager.launchPackageInstaller()
            }
            if (!started) {
                installErrorRes = R.string.watch_update_failed
                isInstalling = false
            }
            // Keep Activity alive so Android 12+ BAL rules allow WatchUpdateResultReceiver
            // to launch the system PackageInstaller confirmation prompt.
        }
    }

    private fun refreshState() {
        lifecycleScope.launch {
            val (version, apk, installAllowed, notifAllowed) = withContext(Dispatchers.IO) {
                val info = appInfoProvider.currentAppInfo()
                UpdateSnapshot(
                    currentVersion = info.versionName,
                    pendingApk = watchUpdateManager.inspectPendingApk(),
                    canInstall = watchUpdateManager.canRequestPackageInstalls(),
                    canPostNotif = watchUpdateManager.canPostNotifications(),
                )
            }
            currentVersion = version
            pendingApk = apk
            canInstall = installAllowed
            canPostNotif = notifAllowed
            isLoading = false
        }
    }

    private fun openUnknownSourcesSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.fromParts("package", packageName, null),
            )
            startActivity(intent)
        }.onFailure {
            installErrorRes = R.string.watch_update_failed
        }
    }

    private fun mapFeedbackErrorRes(feedback: WatchInstallFeedback): Int? = when (feedback) {
        WatchInstallFeedback.Success -> null
        WatchInstallFeedback.Cancelled -> R.string.watch_update_err_cancelled
        WatchInstallFeedback.StorageFull -> R.string.watch_update_err_storage
        WatchInstallFeedback.Incompatible -> R.string.watch_update_err_incompatible
        WatchInstallFeedback.Blocked -> R.string.watch_update_err_blocked
        is WatchInstallFeedback.Failed -> R.string.watch_update_failed
    }

    private data class UpdateSnapshot(val currentVersion: String, val pendingApk: StagedApkInfo?, val canInstall: Boolean, val canPostNotif: Boolean)
}

internal data class WatchUpdateScreenState(
    val currentVersion: String,
    val pendingApk: StagedApkInfo?,
    val canInstall: Boolean,
    val canPostNotif: Boolean,
    val isLoading: Boolean,
    val isInstalling: Boolean,
    val installErrorRes: Int?,
)

@Composable
internal fun WatchUpdateScreen(state: WatchUpdateScreenState, onAuthorizeClick: () -> Unit, onInstallClick: () -> Unit, onDismissClick: () -> Unit) {
    val currentVersion = state.currentVersion
    val pendingApk = state.pendingApk
    val canInstall = state.canInstall
    val canPostNotif = state.canPostNotif
    val isLoading = state.isLoading
    val isInstalling = state.isInstalling
    val installErrorRes = state.installErrorRes
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = columnState,
        scrollIndicator = { ScrollIndicator(state = columnState) },
        edgeButton = {
            if (!isLoading && pendingApk != null) {
                val primaryLabelRes = if (canInstall) R.string.watch_update_install else R.string.watch_update_authorize
                val primaryAction = if (canInstall) onInstallClick else onAuthorizeClick
                EdgeButton(
                    onClick = primaryAction,
                    enabled = !canInstall || !isInstalling,
                    buttonSize = EdgeButtonSize.Small,
                    modifier = Modifier.scrollable(
                        columnState,
                        orientation = Orientation.Vertical,
                        reverseDirection = true,
                        overscrollEffect = rememberOverscrollEffect(),
                    ),
                ) {
                    Text(
                        text = stringResource(primaryLabelRes),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item(key = "update_header", contentType = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.watch_update_title),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (isLoading) {
                item(key = "update_loading", contentType = "text") {
                    Text(
                        text = stringResource(R.string.watch_update_checking),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    )
                }
            } else if (pendingApk == null) {
                item(key = "update_empty", contentType = "text") {
                    Text(
                        text = stringResource(R.string.watch_update_none),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    )
                }
            } else {
                item(key = "update_versions", contentType = "text") {
                    Text(
                        text = stringResource(R.string.watch_update_versions, currentVersion, pendingApk.versionName),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    )
                }
                item(key = "update_meta", contentType = "text") {
                    Text(
                        text = stringResource(
                            R.string.watch_update_meta,
                            pendingApk.versionCode,
                            WatchUpdateValidation.sizeInMiB(pendingApk.sizeBytes),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    )
                }
                if (!canPostNotif) {
                    item(key = "update_notif_hint", contentType = "text") {
                        Text(
                            text = stringResource(R.string.watch_update_notif_disabled_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                    }
                }
                if (!canInstall) {
                    item(key = "update_permission_hint", contentType = "text") {
                        Text(
                            text = stringResource(R.string.watch_update_permission_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                    }
                }
                if (installErrorRes != null) {
                    item(key = "update_failed", contentType = "text") {
                        Text(
                            text = stringResource(installErrorRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                    }
                }
                item(key = "update_dismiss", contentType = "action") {
                    FilledTonalButton(
                        onClick = onDismissClick,
                        enabled = !isInstalling,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    ) {
                        Text(text = stringResource(R.string.watch_update_dismiss))
                    }
                }
            }
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
private fun WatchUpdateScreenPreview() {
    PreciousTheme {
        WatchUpdateScreen(
            state = WatchUpdateScreenState(
                currentVersion = "2.8.0",
                pendingApk = StagedApkInfo(
                    packageName = "com.diabb.precioustracker",
                    versionName = "2.9.0",
                    versionCode = 290L,
                    signingCertSha256 = "00",
                    sizeBytes = 6L * 1024L * 1024L,
                    fileSha256 = "00",
                ),
                canInstall = true,
                canPostNotif = true,
                isLoading = false,
                isInstalling = false,
                installErrorRes = null,
            ),
            onAuthorizeClick = {},
            onInstallClick = {},
            onDismissClick = {},
        )
    }
}
