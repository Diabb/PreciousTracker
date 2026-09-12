package com.diabb.precioustracker.worker

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.notifications.GoalHelper
import com.diabb.precioustracker.notifications.StartReminderScheduler
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StartReminderWorkerTest {

    private val repository = mockk<TrackingRepository>(relaxed = true)
    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val goalHelper = mockk<GoalHelper>(relaxed = true)
    private val startReminderScheduler = mockk<StartReminderScheduler>(relaxed = true)
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        coEvery { startReminderScheduler.schedule() } just Runs
    }

    private fun buildWorker(): StartReminderWorker {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker? {
                return if (workerClassName == StartReminderWorker::class.java.name) {
                    StartReminderWorker(
                        appContext,
                        workerParameters,
                        repository,
                        goalPreferences,
                        goalHelper,
                        startReminderScheduler,
                    )
                } else {
                    null
                }
            }
        }
        return TestListenableWorkerBuilder<StartReminderWorker>(context)
            .setWorkerFactory(factory)
            .build()
    }

    @Test
    fun doWork_notifiesAndReschedulesWhenEnabledAndNoActiveSession() = runTest {
        coEvery { goalPreferences.isStartReminderEnabled() } returns true
        coEvery { repository.getActiveSession() } returns null
        coEvery { goalHelper.showStartReminderNotification() } returns true

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify { goalHelper.showStartReminderNotification() }
        coVerify { startReminderScheduler.schedule() }
    }

    @Test
    fun doWork_skipsNotificationWhenActiveSessionExists() = runTest {
        val activeSession = TrackingSession(
            id = 1,
            startedAt = Instant.now(),
            status = SessionStatus.TRACKING,
        )
        coEvery { goalPreferences.isStartReminderEnabled() } returns true
        coEvery { repository.getActiveSession() } returns activeSession

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { goalHelper.showStartReminderNotification() }
        coVerify { startReminderScheduler.schedule() }
    }

    @Test
    fun doWork_skipsEverythingWhenStartReminderDisabled() = runTest {
        coEvery { goalPreferences.isStartReminderEnabled() } returns false

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { goalHelper.showStartReminderNotification() }
        coVerify(exactly = 0) { startReminderScheduler.schedule() }
    }

    @Test
    fun doWork_returnsRetryOnException() = runTest {
        coEvery { goalPreferences.isStartReminderEnabled() } throws RuntimeException("boom")

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
    }
}
