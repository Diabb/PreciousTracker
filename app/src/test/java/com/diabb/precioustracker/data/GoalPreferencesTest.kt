package com.diabb.precioustracker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class GoalPreferencesTest {

    @Rule
    @JvmField
    val tmpFolder = TemporaryFolder()

    private lateinit var goalPreferences: GoalPreferences

    @Before
    fun setUp() {
        val testFile = tmpFolder.newFile("test.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher()),
            produceFile = { testFile },
        )
        goalPreferences = GoalPreferences(dataStore)
    }

    @Test
    fun `goalHoursFlow emits default then updated value immediately`() = runTest {
        goalPreferences.goalHoursFlow.test {
            assertEquals(GoalPreferences.DEFAULT_GOAL_HOURS, awaitItem())
            goalPreferences.setGoalHours(10)
            assertEquals(10, awaitItem())
            goalPreferences.setGoalHours(20)
            assertEquals(20, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setGoalHours coerces out-of-range values`() = runTest {
        goalPreferences.goalHoursFlow.test {
            awaitItem()
            goalPreferences.setGoalHours(30)
            assertEquals(GoalPreferences.MAX_GOAL_HOURS, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `clearTrackingState resets tracking metadata and preserves goalHours`() = runTest {
        goalPreferences.setGoalHours(16)
        goalPreferences.setLastNotifiedWearDayStart(12345L)
        goalPreferences.setLastPauseNotifiedSessionId(42L)
        goalPreferences.setLastPauseNotifiedTime(99999L)
        goalPreferences.setLastMaintenanceDate("2026-09-12")
        goalPreferences.setNextTestDateOverride(java.time.Instant.parse("2026-12-01T00:00:00Z"))

        goalPreferences.clearTrackingState()

        assertEquals(16, goalPreferences.getGoalHours())
        assertEquals(-1L, goalPreferences.getLastNotifiedWearDayStart())
        assertEquals(-1L, goalPreferences.getLastPauseNotifiedSessionId())
        assertEquals(0L, goalPreferences.getLastPauseNotifiedTime())
        assertEquals("", goalPreferences.getLastMaintenanceDate())
        assertEquals(null, goalPreferences.getNextTestDateOverride())
    }
}
