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
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.WearDay
import com.diabb.precioustracker.domain.time.TimeProvider
import com.diabb.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import com.diabb.precioustracker.notifications.GoalHelper
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MaintenanceWorkerTest {

    private val repository = mockk<TrackingRepository>(relaxed = true)
    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val goalHelper = mockk<GoalHelper>(relaxed = true)
    private val updateManager = mockk<UpdateManager>(relaxed = true)
    private val timeProvider = mockk<TimeProvider>(relaxed = true)
    private val useCase = mockk<GetActiveWearDayProgressUseCase>(relaxed = true)
    private lateinit var context: Context

    private val now = Instant.parse("2026-09-12T10:00:00Z")

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        every { timeProvider.now() } returns now
        every { timeProvider.zoneId() } returns ZoneId.systemDefault()
        coEvery { goalPreferences.getLastMaintenanceDate() } returns ""
        coEvery { goalPreferences.setLastMaintenanceDate(any()) } just Runs
        coEvery { goalPreferences.isGoalNotificationEnabled() } returns true
        coEvery { goalPreferences.isReminderNotificationEnabled() } returns true
    }

    private fun buildWorker(): MaintenanceWorker {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker? {
                return if (workerClassName == MaintenanceWorker::class.java.name) {
                    MaintenanceWorker(
                        appContext,
                        workerParameters,
                        useCase,
                        repository,
                        goalPreferences,
                        goalHelper,
                        updateManager,
                        timeProvider,
                    )
                } else {
                    null
                }
            }
        }
        return TestListenableWorkerBuilder<MaintenanceWorker>(context)
            .setWorkerFactory(factory)
            .build()
    }

    @Test
    fun doWork_returnsSuccessWhenNoActiveSessionAndGoalNotReached() = runTest {
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 0) { updateManager.requestAllUpdates() }
        coVerify { goalPreferences.setLastMaintenanceDate(any()) }
    }

    @Test
    fun doWork_notifiesGoalReachedWhenWearDayGoalReachedAndNotAlreadyNotified() = runTest {
        val wearDay = WearDay(
            startedAt = now.minusSeconds(3600),
            effectiveWearMillis = 16 * 3_600_000L,
            goalDurationMillis = 15 * 3_600_000L,
            progress = 1.0f,
            isGoalReached = true,
            isOngoing = true,
            estimatedEndAt = null,
        )
        coEvery { useCase.invokeOnce() } returns wearDay
        coEvery { goalPreferences.getLastNotifiedWearDayStart() } returns 0L
        coEvery { goalHelper.showGoalReachedNotification() } returns true
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify { goalHelper.showGoalReachedNotification() }
        coVerify { goalPreferences.setLastNotifiedWearDayStart(wearDay.startedAt.toEpochMilli()) }
        verify(exactly = 1) { updateManager.requestAllUpdates() }
    }

    @Test
    fun doWork_skipsGoalNotificationWhenAlreadyNotifiedForThisWearDay() = runTest {
        val wearDay = WearDay(
            startedAt = now.minusSeconds(3600),
            effectiveWearMillis = 16 * 3_600_000L,
            goalDurationMillis = 15 * 3_600_000L,
            progress = 1.0f,
            isGoalReached = true,
            isOngoing = true,
            estimatedEndAt = null,
        )
        coEvery { useCase.invokeOnce() } returns wearDay
        coEvery { goalPreferences.getLastNotifiedWearDayStart() } returns wearDay.startedAt.toEpochMilli()
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { goalHelper.showGoalReachedNotification() }
    }

    @Test
    fun doWork_skipsGoalNotificationWhenGoalNotificationsDisabled() = runTest {
        coEvery { goalPreferences.isGoalNotificationEnabled() } returns false
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { goalHelper.showGoalReachedNotification() }
    }

    @Test
    fun doWork_notifiesPauseReminderWhenSessionPausedOver2HoursAndNotAlreadyNotified() = runTest {
        val pausedSession = TrackingSession(
            id = 5,
            startedAt = now.minusSeconds(10_000),
            status = SessionStatus.PAUSED,
            updatedAt = now.minusSeconds(3 * 3600),
        )
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns pausedSession
        coEvery { goalPreferences.getLastPauseNotifiedSessionId() } returns -1L
        coEvery { goalPreferences.getLastPauseNotifiedTime() } returns 0L
        every { goalHelper.showPauseReminderNotification() } returns true

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify { goalHelper.showPauseReminderNotification() }
        coVerify { goalPreferences.setLastPauseNotifiedSessionId(5) }
        coVerify { goalPreferences.setLastPauseNotifiedTime(now.toEpochMilli()) }
    }

    @Test
    fun doWork_skipsPauseReminderWhenSessionPausedUnder2Hours() = runTest {
        val pausedSession = TrackingSession(
            id = 5,
            startedAt = now.minusSeconds(10_000),
            status = SessionStatus.PAUSED,
            updatedAt = now.minusSeconds(3600),
        )
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns pausedSession

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 0) { goalHelper.showPauseReminderNotification() }
    }

    @Test
    fun doWork_notifiesPauseReminderAtExact2Hours() = runTest {
        val pausedSession = TrackingSession(
            id = 5,
            startedAt = now.minusSeconds(10_000),
            status = SessionStatus.PAUSED,
            updatedAt = now.minusSeconds(2 * 3600),
        )
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns pausedSession
        coEvery { goalPreferences.getLastPauseNotifiedSessionId() } returns -1L
        coEvery { goalPreferences.getLastPauseNotifiedTime() } returns 0L
        every { goalHelper.showPauseReminderNotification() } returns true

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify { goalHelper.showPauseReminderNotification() }
    }

    @Test
    fun doWork_skipsPauseReminderWhenNoActiveSession() = runTest {
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 0) { goalHelper.showPauseReminderNotification() }
    }

    @Test
    fun doWork_returnsRetryOnException() = runTest {
        coEvery { useCase.invokeOnce() } throws RuntimeException("boom")
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
    }

    @Test
    fun doWork_requestsAllUpdatesOnDayChange() = runTest {
        coEvery { goalPreferences.getLastMaintenanceDate() } returns "2026-09-11"
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify { updateManager.requestAllUpdates() }
    }

    @Test
    fun doWork_doesNotRequestAllUpdatesOnDayChangeWhenSameDay() = runTest {
        val todayStr = now.atZone(ZoneId.systemDefault()).toLocalDate().toString()
        coEvery { goalPreferences.getLastMaintenanceDate() } returns todayStr
        coEvery { useCase.invokeOnce() } returns null
        coEvery { repository.getActiveSession() } returns null

        val result = buildWorker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify { goalPreferences.setLastMaintenanceDate(todayStr) }
    }
}
