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
class SystemTimeChangeReceiver : BroadcastReceiver() {
    @Inject
    lateinit var controller: TrackingController

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            try {
                handleAction(action)
            } finally {
                pending.finish()
            }
        }
    }

    internal suspend fun handleAction(action: String?) {
        if (action == null || action !in ALLOWED_ACTIONS) return
        controller.resyncAfterSystemChange()
    }

    companion object {
        internal val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
