package com.diabb.precioustracker.surfaces.worker

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.diabb.precioustracker.FakeTimeSource
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.SurfaceSync
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.surfaces.notifications.NotificationDispatcher
import com.diabb.precioustracker.surfaces.notifications.WorkReminderCoordinator
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderWorkersTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: PreciousDatabase
    private lateinit var prefs: PreferencesStore
    private lateinit var timeSource: FakeTimeSource
    private lateinit var controller: TrackingController
    private lateinit var notifications: NotificationDispatcher
    private var reminderSyncCount = 0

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
        context = ApplicationProvider.getApplicationContext()
        db = PreciousDatabase.createInMemory(context)
        timeSource = FakeTimeSource()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher()),
            produceFile = { File(tempFolder.newFolder(), "worker_prefs.preferences_pb") },
        )
        prefs = PreferencesStore.forTesting(dataStore)
        notifications = mockk(relaxed = true)
        every { notifications.showActiveWear(any(), any(), any()) } returns true
        reminderSyncCount = 0
        controller = TrackingController(
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            reminders = object : ReminderCoordinator {
                override suspend fun syncSchedules(progress: ActiveWearProgress, settings: AppSettings) {
                    reminderSyncCount++
                }

                override fun cancelAll() = Unit
            },
            surfaceSync = object : SurfaceSync {
                override fun requestRefresh() = Unit
            },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `GoalReachedWorker notifies only when wearing and goal reached`() = runTest {
        controller.start()
        timeSource.advanceHours(4)
        val earlyWorker = TestListenableWorkerBuilder<GoalReachedWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), earlyWorker.doWork())
        verify(exactly = 0) { notifications.showGoalReached(any()) }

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
        coordinator.syncSchedules(wearing, settings)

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
    }

    @Test
    fun `WorkReminderCoordinator syncs and dismisses active wear notification`() = runTest {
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
        val idle = ActiveWearProgress(status = WearStatus.IDLE, wornMillis = 3_600_000L, goalHours = 15)

        coordinator.syncSchedules(wearing, settings)
        coordinator.syncSchedules(wearing, settings)
        verify(exactly = 1) { notifications.showActiveWear(wearing, any(), any()) }

        coordinator.syncSchedules(paused, settings)
        verify(exactly = 1) { notifications.showActiveWear(paused, any(), any()) }

        coordinator.syncSchedules(idle, settings)
        verify(exactly = 1) { notifications.dismissActiveWear() }
    }

    @Test
    fun `WorkReminderCoordinator retries active wear notification until showActiveWear succeeds`() = runTest {
        val workManager = mockk<WorkManager>(relaxed = true)
        val coordinator = WorkReminderCoordinator(workManager, timeSource, notifications)
        val settings = AppSettings()
        val wearing = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 3_600_000L,
            goalHours = 15,
            estimatedGoalEnd = timeSource.now().plusSeconds(14 * 3600L),
        )

        every { notifications.showActiveWear(any(), any(), any()) } returns false
        coordinator.syncSchedules(wearing, settings)
        coordinator.syncSchedules(wearing, settings)
        verify(exactly = 2) { notifications.showActiveWear(wearing, any(), any()) }

        every { notifications.showActiveWear(any(), any(), any()) } returns true
        coordinator.syncSchedules(wearing, settings)
        coordinator.syncSchedules(wearing, settings)
        verify(exactly = 3) { notifications.showActiveWear(wearing, any(), any()) }
    }
}
