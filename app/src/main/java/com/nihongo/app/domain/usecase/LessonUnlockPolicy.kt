package com.nihongo.app.domain.usecase

import com.nihongo.app.domain.model.LessonState

/**
 * Строго последовательный учебный путь: урок открыт, только если пройден предыдущий
 * (по глобальному порядку, сквозь все блоки). Первый урок открыт всегда.
 * Пустые уроки-заглушки (контент ещё не добавлен) остаются закрытыми и блокируют дальнейший путь.
 */
object LessonUnlockPolicy {

    data class Entry(val id: String, val globalOrder: Int, val hasContent: Boolean)

    fun compute(lessons: List<Entry>, completedIds: Set<String>): Map<String, LessonState> {
        val result = LinkedHashMap<String, LessonState>()
        var previousCompleted = true
        for (lesson in lessons.sortedBy { it.globalOrder }) {
            val state = when {
                lesson.id in completedIds -> LessonState.COMPLETED
                previousCompleted && lesson.hasContent -> LessonState.AVAILABLE
                else -> LessonState.LOCKED
            }
            result[lesson.id] = state
            previousCompleted = state == LessonState.COMPLETED
        }
        return result
    }
}
