package com.diabb.precioustracker.mobile.core.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MobileReminderReceiver : BroadcastReceiver() {
    @Inject
    lateinit var reminderScheduler: MobileReminderScheduler

    @Inject
    lateinit var snapshotStore: LocalSnapshotStore

    @Inject
    lateinit var modeStore: MobileModeStore

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            try {
                if (intent.action == MobileReminderScheduler.ACTION_TRIGGER_REMINDER) {
                    val typeName = intent.getStringExtra(MobileReminderScheduler.EXTRA_REMINDER_TYPE)
                    val type = typeName?.let { name -> ReminderType.entries.firstOrNull { it.name == name } }
                    if (type != null && !modeStore.isCompanionMode.value) {
                        reminderScheduler.showNotification(type)
                    }
                }
                val snapshot = snapshotStore.load()
                reminderScheduler.sync(snapshot, modeStore.isCompanionMode.value)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
