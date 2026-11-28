package com.nihongo.app.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StreakCalculatorTest {

    private val today = LocalDate.of(2026, 11, 28)
    private fun days(vararg back: Long) = back.map { today.minusDays(it) }.toSet()

    @Test fun `no activity gives zero`() = assertEquals(0, StreakCalculator.currentStreak(emptySet(), today))

    @Test fun `streak including today`() = assertEquals(3, StreakCalculator.currentStreak(days(0, 1, 2), today))

    @Test fun `today not yet done keeps yesterday streak`() =
        assertEquals(2, StreakCalculator.currentStreak(days(1, 2), today))

    @Test fun `gap breaks streak`() = assertEquals(1, StreakCalculator.currentStreak(days(0, 2, 3), today))

    @Test fun `missed yesterday and today resets`() = assertEquals(0, StreakCalculator.currentStreak(days(2, 3), today))

    @Test fun `longest streak`() = assertEquals(4, StreakCalculator.longestStreak(days(0, 1, 5, 6, 7, 8, 10)))
}
