package com.nihongo.app.domain.srs

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Оценка ответа пользователя. value совпадает с нумерацией FSRS (1..4). */
enum class Rating(val value: Int, val titleRu: String) {
    AGAIN(1, "Не помню"),
    HARD(2, "Трудно"),
    GOOD(3, "Хорошо"),
    EASY(4, "Легко");

    companion object {
        fun fromValue(v: Int): Rating = entries.first { it.value == v }
    }
}

enum class CardState(val value: Int) {
    NEW(0), LEARNING(1), REVIEW(2), RELEARNING(3);

    companion object {
        fun fromValue(v: Int): CardState = entries.firstOrNull { it.value == v } ?: NEW
    }
}

/** Состояние карточки интервального повторения. Время — epoch millis. */
data class SrsCard(
    val itemId: String,
    val state: CardState = CardState.NEW,
    val due: Long = 0L,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReview: Long? = null,
    val scheduledDays: Int = 0,
)

data class ReviewOutcome(val card: SrsCard, val elapsedDays: Double, val intervalMillis: Long)

/**
 * Реализация FSRS-5 (Free Spaced Repetition Scheduler) с короткими шагами обучения.
 *
 * Формулы: https://github.com/open-spaced-repetition/fsrs4anki/wiki/The-Algorithm
 */
class Fsrs(
    private val w: DoubleArray = DEFAULT_WEIGHTS,
    val desiredRetention: Double = 0.9,
    val maximumIntervalDays: Int = 36500,
    private val learningStepsMinutes: IntArray = intArrayOf(1, 10),
    private val relearningStepMinutes: Int = 10,
) {
    init {
        require(w.size == 19) { "FSRS-5 требует 19 параметров" }
        require(desiredRetention in 0.7..0.99)
    }

    /** Вероятность вспомнить через [elapsedDays] при стабильности [stability]. */
    fun retrievability(elapsedDays: Double, stability: Double): Double {
        if (stability <= 0.0) return 0.0
        return (1.0 + FACTOR * elapsedDays / stability).pow(DECAY)
    }

    /** Интервал (в днях) до следующего повторения для заданной стабильности. */
    fun nextIntervalDays(stability: Double): Int {
        val raw = stability / FACTOR * (desiredRetention.pow(1.0 / DECAY) - 1.0)
        return raw.roundToInt().coerceIn(1, maximumIntervalDays)
    }

    fun initStability(rating: Rating): Double = max(w[rating.value - 1], 0.1)

    fun initDifficulty(rating: Rating): Double =
        clampDifficulty(w[4] - exp(w[5] * (rating.value - 1)) + 1.0)

    fun nextDifficulty(d: Double, rating: Rating): Double {
        val delta = -w[6] * (rating.value - 3)
        val damped = d + delta * (10.0 - d) / 9.0
        val reverted = w[7] * initDifficulty(Rating.EASY) + (1.0 - w[7]) * damped
        return clampDifficulty(reverted)
    }

    fun recallStability(d: Double, s: Double, r: Double, rating: Rating): Double {
        val hardPenalty = if (rating == Rating.HARD) w[15] else 1.0
        val easyBonus = if (rating == Rating.EASY) w[16] else 1.0
        val inc = exp(w[8]) * (11.0 - d) * s.pow(-w[9]) * (exp(w[10] * (1.0 - r)) - 1.0) * hardPenalty * easyBonus
        return s * (inc + 1.0)
    }

    fun forgetStability(d: Double, s: Double, r: Double): Double {
        val sf = w[11] * d.pow(-w[12]) * ((s + 1.0).pow(w[13]) - 1.0) * exp(w[14] * (1.0 - r))
        return min(sf, s)
    }

    fun shortTermStability(s: Double, rating: Rating): Double =
        max(s * exp(w[17] * (rating.value - 3 + w[18])), 0.1)

    /** Применяет оценку к карточке в момент [now] и возвращает новое состояние. */
    fun review(card: SrsCard, rating: Rating, now: Long): ReviewOutcome {
        val elapsedDays = card.lastReview?.let { max(0.0, (now - it).toDouble() / DAY_MS) } ?: 0.0
        val next: SrsCard
        val intervalMs: Long

        when (card.state) {
            CardState.NEW -> {
                val s = initStability(rating)
                val d = initDifficulty(rating)
                when (rating) {
                    Rating.AGAIN, Rating.HARD, Rating.GOOD -> {
                        intervalMs = minutes(
                            when (rating) {
                                Rating.AGAIN -> learningStepsMinutes.first()
                                Rating.HARD -> (learningStepsMinutes.first() + learningStepsMinutes.last()) / 2
                                else -> learningStepsMinutes.last()
                            }
                        )
                        next = card.copy(state = CardState.LEARNING, stability = s, difficulty = d, scheduledDays = 0)
                    }
                    Rating.EASY -> {
                        val days = nextIntervalDays(s)
                        intervalMs = days * DAY_MS
                        next = card.copy(state = CardState.REVIEW, stability = s, difficulty = d, scheduledDays = days)
                    }
                }
            }

            CardState.LEARNING, CardState.RELEARNING -> {
                val s = shortTermStability(card.stability, rating)
                val d = nextDifficulty(card.difficulty, rating)
                when (rating) {
                    Rating.AGAIN -> {
                        intervalMs = minutes(learningStepsMinutes.first())
                        next = card.copy(stability = s, difficulty = d, scheduledDays = 0)
                    }
                    Rating.HARD -> {
                        intervalMs = minutes(learningStepsMinutes.last())
                        next = card.copy(stability = s, difficulty = d, scheduledDays = 0)
                    }
                    Rating.GOOD -> {
                        val days = nextIntervalDays(s)
                        intervalMs = days * DAY_MS
                        next = card.copy(state = CardState.REVIEW, stability = s, difficulty = d, scheduledDays = days)
                    }
                    Rating.EASY -> {
                        val goodDays = nextIntervalDays(s)
                        val easyS = shortTermStability(card.stability, Rating.EASY)
                        val days = max(nextIntervalDays(easyS), goodDays + 1)
                        intervalMs = days * DAY_MS
                        next = card.copy(state = CardState.REVIEW, stability = easyS, difficulty = d, scheduledDays = days)
                    }
                }
            }

            CardState.REVIEW -> {
                val r = retrievability(elapsedDays, card.stability)
                val d = nextDifficulty(card.difficulty, rating)
                if (rating == Rating.AGAIN) {
                    val s = forgetStability(card.difficulty, card.stability, r)
                    intervalMs = minutes(relearningStepMinutes)
                    next = card.copy(
                        state = CardState.RELEARNING, stability = s, difficulty = d,
                        lapses = card.lapses + 1, scheduledDays = 0,
                    )
                } else {
                    val hardS = recallStability(card.difficulty, card.stability, r, Rating.HARD)
                    val goodS = recallStability(card.difficulty, card.stability, r, Rating.GOOD)
                    val easyS = recallStability(card.difficulty, card.stability, r, Rating.EASY)
                    var hardI = nextIntervalDays(hardS)
                    var goodI = nextIntervalDays(goodS)
                    hardI = min(hardI, goodI)
                    goodI = max(goodI, hardI + 1)
                    val easyI = max(nextIntervalDays(easyS), goodI + 1)
                    val (s, days) = when (rating) {
                        Rating.HARD -> hardS to hardI
                        Rating.GOOD -> goodS to goodI
                        else -> easyS to easyI
                    }
                    intervalMs = days * DAY_MS
                    next = card.copy(state = CardState.REVIEW, stability = s, difficulty = d, scheduledDays = days)
                }
            }
        }

        val result = next.copy(due = now + intervalMs, reps = card.reps + 1, lastReview = now)
        return ReviewOutcome(result, elapsedDays, intervalMs)
    }

    /** Предпросмотр интервалов для всех четырёх кнопок (для подписей на кнопках). */
    fun preview(card: SrsCard, now: Long): Map<Rating, Long> =
        Rating.entries.associateWith { review(card, it, now).intervalMillis }

    private fun clampDifficulty(d: Double) = d.coerceIn(1.0, 10.0)
    private fun minutes(m: Int): Long = m * 60_000L

    companion object {
        const val DECAY = -0.5
        const val FACTOR = 19.0 / 81.0
        const val DAY_MS = 86_400_000L

        val DEFAULT_WEIGHTS = doubleArrayOf(
            0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046,
            1.54575, 0.1192, 1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315,
            2.9898, 0.51655, 0.6621,
        )
    }
}

/** Человекочитаемый интервал: «1 мин», «10 мин», «3 дн.», «2 мес.». */
fun formatInterval(ms: Long): String {
    val minutes = ms / 60_000L
    val days = ms / Fsrs.DAY_MS
    return when {
        minutes < 60 -> "${max(1, minutes)} мин"
        days < 1 -> "${minutes / 60} ч"
        days < 30 -> "$days дн."
        days < 365 -> "${days / 30} мес."
        else -> "%.1f г.".format(days / 365.0)
    }
}
