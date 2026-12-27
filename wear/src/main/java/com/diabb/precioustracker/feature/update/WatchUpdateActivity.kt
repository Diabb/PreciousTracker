package com.diabb.precioustracker.feature.update

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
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
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.surfaces.update.WatchAppInfoProvider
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

    private var pendingApk by mutableStateOf<StagedApkInfo?>(null)
    private var canInstall by mutableStateOf(false)
    private var installFailed by mutableStateOf(false)
    private var isInstalling by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshState()
        setContent {
            PreciousTheme {
                WatchUpdateScreen(
                    currentVersion = appInfoProvider.currentAppInfo().versionName,
                    pendingApk = pendingApk,
                    canInstall = canInstall,
                    isInstalling = isInstalling,
                    installFailed = installFailed,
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
        installFailed = false
        lifecycleScope.launch {
            val started = withContext(Dispatchers.IO) {
                watchUpdateManager.launchPackageInstaller()
            }
            if (!started) {
                installFailed = true
                isInstalling = false
            }
            // Keep Activity alive so Android 12+ BAL rules allow WatchUpdateResultReceiver
            // to launch the system PackageInstaller confirmation prompt.
        }
    }

    private fun refreshState() {
        pendingApk = watchUpdateManager.inspectPendingApk()
        canInstall = watchUpdateManager.canRequestPackageInstalls()
    }

    private fun openUnknownSourcesSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.fromParts("package", packageName, null),
            )
            startActivity(intent)
        }.onFailure {
            installFailed = true
        }
    }
}

@Composable
internal fun WatchUpdateScreen(
    currentVersion: String,
    pendingApk: StagedApkInfo?,
    canInstall: Boolean,
    isInstalling: Boolean,
    installFailed: Boolean,
    onAuthorizeClick: () -> Unit,
    onInstallClick: () -> Unit,
    onDismissClick: () -> Unit,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = columnState,
        scrollIndicator = { ScrollIndicator(state = columnState) },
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
            if (pendingApk == null) {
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
                    item(key = "update_authorize", contentType = "action") {
                        FilledTonalButton(
                            onClick = onAuthorizeClick,
                            transformation = SurfaceTransformation(transformationSpec),
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        ) {
                            Text(text = stringResource(R.string.watch_update_authorize))
                        }
                    }
                } else {
                    item(key = "update_install", contentType = "action") {
                        FilledTonalButton(
                            onClick = onInstallClick,
                            enabled = !isInstalling,
                            transformation = SurfaceTransformation(transformationSpec),
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        ) {
                            Text(text = stringResource(R.string.watch_update_install))
                        }
                    }
                }
                if (installFailed) {
                    item(key = "update_failed", contentType = "text") {
                        Text(
                            text = stringResource(R.string.watch_update_failed),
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
