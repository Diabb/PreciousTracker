package com.example.precioustracker.domain.usecase

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.example.precioustracker.data.FakeTrackingDao
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.data.TrackingSegment
import com.example.precioustracker.data.TrackingSession
import com.example.precioustracker.domain.WearDayCalculator
import com.example.precioustracker.domain.time.FakeTimeProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class GetActiveWearDayProgressUseCaseTest {
    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var goalPreferences: GoalPreferences
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var useCase: GetActiveWearDayProgressUseCase

    @Rule
    @JvmField
    val tmpFolder = TemporaryFolder()

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        val testFile = tmpFolder.newFile("test_usecase.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher()),
            produceFile = { testFile },
        )
        goalPreferences = GoalPreferences(dataStore)
        timeProvider = FakeTimeProvider(Instant.parse("2026-08-25T12:00:00Z"))
        useCase = GetActiveWearDayProgressUseCase(repository, WearDayCalculator(), goalPreferences, timeProvider)
    }

    @Test
    fun `observe emits updated progress when goal changes mid wear day`() = runTest {
        val sessionId = dao.insertSession(
            TrackingSession(
                startedAt = timeProvider.now(),
                status = SessionStatus.TRACKING,
                createdAt = timeProvider.now(),
                updatedAt = timeProvider.now(),
            ),
        )
        dao.insertSegment(TrackingSegment(sessionId = sessionId, startedAt = timeProvider.now(), endedAt = null))

        val tick = flowOf(timeProvider.now())

        useCase.observe(tick).test {
            val first = awaitItem()
            assertEquals(15L, first?.goalDurationMillis?.div(3_600_000L))

            goalPreferences.setGoalHours(12)

            val updated = awaitItem()
            assertEquals(12L, updated?.goalDurationMillis?.div(3_600_000L))

            cancelAndIgnoreRemainingEvents()
        }
    }
}
