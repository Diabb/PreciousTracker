package com.diabb.precioustracker.domain.usecase

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSegment
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.WearDayCalculator
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `observe excludes sessions older than 30 days lookback window`() = runTest {
        val thirtyFiveDaysAgo = timeProvider.now().minusSeconds(35 * 86400L)
        val oldSessionId = dao.insertSession(
            TrackingSession(
                startedAt = thirtyFiveDaysAgo,
                endedAt = thirtyFiveDaysAgo.plusSeconds(3600L),
                status = SessionStatus.COMPLETED,
                createdAt = thirtyFiveDaysAgo,
                updatedAt = thirtyFiveDaysAgo,
            ),
        )
        dao.insertSegment(
            TrackingSegment(
                sessionId = oldSessionId,
                startedAt = thirtyFiveDaysAgo,
                endedAt = thirtyFiveDaysAgo.plusSeconds(3600L),
            ),
        )

        val tick = flowOf(timeProvider.now())

        useCase.observe(tick).test {
            val item = awaitItem()
            assertNull(item)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
