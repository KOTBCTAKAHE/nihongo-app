package com.nihongo.app.domain.usecase

import java.time.LocalDate

/**
 * Серия дней: сколько дней подряд выполнялась ежедневная цель.
 * Если сегодня цель ещё не выполнена, серия считается по вчерашний день (не обрывается до полуночи).
 */
object StreakCalculator {

    fun currentStreak(goalMetDays: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in goalMetDays) today else today.minusDays(1)
        var streak = 0
        while (day in goalMetDays) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    fun longestStreak(goalMetDays: Set<LocalDate>): Int {
        var best = 0
        for (d in goalMetDays) {
            if (d.minusDays(1) in goalMetDays) continue // не начало серии
            var len = 0
            var cur = d
            while (cur in goalMetDays) {
                len++
                cur = cur.plusDays(1)
            }
            best = maxOf(best, len)
        }
        return best
    }
}
