package com.nihongo.app.domain.srs

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Ежедневная очередь: сначала повторения (по сроку), затем новые карточки в пределах дневного лимита. */
object ReviewQueue {

    fun build(due: List<SrsCard>, newCards: List<SrsCard>, newLimit: Int, introducedToday: Int): List<SrsCard> {
        val reviews = due.filter { it.state != CardState.NEW }.sortedBy { it.due }
        val left = (newLimit - introducedToday).coerceAtLeast(0)
        val fresh = newCards.filter { it.state == CardState.NEW }.sortedBy { it.due }.take(left)
        return reviews + fresh
    }

    fun newLeft(newLimit: Int, introducedToday: Int) = (newLimit - introducedToday).coerceAtLeast(0)

    /**
     * Прогноз повторений на [days] дней: индекс 0 — сегодня (включая просроченные).
     */
    fun forecast(dueTimes: List<Long>, today: LocalDate, zone: ZoneId, days: Int = 7): IntArray {
        val result = IntArray(days)
        for (t in dueTimes) {
            val d = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
            val idx = (d.toEpochDay() - today.toEpochDay()).toInt().coerceAtLeast(0)
            if (idx < days) result[idx]++
        }
        return result
    }
}
