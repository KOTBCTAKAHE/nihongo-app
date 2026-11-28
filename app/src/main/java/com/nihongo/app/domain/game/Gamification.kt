package com.nihongo.app.domain.game

/** Очки опыта (XP), уровни и звания. Чистая логика — покрыта тестами. */
object Xp {
    const val CORRECT_ANSWER = 10
    const val LESSON_COMPLETE = 20
    const val PERFECT_BONUS = 20
    const val REVIEW_CARD = 5
    const val REVIEW_AGAIN = 1
    const val EXAM_ATTEMPT = 30
    const val EXAM_PASSED = 150
    const val COMBO_STEP = 5 // каждые 5 верных подряд — +5 XP бонуса

    fun forLesson(firstTryCorrect: Int, passed: Boolean, perfect: Boolean, maxCombo: Int): Int =
        firstTryCorrect * CORRECT_ANSWER +
            (if (passed) LESSON_COMPLETE else 0) +
            (if (perfect) PERFECT_BONUS else 0) +
            (maxCombo / COMBO_STEP) * COMBO_STEP

    /** Сколько XP нужно, чтобы перейти с уровня [level] на следующий. */
    fun toNext(level: Int): Int = 100 + (level - 1) * 50

    data class LevelInfo(val level: Int, val intoLevel: Int, val needed: Int, val rank: Rank) {
        val fraction: Float get() = intoLevel.toFloat() / needed
    }

    fun levelOf(totalXp: Int): LevelInfo {
        var level = 1
        var left = totalXp.coerceAtLeast(0)
        while (left >= toNext(level)) {
            left -= toNext(level)
            level++
        }
        return LevelInfo(level, left, toNext(level), Rank.of(level))
    }
}

enum class Rank(val fromLevel: Int, val japanese: String, val titleRu: String) {
    BEGINNER(1, "初心者", "Новичок"),
    APPRENTICE(3, "見習い", "Ученик"),
    STUDENT(6, "学生", "Студент"),
    SENPAI(10, "先輩", "Сэмпай"),
    EXPERT(15, "達人", "Знаток"),
    SENSEI(21, "先生", "Сэнсэй"),
    SAMURAI(28, "侍", "Самурай"),
    SHOGUN(36, "将軍", "Сёгун");

    companion object {
        fun of(level: Int): Rank = entries.last { level >= it.fromLevel }
    }
}

/** Снимок статистики для проверки достижений. */
data class PlayerStats(
    val lessonsCompleted: Int = 0,
    val perfectLessons: Int = 0,
    val kanaLearned: Int = 0,
    val kanaTotal: Int = 0,
    val wordsLearned: Int = 0,
    val kanjiLearned: Int = 0,
    val grammarLearned: Int = 0,
    val streak: Int = 0,
    val longestStreak: Int = 0,
    val totalXp: Int = 0,
    val reviews: Int = 0,
    val examsPassed: Set<String> = emptySet(),
    val hiraganaDone: Boolean = false,
    val katakanaDone: Boolean = false,
)

data class Achievement(
    val id: String,
    val icon: String,
    val title: String,
    val description: String,
    val target: Int,
    val progress: (PlayerStats) -> Int,
) {
    fun current(s: PlayerStats): Int = progress(s).coerceAtMost(target)
    fun unlocked(s: PlayerStats): Boolean = progress(s) >= target
}

object Achievements {
    val all: List<Achievement> = listOf(
        Achievement("first_lesson", "🌱", "Первый шаг", "Пройдите первый урок", 1) { it.lessonsCompleted },
        Achievement("lessons_10", "📗", "Разогрев", "Пройдите 10 уроков", 10) { it.lessonsCompleted },
        Achievement("lessons_50", "📚", "Книжный червь", "Пройдите 50 уроков", 50) { it.lessonsCompleted },
        Achievement("lessons_150", "🏯", "Путь самурая", "Пройдите 150 уроков", 150) { it.lessonsCompleted },
        Achievement("perfect_1", "💯", "Без ошибок", "Пройдите урок на 100%", 1) { it.perfectLessons },
        Achievement("perfect_20", "🎯", "Снайпер", "20 уроков на 100%", 20) { it.perfectLessons },
        Achievement("hiragana", "あ", "Хирагана покорена", "Пройдите все уроки хираганы", 1) { if (it.hiraganaDone) 1 else 0 },
        Achievement("katakana", "ア", "Катакана покорена", "Пройдите все уроки катаканы", 1) { if (it.katakanaDone) 1 else 0 },
        Achievement("words_100", "🗣️", "Сто слов", "Выучите 100 слов", 100) { it.wordsLearned },
        Achievement("words_500", "📖", "Полиглот", "Выучите 500 слов", 500) { it.wordsLearned },
        Achievement("words_1000", "🐉", "Словарный дракон", "Выучите 1000 слов", 1000) { it.wordsLearned },
        Achievement("kanji_50", "字", "Иероглифист", "Выучите 50 кандзи", 50) { it.kanjiLearned },
        Achievement("kanji_200", "書", "Каллиграф", "Выучите 200 кандзи", 200) { it.kanjiLearned },
        Achievement("grammar_20", "🧩", "Грамматик", "Изучите 20 тем грамматики", 20) { it.grammarLearned },
        Achievement("streak_3", "🔥", "Три дня подряд", "Серия из 3 дней", 3) { it.longestStreak },
        Achievement("streak_7", "🔥", "Неделя огня", "Серия из 7 дней", 7) { it.longestStreak },
        Achievement("streak_30", "☄️", "Месяц без пропусков", "Серия из 30 дней", 30) { it.longestStreak },
        Achievement("reviews_100", "🔁", "Повторение — мать учения", "Повторите 100 карточек", 100) { it.reviews },
        Achievement("reviews_1000", "🧠", "Железная память", "Повторите 1000 карточек", 1000) { it.reviews },
        Achievement("xp_1000", "⭐", "Тысяча очков", "Наберите 1000 XP", 1000) { it.totalXp },
        Achievement("xp_10000", "🌟", "Звезда додзё", "Наберите 10 000 XP", 10000) { it.totalXp },
        Achievement("n5", "🎌", "Сдал бы N5", "Сдайте пробный тест N5", 1) { if ("N5" in it.examsPassed) 1 else 0 },
        Achievement("n4", "🗻", "Сдал бы N4", "Сдайте пробный тест N4", 1) { if ("N4" in it.examsPassed) 1 else 0 },
    )

    fun unlocked(s: PlayerStats): List<Achievement> = all.filter { it.unlocked(s) }

    /** Новые достижения, которых нет среди уже показанных. */
    fun fresh(s: PlayerStats, seen: Set<String>): List<Achievement> = unlocked(s).filter { it.id !in seen }
}
