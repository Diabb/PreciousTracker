package com.diabb.precioustracker.surfaces.worker

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.diabb.precioustracker.FakeTimeSource
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.surfaces.notifications.NotificationDispatcher
import com.diabb.precioustracker.surfaces.notifications.WorkReminderCoordinator
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReminderWorkersTest {
    @get:Rule
    val harness = PreciousTestRule(prefsFileName = "worker_prefs.preferences_pb")

    private val context: Context get() = harness.context
    private val prefs: PreferencesStore get() = harness.prefs
    private val timeSource: FakeTimeSource get() = harness.timeSource
    private val controller: TrackingController get() = harness.controller
    private val reminderSyncCount: Int get() = harness.reminderSyncCalls
    private lateinit var notifications: NotificationDispatcher

    private val workerFactory = object : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? =
            when (workerClassName) {
                GoalReachedWorker::class.java.name -> GoalReachedWorker(
                    appContext,
                    workerParameters,
                    controller,
                    prefs,
                    notifications,
                )
                PauseReminderWorker::class.java.name -> PauseReminderWorker(
                    appContext,
                    workerParameters,
                    controller,
                    prefs,
                    notifications,
                )
                MorningReminderWorker::class.java.name -> MorningReminderWorker(
                    appContext,
                    workerParameters,
                    controller,
                    prefs,
                    notifications,
                )
                EveningNoWearReminderWorker::class.java.name -> EveningNoWearReminderWorker(
                    appContext,
                    workerParameters,
                    controller,
                    prefs,
                    notifications,
                )
                else -> null
            }
    }

    @Before
    fun setUp() {
        notifications = mockk(relaxed = true)
    }

    @Test
    fun `GoalReachedWorker reschedules if awakened early and notifies once goal is reached`() = runTest {
        controller.start()
        timeSource.advanceHours(4)
        val beforeEarlySyncs = reminderSyncCount
        val earlyWorker = TestListenableWorkerBuilder<GoalReachedWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), earlyWorker.doWork())
        verify(exactly = 0) { notifications.showGoalReached(any()) }
        assertEquals(beforeEarlySyncs + 1, reminderSyncCount)

        timeSource.advanceHours(11)
        val reachedWorker = TestListenableWorkerBuilder<GoalReachedWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), reachedWorker.doWork())
        verify(exactly = 1) { notifications.showGoalReached(15) }
    }

    @Test
    fun `GoalReachedWorker resyncs active surface without alert when goalNotifEnabled is false`() = runTest {
        prefs.setGoalNotifEnabled(false)
        controller.start()
        timeSource.advanceHours(15)
        val beforeSyncs = reminderSyncCount

        val worker = TestListenableWorkerBuilder<GoalReachedWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        verify(exactly = 0) { notifications.showGoalReached(any()) }
        assertEquals(beforeSyncs + 1, reminderSyncCount)
    }

    @Test
    fun `PauseReminderWorker notifies only when paused and below goal`() = runTest {
        controller.start()
        timeSource.advanceHours(2)
        controller.pause()

        val worker = TestListenableWorkerBuilder<PauseReminderWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        verify(exactly = 1) { notifications.showPauseReminder() }

        controller.resume()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        verify(exactly = 1) { notifications.showPauseReminder() }
    }

    @Test
    fun `MorningReminderWorker notifies when idle below goal and reschedules`() = runTest {
        prefs.setMorningNotifEnabled(true)
        val beforeSyncs = reminderSyncCount

        val worker = TestListenableWorkerBuilder<MorningReminderWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        verify(exactly = 1) { notifications.showMorningReminder() }
        assertEquals(beforeSyncs + 1, reminderSyncCount)
        assertTrue(harness.lastMinDailyLeadSeconds > 0L)
    }

    @Test
    fun `EveningNoWearReminderWorker notifies only when idle with zero wear today and reschedules`() = runTest {
        prefs.setEveningNotifEnabled(true)
        val beforeSyncs = reminderSyncCount

        val worker = TestListenableWorkerBuilder<EveningNoWearReminderWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        verify(exactly = 1) { notifications.showEveningNoWearReminder() }
        assertEquals(beforeSyncs + 1, reminderSyncCount)
        assertTrue(harness.lastMinDailyLeadSeconds > 0L)

        // After logging any wear today, evening reminder must stay silent
        controller.start()
        timeSource.advanceHours(1)
        controller.finish()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        verify(exactly = 1) { notifications.showEveningNoWearReminder() }
    }

    @Test
    fun `WorkReminderCoordinator deduplicates unchanged schedules and resets on cancelAll`() = runTest {
        val workManager = mockk<WorkManager>(relaxed = true)
        val coordinator = WorkReminderCoordinator(workManager, timeSource, notifications)
        val settings = AppSettings(morningNotifEnabled = false, eveningNotifEnabled = true, eveningHour = 21, eveningMinute = 0)
        val end = timeSource.now().plusSeconds(15 * 3600L)
        val wearing = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 0L,
            goalHours = 15,
            estimatedGoalEnd = end,
        )

        coordinator.syncSchedules(wearing, settings)
        coordinator.syncSchedules(wearing.copy(estimatedGoalEnd = end.plusMillis(450)), settings)

        verify(exactly = 1) { workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_GOAL, any(), any<androidx.work.OneTimeWorkRequest>()) }
        verify(exactly = 1) { workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_EVENING, any(), any<androidx.work.OneTimeWorkRequest>()) }
        verify(exactly = 1) { workManager.cancelUniqueWork(WorkReminderCoordinator.WORK_PAUSE) }
        verify(exactly = 1) { workManager.cancelUniqueWork(WorkReminderCoordinator.WORK_MORNING) }

        coordinator.cancelAll()
        coordinator.syncSchedules(wearing, settings)

        verify(exactly = 2) { workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_GOAL, any(), any<androidx.work.OneTimeWorkRequest>()) }
        verify(exactly = 2) { workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_EVENING, any(), any<androidx.work.OneTimeWorkRequest>()) }

        coordinator.invalidateSchedules()
        coordinator.syncSchedules(wearing, settings)

        verify(exactly = 3) { workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_GOAL, any(), any<androidx.work.OneTimeWorkRequest>()) }
        verify(exactly = 3) { workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_EVENING, any(), any<androidx.work.OneTimeWorkRequest>()) }
        verify(exactly = 1) { notifications.dismissAll() }
    }

    @Test
    fun `WorkReminderCoordinator dismisses punctual alerts without posting ongoing notifications`() = runTest {
        val workManager = mockk<WorkManager>(relaxed = true)
        val coordinator = WorkReminderCoordinator(workManager, timeSource, notifications)
        val settings = AppSettings()
        val wearing = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 3_600_000L,
            goalHours = 15,
            estimatedGoalEnd = timeSource.now().plusSeconds(14 * 3600L),
        )
        val paused = ActiveWearProgress(
            status = WearStatus.PAUSED,
            wornMillis = 3_600_000L,
            goalHours = 15,
            pausedSince = timeSource.now(),
        )

        coordinator.syncSchedules(wearing, settings)
        coordinator.syncSchedules(paused, settings)
        verify(exactly = 0) { notifications.showGoalReached(any()) }
        verify(exactly = 0) { notifications.showPauseReminder() }
        verify(exactly = 0) { notifications.showMorningReminder() }
        verify(exactly = 0) { notifications.showEveningNoWearReminder() }

        coordinator.dismissActiveAlerts()
        verify(exactly = 1) { notifications.dismissAll() }
    }

    @Test
    fun `WorkReminderCoordinator skips imminent daily trigger to tomorrow when minDailyLeadSeconds is set`() = runTest {
        val workManager = mockk<WorkManager>(relaxed = true)
        val coordinator = WorkReminderCoordinator(workManager, timeSource, notifications)
        timeSource.current = Instant.parse("2026-11-28T07:59:58Z")
        val settings = AppSettings(
            morningNotifEnabled = true,
            morningHour = 8,
            morningMinute = 0,
            eveningNotifEnabled = false,
        )
        val requestSlot = slot<androidx.work.OneTimeWorkRequest>()

        coordinator.syncSchedules(
            progress = ActiveWearProgress(status = WearStatus.IDLE),
            settings = settings,
            minDailyLeadSeconds = 120L,
        )

        verify(exactly = 1) {
            workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_MORNING, any(), capture(requestSlot))
        }
        assertTrue(
            "Expected tomorrow scheduling (> 23h delay), got ${requestSlot.captured.workSpec.initialDelay}ms",
            requestSlot.captured.workSpec.initialDelay > 23 * 3_600_000L,
        )
    }

    @Test
    fun `WorkReminderCoordinator cancels pause reminder when threshold already elapsed`() = runTest {
        val workManager = mockk<WorkManager>(relaxed = true)
        val coordinator = WorkReminderCoordinator(workManager, timeSource, notifications)
        val settings = AppSettings(pauseNotifEnabled = true, morningNotifEnabled = false, eveningNotifEnabled = false)
        val longPaused = ActiveWearProgress(
            status = WearStatus.PAUSED,
            wornMillis = 2 * 3_600_000L,
            goalHours = 15,
            pausedSince = timeSource.now().minusSeconds(3 * 3_600L),
        )

        coordinator.syncSchedules(longPaused, settings)

        verify(exactly = 0) {
            workManager.enqueueUniqueWork(WorkReminderCoordinator.WORK_PAUSE, any(), any<androidx.work.OneTimeWorkRequest>())
        }
        verify(exactly = 1) { workManager.cancelUniqueWork(WorkReminderCoordinator.WORK_PAUSE) }
    }
}
