package com.nihongo.app.domain.srs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsTest {

    private val fsrs = Fsrs()
    private val t0 = 1_700_000_000_000L
    private val day = Fsrs.DAY_MS

    @Test
    fun `retrievability equals desired retention after one stability interval`() {
        assertEquals(0.9, fsrs.retrievability(10.0, 10.0), 1e-9)
        assertEquals(1.0, fsrs.retrievability(0.0, 5.0), 1e-9)
    }

    @Test
    fun `next interval equals stability at 90 percent retention`() {
        assertEquals(10, fsrs.nextIntervalDays(10.0))
        assertEquals(1, fsrs.nextIntervalDays(0.2)) // не меньше дня
    }

    @Test
    fun `new card again goes to learning with short step`() {
        val out = fsrs.review(SrsCard("x"), Rating.AGAIN, t0)
        assertEquals(CardState.LEARNING, out.card.state)
        assertEquals(60_000L, out.intervalMillis)
        assertEquals(1, out.card.reps)
        assertEquals(t0, out.card.lastReview)
    }

    @Test
    fun `new card easy graduates immediately`() {
        val out = fsrs.review(SrsCard("x"), Rating.EASY, t0)
        assertEquals(CardState.REVIEW, out.card.state)
        assertTrue(out.card.scheduledDays >= 1)
        assertEquals(t0 + out.card.scheduledDays * day, out.card.due)
    }

    @Test
    fun `initial difficulty decreases with better rating and is clamped`() {
        val d = Rating.entries.map { fsrs.initDifficulty(it) }
        assertTrue(d.zipWithNext().all { (a, b) -> a > b })
        assertTrue(d.all { it in 1.0..10.0 })
    }

    @Test
    fun `learning card graduates on good`() {
        val learning = fsrs.review(SrsCard("x"), Rating.GOOD, t0).card
        val out = fsrs.review(learning, Rating.GOOD, t0 + 10 * 60_000L)
        assertEquals(CardState.REVIEW, out.card.state)
        assertTrue(out.card.scheduledDays >= 1)
    }

    @Test
    fun `review intervals are ordered hard lt good lt easy`() {
        val card = reviewCard()
        val now = card.due
        val hard = fsrs.review(card, Rating.HARD, now).card.scheduledDays
        val good = fsrs.review(card, Rating.GOOD, now).card.scheduledDays
        val easy = fsrs.review(card, Rating.EASY, now).card.scheduledDays
        assertTrue("hard=$hard good=$good", hard < good)
        assertTrue("good=$good easy=$easy", good < easy)
    }

    @Test
    fun `successful review increases stability`() {
        val card = reviewCard()
        val out = fsrs.review(card, Rating.GOOD, card.due)
        assertTrue(out.card.stability > card.stability)
        assertTrue(out.card.scheduledDays > card.scheduledDays)
    }

    @Test
    fun `lapse moves card to relearning and lowers stability`() {
        val card = reviewCard()
        val out = fsrs.review(card, Rating.AGAIN, card.due)
        assertEquals(CardState.RELEARNING, out.card.state)
        assertEquals(card.lapses + 1, out.card.lapses)
        assertTrue(out.card.stability <= card.stability)
        assertEquals(10 * 60_000L, out.intervalMillis)
    }

    @Test
    fun `difficulty stays within bounds after many agains`() {
        var card = reviewCard()
        var now = card.due
        repeat(30) {
            card = fsrs.review(card, Rating.AGAIN, now).card
            now += day
        }
        assertTrue(card.difficulty in 1.0..10.0)
        assertTrue(card.stability > 0.0)
    }

    @Test
    fun `interval grows over repeated good reviews`() {
        var card = reviewCard()
        val intervals = mutableListOf<Int>()
        repeat(5) {
            card = fsrs.review(card, Rating.GOOD, card.due).card
            intervals += card.scheduledDays
        }
        assertTrue(intervals.toString(), intervals.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun `format interval`() {
        assertEquals("1 мин", formatInterval(60_000))
        assertEquals("10 мин", formatInterval(600_000))
        assertEquals("3 дн.", formatInterval(3 * day))
        assertEquals("2 мес.", formatInterval(65 * day))
    }

    private fun reviewCard(): SrsCard {
        val learning = fsrs.review(SrsCard("x"), Rating.GOOD, t0).card
        return fsrs.review(learning, Rating.GOOD, t0 + 600_000L).card
    }
}
