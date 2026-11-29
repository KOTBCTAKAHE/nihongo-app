package com.nihongo.app.domain.model

import kotlinx.serialization.Serializable

/** Крупные блоки учебного пути. Порядок enum = порядок прохождения. */
enum class Stage(val titleRu: String, val shortRu: String) {
    HIRAGANA("Хирагана", "ひらがな"),
    KATAKANA("Катакана", "カタカナ"),
    TRAVEL("В поездку", "旅"),
    N5("JLPT N5", "N5"),
    N4("JLPT N4", "N4");

    /** На каких этапах по умолчанию показываем ромадзи. */
    val isKanaStage: Boolean get() = this == HIRAGANA || this == KATAKANA

    companion object {
        fun fromId(id: String): Stage = entries.firstOrNull { it.name == id } ?: HIRAGANA
    }
}

enum class ItemType { KANA, WORD, KANJI, GRAMMAR }

enum class LessonKind { LESSON, REVIEW, READING, EXAM }

enum class LessonState {
    LOCKED,
    AVAILABLE,
    COMPLETED,
    /** Предыдущий урок ещё не закреплён повторением. */
    NEEDS_REVIEW,
    /** Лимит новых уроков на сегодня исчерпан. */
    TOMORROW,
}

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
    val payload: LessonPayload = LessonPayload(),
)

/** Доп. данные урока: текст для чтения, уровень экзамена, ссылки на повторяемые элементы. */
@Serializable
data class LessonPayload(
    val reading: ReadingPassage? = null,
    val exam: String? = null,
    val reviewOf: List<String> = emptyList(),
)

@Serializable
data class ReadingPassage(val title: String, val text: String, val questions: List<ReadingQuestion>)

@Serializable
data class ReadingQuestion(val q: String, val options: List<String>, val answer: Int = 0)

@Serializable
data class KanjiWord(val ja: String, val reading: String, val ru: String)

/** Предложение-пример грамматики: сегменты с фуриганой, пропуск и варианты-ловушки. */
@Serializable
data class GrammarSentence(
    val segments: List<String>,
    val blank: Int,
    val answer: String,
    val options: List<String>,
    val ru: String,
    val chunks: List<String> = segments,
)

/** Дополнительные поля элемента (хранятся в items.extraJson). */
@Serializable
data class ItemExtra(
    val alt: List<String> = emptyList(),
    val topic: String? = null,
    val note: String? = null,
    val on: List<String> = emptyList(),
    val kun: List<String> = emptyList(),
    val strokes: Int = 0,
    val words: List<KanjiWord> = emptyList(),
    val title: String? = null,
    val sentences: List<GrammarSentence> = emptyList(),
)

data class Example(val japanese: String, val furigana: String, val translation: String)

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
    val extra: ItemExtra = ItemExtra(),
    val examples: List<Example> = emptyList(),
) {
    /** Разметка для показа с фуриганой: {漢字|かな}. */
    val furiganaMarkup: String
        get() = if (reading.isNotBlank() && reading != japanese && type == ItemType.WORD &&
            japanese.any { it in '\u4e00'..'\u9fff' || it == '々' }
        ) "{$japanese|$reading}" else japanese

    /** Что произносить через TTS (кана надёжнее кандзи). */
    val speech: String
        get() = when (type) {
            ItemType.WORD -> reading.ifBlank { japanese }
            ItemType.KANJI -> extra.words.firstOrNull()?.reading ?: extra.kun.firstOrNull() ?: extra.on.firstOrNull() ?: japanese
            ItemType.GRAMMAR -> extra.sentences.firstOrNull()?.let { s -> Furigana.reading(s.segments.joinToString("")) } ?: japanese
            ItemType.KANA -> japanese
        }
}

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
    val newItemsPerDay: Int = 15,
    /** Рекомендуемый темп: лимит уроков в день и закрепление перед новым уроком. */
    val guidedPacing: Boolean = true,
    val lessonsPerDay: Int = 2,
    val goalType: GoalType = GoalType.MINUTES,
    val goalValue: Int = 10,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val japaneseFontScale: Float = 1.15f,
    /** Скорость воспроизведения озвучки (1.0 — как записано). */
    val audioSpeed: Float = 1.0f,
    /** Использовать системный TTS, если встроенной записи нет (может звучать другим голосом). */
    val systemVoiceFallback: Boolean = false,
    /** Звуки интерфейса (верно/ошибка/фанфары). */
    val soundEffects: Boolean = true,
    /** Сердечки в уроках. */
    val heartsEnabled: Boolean = true,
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
    val xp: Int = 0,
    val lessons: Int = 0,
    val perfect: Int = 0,
    val listening: Int = 0,
)
