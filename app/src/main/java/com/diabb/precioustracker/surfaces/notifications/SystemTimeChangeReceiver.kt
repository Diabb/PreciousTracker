package com.diabb.precioustracker.surfaces.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.surfaces.update.WatchUpdateManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@AndroidEntryPoint
class SystemTimeChangeReceiver : BroadcastReceiver() {
    @Inject
    lateinit var controller: TrackingController

    @Inject
    lateinit var watchUpdateManager: WatchUpdateManager

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        val pending = goAsync()
        val job = SupervisorJob()
        CoroutineScope(job + ioDispatcher).launch {
            try {
                withTimeout(RECEIVER_TIMEOUT_MS.milliseconds) { handleAction(action) }
            } catch (error: TimeoutCancellationException) {
                Timber.w(error, "System time change resync timed out for %s", action)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "System time change resync failed for %s", action)
            } finally {
                pending.finish()
                job.cancel()
            }
        }
    }

    internal suspend fun handleAction(action: String?) {
        if (action == null || action !in ALLOWED_ACTIONS) return
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED && ::watchUpdateManager.isInitialized) {
            watchUpdateManager.clearPendingUpdate()
        }
        controller.resyncAfterSystemChange()
    }

    companion object {
        private const val RECEIVER_TIMEOUT_MS = 8_000L
        internal val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
