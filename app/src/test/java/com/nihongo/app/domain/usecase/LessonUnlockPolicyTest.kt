package com.nihongo.app.domain.usecase

import com.nihongo.app.domain.model.LessonState
import org.junit.Assert.assertEquals
import org.junit.Test

class LessonUnlockPolicyTest {

    private val lessons = listOf(
        LessonUnlockPolicy.Entry("a", 0, true),
        LessonUnlockPolicy.Entry("b", 1, true),
        LessonUnlockPolicy.Entry("c", 2, true),
    )

    @Test
    fun `only first lesson is open at start`() {
        val s = LessonUnlockPolicy.compute(lessons, emptySet())
        assertEquals(listOf(LessonState.AVAILABLE, LessonState.LOCKED, LessonState.LOCKED), s.values.toList())
    }

    @Test
    fun `completing a lesson opens the next one`() {
        val s = LessonUnlockPolicy.compute(lessons, setOf("a"))
        assertEquals(LessonState.COMPLETED, s["a"])
        assertEquals(LessonState.AVAILABLE, s["b"])
        assertEquals(LessonState.LOCKED, s["c"])
    }

    @Test
    fun `order is taken from globalOrder not list order`() {
        val shuffled = listOf(lessons[2], lessons[0], lessons[1])
        val s = LessonUnlockPolicy.compute(shuffled, setOf("a", "b"))
        assertEquals(LessonState.AVAILABLE, s["c"])
    }

    @Test
    fun `lesson without content stays locked and blocks the path`() {
        val withEmpty = listOf(
            LessonUnlockPolicy.Entry("a", 0, true),
            LessonUnlockPolicy.Entry("empty", 1, false),
            LessonUnlockPolicy.Entry("c", 2, true),
        )
        val s = LessonUnlockPolicy.compute(withEmpty, setOf("a"))
        assertEquals(LessonState.LOCKED, s["empty"])
        assertEquals(LessonState.LOCKED, s["c"])
    }

    @Test
    fun `everything completed`() {
        val s = LessonUnlockPolicy.compute(lessons, setOf("a", "b", "c"))
        assertEquals(setOf(LessonState.COMPLETED), s.values.toSet())
    }
}
