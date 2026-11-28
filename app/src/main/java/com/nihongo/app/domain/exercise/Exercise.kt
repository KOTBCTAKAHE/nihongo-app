package com.nihongo.app.domain.exercise

enum class ExerciseKind(val titleRu: String) {
    KANA_READING("Как читается этот знак?"),
    RECOGNITION("Выберите перевод"),
    REVERSE("Выберите японское слово"),
    LISTENING("Что вы услышали?"),
    INPUT("Напишите по-японски"),
    WRITING("Напишите знак по порядку черт"),
    KANJI_MEANING("Что означает этот кандзи?"),
    KANJI_READING("Как читается слово?"),
    FILL_BLANK("Заполните пропуск"),
    ASSEMBLY("Соберите предложение"),
    SENTENCE_LISTENING("Что означает услышанная фраза?"),
    COMPREHENSION("Ответьте на вопрос по тексту"),
}

sealed interface Exercise {
    val itemId: String?
    val kind: ExerciseKind
}

/**
 * Выбор одного варианта из нескольких.
 * [prompt] — то, что показываем (может содержать фуригану {漢字|かな}); [audio] — что озвучить.
 */
data class ChoiceExercise(
    override val itemId: String?,
    override val kind: ExerciseKind,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val audio: String? = null,
    val hint: String? = null,
    val japaneseOptions: Boolean = false,
    val passage: String? = null,
    val hidePrompt: Boolean = false,
) : Exercise {
    val correctAnswer: String get() = options[correctIndex]
}

/** Ввод ответа (каной или ромадзи с автоконвертацией). */
data class InputExercise(
    override val itemId: String?,
    override val kind: ExerciseKind,
    val prompt: String,
    val accepted: List<String>,
    val answer: String,
    val katakana: Boolean = false,
    val audio: String? = null,
    val hint: String? = null,
) : Exercise

/** Написание знака пальцем по порядку черт (контуры KanjiVG, viewBox 109×109). */
data class WritingExercise(
    override val itemId: String?,
    override val kind: ExerciseKind,
    val character: String,
    val strokes: List<String>,
    val hint: String,
    val audio: String? = null,
) : Exercise

/** Сборка предложения из перемешанных блоков. [chunks] — правильный порядок. */
data class AssemblyExercise(
    override val itemId: String?,
    override val kind: ExerciseKind,
    val translation: String,
    val chunks: List<String>,
    val shuffled: List<Int>,
    val audio: String,
) : Exercise
