package com.nihongo.app.domain.exercise

/**
 * Прохождение урока: упражнения по очереди; ошибочные возвращаются в конец очереди
 * (не более [maxRepeats] раз). Оценка считается по ответам с первой попытки.
 */
class LessonSession(exercises: List<Exercise>, private val maxRepeats: Int = 2) {

    private data class Entry(val exercise: Exercise, val firstTry: Boolean, val repeats: Int)

    private val queue = ArrayDeque(exercises.map { Entry(it, firstTry = true, repeats = 0) })

    val total: Int = exercises.size
    var firstTryCorrect: Int = 0; private set
    var answered: Int = 0; private set
    var correctAnswers: Int = 0; private set
    private var originalsDone = 0
    private val _mistakes = LinkedHashSet<String>()
    val mistakes: Set<String> get() = _mistakes

    val current: Exercise? get() = queue.firstOrNull()?.exercise
    val isFinished: Boolean get() = queue.isEmpty()
    val remaining: Int get() = queue.size

    /** Доля пройденных исходных упражнений (для прогресс-бара). */
    val progress: Float get() = if (total == 0) 1f else originalsDone.toFloat() / total

    /** Оценка 0..100 по ответам с первой попытки. */
    val score: Int get() = if (total == 0) 100 else firstTryCorrect * 100 / total

    fun submit(correct: Boolean) {
        val entry = queue.removeFirstOrNull() ?: return
        answered++
        if (entry.firstTry) originalsDone++
        if (correct) {
            correctAnswers++
            if (entry.firstTry) firstTryCorrect++
        } else {
            entry.exercise.itemId?.let(_mistakes::add)
            if (entry.repeats < maxRepeats) queue.addLast(entry.copy(firstTry = false, repeats = entry.repeats + 1))
        }
    }

    companion object {
        /** Порог прохождения урока, %. */
        const val PASS_SCORE = 50
    }
}
