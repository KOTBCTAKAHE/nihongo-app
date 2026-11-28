package com.nihongo.app.domain.model

/** Крупные блоки учебного пути. Порядок enum = порядок прохождения. */
enum class Stage(val titleRu: String, val shortRu: String) {
    HIRAGANA("Хирагана", "ひらがな"),
    KATAKANA("Катакана", "カタカナ"),
    N5("JLPT N5", "N5"),
    N4("JLPT N4", "N4");

    /** На каких этапах по умолчанию показываем ромадзи. */
    val isKanaStage: Boolean get() = this == HIRAGANA || this == KATAKANA

    companion object {
        fun fromId(id: String): Stage = entries.firstOrNull { it.name == id } ?: HIRAGANA
    }
}

enum class ItemType { KANA, WORD, KANJI, GRAMMAR }

enum class LessonKind { LESSON, REVIEW, EXAM }

enum class LessonState { LOCKED, AVAILABLE, COMPLETED }

data class Lesson(
    val id: String,
    val unitId: String,
    val stage: Stage,
    val orderIndex: Int,
    val globalOrder: Int,
    val kind: LessonKind,
    val title: String,
    val explanation: String,
    val itemCount: Int,
)

data class LessonWithState(val lesson: Lesson, val state: LessonState, val bestScore: Int?)

data class CourseUnit(
    val id: String,
    val stage: Stage,
    val orderIndex: Int,
    val title: String,
    val description: String,
    val lessons: List<LessonWithState>,
) {
    val completedCount: Int get() = lessons.count { it.state == LessonState.COMPLETED }
}

data class StudyItem(
    val id: String,
    val type: ItemType,
    val stage: Stage,
    val lessonId: String?,
    val japanese: String,
    val reading: String,
    val romaji: String,
    val meaning: String,
    val learned: Boolean = false,
)

data class StageProgress(val stage: Stage, val completedLessons: Int, val totalLessons: Int) {
    val fraction: Float get() = if (totalLessons == 0) 0f else completedLessons.toFloat() / totalLessons
}

enum class ThemeMode(val titleRu: String) { SYSTEM("Как в системе"), LIGHT("Светлая"), DARK("Тёмная") }

enum class RomajiMode(val titleRu: String) {
    KANA_STAGES("Только на этапе каны"),
    ALWAYS("Всегда"),
    NEVER("Никогда"),
}

enum class GoalType(val titleRu: String) { MINUTES("Минуты"), CARDS("Карточки") }

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showFurigana: Boolean = true,
    val romajiMode: RomajiMode = RomajiMode.KANA_STAGES,
    val newItemsPerDay: Int = 10,
    val goalType: GoalType = GoalType.MINUTES,
    val goalValue: Int = 10,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val japaneseFontScale: Float = 1.15f,
) {
    fun showRomajiFor(stage: Stage): Boolean = when (romajiMode) {
        RomajiMode.ALWAYS -> true
        RomajiMode.NEVER -> false
        RomajiMode.KANA_STAGES -> stage.isKanaStage
    }
}

data class DayActivity(
    val date: String, // ISO yyyy-MM-dd
    val studySeconds: Long,
    val reviews: Int,
    val newItems: Int,
    val correct: Int,
    val answered: Int,
)
