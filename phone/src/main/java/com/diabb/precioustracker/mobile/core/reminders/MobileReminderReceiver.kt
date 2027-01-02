package com.diabb.precioustracker.mobile.core.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.diabb.precioustracker.mobile.core.data.LocalSnapshotStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.shared.protocol.WatchCommand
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
class MobileReminderReceiver : BroadcastReceiver() {
    @Inject
    lateinit var reminderScheduler: MobileReminderScheduler

    @Inject
    lateinit var snapshotStore: LocalSnapshotStore

    @Inject
    lateinit var companionRepository: CompanionRepository

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val job = SupervisorJob()
        CoroutineScope(job + ioDispatcher).launch {
            try {
                withTimeout(RECEIVER_TIMEOUT_MS.milliseconds) {
                    handleIntent(intent)
                }
            } catch (error: TimeoutCancellationException) {
                Timber.w(error, "Mobile reminder receiver timed out for %s", intent.action)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Mobile reminder receiver failed for %s", intent.action)
            } finally {
                pendingResult.finish()
                job.cancel()
            }
        }
    }

    private suspend fun handleIntent(intent: Intent) {
        val command = when (intent.action) {
            MobileReminderScheduler.ACTION_START -> WatchCommand.Start
            MobileReminderScheduler.ACTION_PAUSE -> WatchCommand.Pause
            MobileReminderScheduler.ACTION_RESUME -> WatchCommand.Resume
            MobileReminderScheduler.ACTION_FINISH -> WatchCommand.Finish
            else -> null
        }
        if (command != null) {
            companionRepository.sendCommand(command)
            reminderScheduler.sync(snapshotStore.load())
            return
        }
        val snapshot = snapshotStore.load()
        var triggeredDaily = false
        if (intent.action == MobileReminderScheduler.ACTION_TRIGGER_REMINDER) {
            val typeName = intent.getStringExtra(MobileReminderScheduler.EXTRA_REMINDER_TYPE)
            val type = typeName?.let { name -> ReminderType.entries.firstOrNull { it.name == name } }
            triggeredDaily = type == ReminderType.MORNING || type == ReminderType.EVENING
            if (type != null && snapshot != null && reminderScheduler.shouldNotify(type, snapshot)) {
                reminderScheduler.showNotification(type)
            }
        }
        val leadSeconds = if (triggeredDaily) MobileReminderScheduler.DAILY_RESCHEDULE_LEAD_SECONDS else 0L
        reminderScheduler.sync(snapshot, minDailyLeadSeconds = leadSeconds)
    }

    companion object {
        private const val RECEIVER_TIMEOUT_MS = 8_000L
    }
}
