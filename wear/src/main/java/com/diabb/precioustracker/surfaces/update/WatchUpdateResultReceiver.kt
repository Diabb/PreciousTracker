package com.diabb.precioustracker.surfaces.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import com.diabb.precioustracker.R
import com.diabb.precioustracker.shared.protocol.WatchUpdateStage
import com.diabb.precioustracker.shared.protocol.WatchUpdateStatusPayload
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class WatchUpdateResultReceiver : BroadcastReceiver() {
    @Inject
    lateinit var watchUpdateManager: WatchUpdateManager

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure {
                            Timber.w(it, "Failed to start PackageInstaller confirmation activity")
                            watchUpdateManager.recordInstallFeedback(WatchInstallFeedback.Failed(it.message))
                            watchUpdateManager.postInstallFailedNotification(context.getString(R.string.watch_update_failed))
                        }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                val info = watchUpdateManager.inspectPendingApk()
                watchUpdateManager.clearPendingUpdate()
                watchUpdateManager.recordInstallFeedback(WatchInstallFeedback.Success)
                notifyNearbyPhones(
                    context,
                    WatchUpdateStatusPayload(
                        stage = WatchUpdateStage.INSTALL_SUCCESS,
                        versionName = info?.versionName,
                        versionCode = info?.versionCode,
                        installStatusCode = status,
                    ),
                )
            }
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Timber.w("PackageInstaller failed with status=%d message=%s", status, message)
                val (feedback, stage, notifTextRes) = mapFailureStatus(status, message)
                if (status in TERMINAL_FAILURE_STATUSES) {
                    watchUpdateManager.clearPendingUpdate()
                }
                watchUpdateManager.recordInstallFeedback(feedback)
                if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                    watchUpdateManager.postInstallFailedNotification(context.getString(notifTextRes))
                }
                notifyNearbyPhones(
                    context,
                    WatchUpdateStatusPayload(
                        stage = stage,
                        detail = message,
                        installStatusCode = status,
                    ),
                )
            }
        }
    }

    internal fun mapFailureStatus(status: Int, message: String?): Triple<WatchInstallFeedback, WatchUpdateStage, Int> = when (status) {
        PackageInstaller.STATUS_FAILURE_ABORTED ->
            Triple(WatchInstallFeedback.Cancelled, WatchUpdateStage.INSTALL_CANCELLED, R.string.watch_update_err_cancelled)
        PackageInstaller.STATUS_FAILURE_STORAGE ->
            Triple(WatchInstallFeedback.StorageFull, WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_err_storage)
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
        PackageInstaller.STATUS_FAILURE_CONFLICT,
        -> Triple(WatchInstallFeedback.Incompatible, WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_err_incompatible)
        PackageInstaller.STATUS_FAILURE_BLOCKED ->
            Triple(WatchInstallFeedback.Blocked, WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_err_blocked)
        else ->
            Triple(WatchInstallFeedback.Failed(message), WatchUpdateStage.INSTALL_FAILED, R.string.watch_update_failed)
    }

    private fun notifyNearbyPhones(context: Context, payload: WatchUpdateStatusPayload) {
        val pendingResult = goAsync()
        val encoded = watchUpdateManager.encodeStatusPayload(payload)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val nodes = Wearable.getCapabilityClient(context)
                    .getCapability(WearProtocol.CAPABILITY_COMPANION, CapabilityClient.FILTER_REACHABLE)
                    .await()
                    .nodes
                    .filter { it.isNearby }
                val messageClient = Wearable.getMessageClient(context)
                nodes.forEach { node ->
                    runCatching {
                        messageClient.sendMessage(node.id, WearProtocol.PATH_WATCH_UPDATE_STATUS, encoded).await()
                    }.onFailure { error ->
                        Timber.d(error, "Failed to report install status to node %s", node.id)
                    }
                }
            } catch (error: Exception) {
                Timber.d(error, "Skipping watch update status notification to companion")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val TERMINAL_FAILURE_STATUSES = setOf(
            PackageInstaller.STATUS_FAILURE_STORAGE,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
        )
    }
}
