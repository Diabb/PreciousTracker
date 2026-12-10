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
import javax.inject.Inject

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
                when (action) {
                    ACTION_START -> {
                        controller.start()
                        notifications.dismissAlerts()
                    }
                    ACTION_RESUME -> {
                        controller.resume()
                        notifications.dismissAlerts()
                    }
                    ACTION_PAUSE -> {
                        controller.pause()
                        notifications.dismissAlerts()
                    }
                    ACTION_FINISH -> {
                        controller.finish()
                        notifications.dismissAll()
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_START = "com.diabb.precioustracker.action.START"
        const val ACTION_RESUME = "com.diabb.precioustracker.action.RESUME"
        const val ACTION_PAUSE = "com.diabb.precioustracker.action.PAUSE"
        const val ACTION_FINISH = "com.diabb.precioustracker.action.FINISH"
    }
}
