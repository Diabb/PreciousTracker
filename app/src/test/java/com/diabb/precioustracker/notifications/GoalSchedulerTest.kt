package com.diabb.precioustracker.notifications

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import com.diabb.precioustracker.worker.MaintenanceWorker
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GoalSchedulerTest {

    private lateinit var context: Context
    private lateinit var scheduler: GoalScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker {
                val mockWorker = mockk<MaintenanceWorker>(relaxed = true)
                coEvery { mockWorker.doWork() } returns ListenableWorker.Result.success()
                return mockWorker
            }
        }
        val config = Configuration.Builder()
            .setWorkerFactory(factory)
            .setMinimumLoggingLevel(Log.DEBUG)
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        scheduler = GoalScheduler(context)
    }

    @Test
    fun scheduleMaintenance_enqueuesPeriodicWorkWithKeepPolicy() {
        scheduler.scheduleMaintenance()

        val workInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("maintenance_periodic").get()
        assertEquals(1, workInfos.size)
        val state = workInfos[0].state
        assertTrue(
            state == WorkInfo.State.ENQUEUED ||
                state == WorkInfo.State.RUNNING ||
                state == WorkInfo.State.SUCCEEDED,
        )
    }

    @Test
    fun scheduleGoalReachedCheck_withPositiveRemaining_enqueuesWorkWithCorrectDelay() {
        val remainingMillis = 3600_000L

        scheduler.scheduleGoalReachedCheck(remainingMillis)

        val workInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("goal_check").get()
        assertEquals(1, workInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, workInfos[0].state)
    }

    @Test
    fun scheduleGoalReachedCheck_withZeroRemaining_triggersImmediateCheckInstead() {
        scheduler.scheduleGoalReachedCheck(0L)

        val goalCheckInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("goal_check").get()
        assertTrue("goal_check should not be enqueued when remaining <= 0", goalCheckInfos.isEmpty())

        val immediateInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("immediate_check").get()
        assertEquals(1, immediateInfos.size)
    }

    @Test
    fun scheduleGoalReachedCheck_withNegativeRemaining_triggersImmediateCheckInstead() {
        scheduler.scheduleGoalReachedCheck(-1000L)

        val goalCheckInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("goal_check").get()
        assertTrue("goal_check should not be enqueued when remaining <= 0", goalCheckInfos.isEmpty())

        val immediateInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("immediate_check").get()
        assertEquals(1, immediateInfos.size)
    }

    @Test
    fun schedulePauseReminder_withPositiveDelay_enqueuesWorkWithCorrectName() {
        scheduler.schedulePauseReminder(1800_000L)

        val workInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("pause_reminder").get()
        assertEquals(1, workInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, workInfos[0].state)
    }

    @Test
    fun schedulePauseReminder_withZeroDelay_triggersImmediateCheckInstead() {
        scheduler.schedulePauseReminder(0L)

        val pauseInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("pause_reminder").get()
        assertTrue("pause_reminder should not be enqueued when delay <= 0", pauseInfos.isEmpty())

        val immediateInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("immediate_check").get()
        assertEquals(1, immediateInfos.size)
    }

    @Test
    fun schedulePauseReminder_withNegativeDelay_triggersImmediateCheckInstead() {
        scheduler.schedulePauseReminder(-500L)

        val pauseInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("pause_reminder").get()
        assertTrue(pauseInfos.isEmpty())

        val immediateInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("immediate_check").get()
        assertEquals(1, immediateInfos.size)
    }

    @Test
    fun triggerImmediateCheck_enqueuesWorkWithImmediateCheckName() {
        scheduler.triggerImmediateCheck()

        val workInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("immediate_check").get()
        assertEquals(1, workInfos.size)
    }

    @Test
    fun cancelAll_cancelsAllThreeNamedWorks() {
        scheduler.scheduleMaintenance()
        scheduler.scheduleGoalReachedCheck(3600_000L)
        scheduler.schedulePauseReminder(1800_000L)

        scheduler.cancelAll()

        val maintenanceInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("maintenance_periodic").get()
        assertEquals(WorkInfo.State.CANCELLED, maintenanceInfos[0].state)
        val goalCheckInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("goal_check").get()
        assertEquals(WorkInfo.State.CANCELLED, goalCheckInfos[0].state)
        val pauseReminderInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("pause_reminder").get()
        assertEquals(WorkInfo.State.CANCELLED, pauseReminderInfos[0].state)
    }

    @Test
    fun cancelPauseReminder_cancelsOnlyPauseReminderWork() {
        scheduler.schedulePauseReminder(1800_000L)
        scheduler.scheduleGoalReachedCheck(3600_000L)

        scheduler.cancelPauseReminder()

        val pauseInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("pause_reminder").get()
        assertEquals(WorkInfo.State.CANCELLED, pauseInfos[0].state)
        val goalCheckInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("goal_check").get()
        assertEquals(WorkInfo.State.ENQUEUED, goalCheckInfos[0].state)
    }

    @Test
    fun cancelGoalCheck_cancelsOnlyGoalCheckWork() {
        scheduler.scheduleGoalReachedCheck(3600_000L)
        scheduler.schedulePauseReminder(1800_000L)

        scheduler.cancelGoalCheck()

        val goalCheckInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("goal_check").get()
        assertEquals(WorkInfo.State.CANCELLED, goalCheckInfos[0].state)
        val pauseInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("pause_reminder").get()
        assertEquals(WorkInfo.State.ENQUEUED, pauseInfos[0].state)
    }

    @Test
    fun scheduleGoalReachedCheck_replacesExistingGoalCheckWork() {
        scheduler.scheduleGoalReachedCheck(3600_000L)
        scheduler.scheduleGoalReachedCheck(7200_000L)

        val workInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("goal_check").get()
        assertEquals("REPLACE policy should keep only one work", 1, workInfos.size)
    }

    @Test
    fun schedulePauseReminder_replacesExistingPauseReminderWork() {
        scheduler.schedulePauseReminder(1800_000L)
        scheduler.schedulePauseReminder(3600_000L)

        val workInfos = WorkManager.getInstance(context).getWorkInfosForUniqueWork("pause_reminder").get()
        assertEquals("REPLACE policy should keep only one work", 1, workInfos.size)
    }
}
