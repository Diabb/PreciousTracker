package com.diabb.precioustracker.surfaces.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.diabb.precioustracker.core.domain.TrackingController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject
    lateinit var controller: TrackingController

    @Inject
    lateinit var notifications: NotificationDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_START -> controller.start()
                    ACTION_RESUME -> controller.resume()
                }
                notifications.dismissAll()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_START = "com.diabb.precioustracker.action.START"
        const val ACTION_RESUME = "com.diabb.precioustracker.action.RESUME"
    }
}
