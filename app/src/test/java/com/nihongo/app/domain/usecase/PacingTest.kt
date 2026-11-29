package com.nihongo.app.domain.usecase

import com.nihongo.app.domain.model.LessonState
import com.nihongo.app.domain.usecase.LessonUnlockPolicy.Entry
import com.nihongo.app.domain.usecase.LessonUnlockPolicy.Pacing
import org.junit.Assert.assertEquals
import org.junit.Test

class PacingTest {
    private val guided = Pacing(guided = true, lessonsPerDay = 2, completedToday = 0)

    @Test fun `next lesson waits for consolidation`() {
        val l = listOf(Entry("a", 0, true, consolidated = false), Entry("b", 1, true))
        val s = LessonUnlockPolicy.compute(l, setOf("a"), guided)
        assertEquals(LessonState.NEEDS_REVIEW, s["b"])
    }

    @Test fun `consolidated lesson opens next`() {
        val l = listOf(Entry("a", 0, true, consolidated = true), Entry("b", 1, true))
        assertEquals(LessonState.AVAILABLE, LessonUnlockPolicy.compute(l, setOf("a"), guided)["b"])
    }

    @Test fun `daily limit blocks new lessons but not reviews`() {
        val l = listOf(Entry("a", 0, true), Entry("r", 1, true, isNew = false), Entry("b", 2, true))
        val p = guided.copy(completedToday = 2)
        assertEquals(LessonState.TOMORROW, LessonUnlockPolicy.compute(l, emptySet(), p)["a"])
        val s = LessonUnlockPolicy.compute(l, setOf("a"), p)
        assertEquals(LessonState.AVAILABLE, s["r"])
        assertEquals(LessonState.LOCKED, s["b"])
    }

    @Test fun `free mode ignores pacing`() {
        val l = listOf(Entry("a", 0, true, consolidated = false), Entry("b", 1, true))
        val s = LessonUnlockPolicy.compute(l, setOf("a"), Pacing(guided = false, lessonsPerDay = 0, completedToday = 9))
        assertEquals(LessonState.AVAILABLE, s["b"])
    }

    @Test fun `travel track opens after prerequisite and runs in parallel`() {
        val l = listOf(
            Entry("k", 0, true),
            Entry("t1", 1, true, track = "travel"),
            Entry("n1", 2, true),
        )
        val before = LessonUnlockPolicy.compute(l, emptySet(), prerequisites = mapOf("travel" to "k"))
        assertEquals(LessonState.LOCKED, before["t1"])
        val after = LessonUnlockPolicy.compute(l, setOf("k"), prerequisites = mapOf("travel" to "k"))
        assertEquals(LessonState.AVAILABLE, after["t1"])
        assertEquals(LessonState.AVAILABLE, after["n1"])
    }
}
