package com.nihongo.app.domain.usecase

import com.nihongo.app.domain.model.LessonState

/**
 * Открытие уроков.
 *
 * Внутри одной ветки (track) путь строго последовательный: урок открыт, только если пройден предыдущий.
 * Ветка может требовать пройденный урок другой ветки ([prerequisites]: track → id урока).
 *
 * В рекомендуемом темпе ([Pacing.guided]) дополнительно:
 *  • новый урок открывается, только когда элементы предыдущего закреплены повторением (NEEDS_REVIEW);
 *  • новых уроков в день — не больше лимита (TOMORROW). Уроки-повторения в лимит не входят.
 */
object LessonUnlockPolicy {

    data class Entry(
        val id: String,
        val globalOrder: Int,
        val hasContent: Boolean,
        val track: String = MAIN,
        /** Урок с новым материалом (входит в дневной лимит). */
        val isNew: Boolean = true,
        /** Все элементы урока прошли хотя бы одно повторение. */
        val consolidated: Boolean = true,
    )

    data class Pacing(val guided: Boolean = false, val lessonsPerDay: Int = Int.MAX_VALUE, val completedToday: Int = 0)

    const val MAIN = "main"

    fun compute(
        lessons: List<Entry>,
        completedIds: Set<String>,
        pacing: Pacing = Pacing(),
        prerequisites: Map<String, String> = emptyMap(),
    ): Map<String, LessonState> {
        val result = LinkedHashMap<String, LessonState>()
        val limitReached = pacing.guided && pacing.completedToday >= pacing.lessonsPerDay
        for ((track, list) in lessons.groupBy { it.track }) {
            val prereq = prerequisites[track]
            var prevCompleted = prereq == null || prereq in completedIds
            var prevConsolidated = true
            for (lesson in list.sortedBy { it.globalOrder }) {
                val state = when {
                    lesson.id in completedIds -> LessonState.COMPLETED
                    !prevCompleted || !lesson.hasContent -> LessonState.LOCKED
                    pacing.guided && !prevConsolidated -> LessonState.NEEDS_REVIEW
                    lesson.isNew && limitReached -> LessonState.TOMORROW
                    else -> LessonState.AVAILABLE
                }
                result[lesson.id] = state
                prevCompleted = state == LessonState.COMPLETED
                prevConsolidated = lesson.consolidated
            }
        }
        return lessons.sortedBy { it.globalOrder }.associate { it.id to result.getValue(it.id) }
    }
}
