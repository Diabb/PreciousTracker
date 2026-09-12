package com.diabb.precioustracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalCalculatorTest {

    @Test
    fun dailyGoalMillis_defaultIs15Hours() {
        val calculator = GoalCalculator(15)
        assertEquals(15 * 3_600_000L, calculator.dailyGoalMillis)
    }

    @Test
    fun calculateProgress_zero_returnsZero() {
        val calculator = GoalCalculator(15)
        assertEquals(0f, calculator.calculateProgress(0L), 0.0001f)
    }

    @Test
    fun calculateProgress_halfway_returnsHalf() {
        val calculator = GoalCalculator(15)
        val half = 7.5 * 3_600_000L
        assertEquals(0.5f, calculator.calculateProgress(half.toLong()), 0.0001f)
    }

    @Test
    fun calculateProgress_atGoal_returnsOne() {
        val calculator = GoalCalculator(15)
        assertEquals(1f, calculator.calculateProgress(15 * 3_600_000L), 0.0001f)
    }

    @Test
    fun calculateProgress_overGoal_cappedAtOne() {
        val calculator = GoalCalculator(15)
        assertEquals(1f, calculator.calculateProgress(20 * 3_600_000L), 0.0001f)
    }

    @Test
    fun isGoalReached_belowGoal_returnsFalse() {
        val calculator = GoalCalculator(15)
        assertFalse(calculator.isGoalReached(14 * 3_600_000L))
    }

    @Test
    fun isGoalReached_atGoal_returnsTrue() {
        val calculator = GoalCalculator(15)
        assertTrue(calculator.isGoalReached(15 * 3_600_000L))
    }

    @Test
    fun isGoalReached_overGoal_returnsTrue() {
        val calculator = GoalCalculator(15)
        assertTrue(calculator.isGoalReached(16 * 3_600_000L))
    }

    @Test
    fun customGoalHours_changesGoalMillis() {
        val calculator = GoalCalculator(10)
        assertEquals(10 * 3_600_000L, calculator.dailyGoalMillis)
        assertTrue(calculator.isGoalReached(10 * 3_600_000L))
        assertFalse(calculator.isGoalReached(9 * 3_600_000L))
    }
}
