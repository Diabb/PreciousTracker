package com.diabb.precioustracker.surfaces.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.TrackingController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject
    lateinit var controller: TrackingController

    @Inject
    lateinit var notifications: NotificationDispatcher

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            try {
                runCatching {
                    withTimeout(RECEIVER_TIMEOUT_MS.milliseconds) { handleAction(action) }
                }.onFailure { Timber.w(it, "Notification action %s failed", action) }
            } finally {
                pending.finish()
            }
        }
    }

    internal suspend fun handleAction(action: String) {
        when (action) {
            ACTION_START -> {
                controller.start()
                notifications.dismissAll()
            }
            ACTION_RESUME -> {
                controller.resume()
                notifications.dismissAll()
            }
            ACTION_FINISH -> {
                controller.finish()
                notifications.dismissAll()
            }
        }
    }

    companion object {
        const val ACTION_START = "com.diabb.precioustracker.action.START"
        const val ACTION_RESUME = "com.diabb.precioustracker.action.RESUME"
        const val ACTION_FINISH = "com.diabb.precioustracker.action.FINISH"
        private const val RECEIVER_TIMEOUT_MS = 8_000L
    }
}
