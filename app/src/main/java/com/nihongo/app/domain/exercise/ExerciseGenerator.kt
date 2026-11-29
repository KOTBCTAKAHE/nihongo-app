package com.nihongo.app.domain.exercise

import com.nihongo.app.domain.model.Furigana
import com.nihongo.app.domain.model.GrammarSentence
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.ReadingPassage
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StudyItem
import kotlin.random.Random

/**
 * Строит упражнения урока из его элементов. Чистая логика: случайность передаётся снаружи.
 * [pool] — элементы того же уровня для вариантов-ловушек; [strokes] — порядок черт для знака.
 */
class ExerciseGenerator(
    private val random: Random,
    private val strokes: (String) -> List<String>? = { null },
) {

    fun forLesson(items: List<StudyItem>, pool: List<StudyItem>): List<Exercise> {
        val byType = items.groupBy { it.type }
        val out = mutableListOf<Exercise>()
        byType[ItemType.KANA]?.let { out += kanaExercises(it, pool) }
        byType[ItemType.WORD]?.let { out += wordExercises(it, pool) }
        byType[ItemType.KANJI]?.let { out += kanjiExercises(it, pool) }
        byType[ItemType.GRAMMAR]?.let { out += grammarExercises(it, pool) }
        return out
    }

    /** Урок-повторение: по одному случайному упражнению на элемент. */
    fun forReview(items: List<StudyItem>, pool: List<StudyItem>, limit: Int = 20): List<Exercise> =
        items.shuffled(random).take(limit).mapNotNull { item ->
            val candidates = when (item.type) {
                ItemType.KANA -> listOfNotNull(kanaReading(item, pool), kanaListening(item, pool), kanaInput(item), writing(item))
                ItemType.WORD -> listOfNotNull(wordRecognition(item, pool), wordListening(item, pool), wordInput(item), wordReverse(item, pool))
                ItemType.KANJI -> listOfNotNull(kanjiMeaning(item, pool), kanjiReading(item, pool), writing(item))
                ItemType.GRAMMAR -> item.extra.sentences.map { fillBlank(item, it) }
            }
            candidates.randomOrNull(random)
        }

    fun forReading(passage: ReadingPassage): List<ChoiceExercise> = passage.questions.map { q ->
        val opts = q.options.mapIndexed { i, o -> i to o }.shuffled(random)
        ChoiceExercise(
            itemId = null,
            kind = ExerciseKind.COMPREHENSION,
            prompt = q.q,
            options = opts.map { it.second },
            correctIndex = opts.indexOfFirst { it.first == q.answer },
            passage = passage.text,
        )
    }

    // ---------- Кана ----------

    private fun kanaExercises(items: List<StudyItem>, pool: List<StudyItem>): List<Exercise> {
        val out = mutableListOf<Exercise>()
        items.mapNotNullTo(out) { kanaReading(it, pool) }
        items.mapNotNullTo(out) { writing(it) }
        items.shuffled(random).take(4).mapNotNullTo(out) { kanaListening(it, pool) }
        items.shuffled(random).take(3).mapNotNullTo(out) { kanaInput(it) }
        return out
    }

    fun kanaReading(item: StudyItem, pool: List<StudyItem>): ChoiceExercise? {
        val distractors = pool.filter { it.type == ItemType.KANA && it.id != item.id && it.romaji != item.romaji }
            .map { it.romaji }
        // Подсказка-ассоциация показывается после ответа — помогает запомнить знак.
        return choice(item.id, ExerciseKind.KANA_READING, item.japanese, item.romaji, distractors, audio = item.japanese, hint = item.extra.note)
    }

    fun kanaListening(item: StudyItem, pool: List<StudyItem>): ChoiceExercise? {
        val distractors = pool.filter { it.type == ItemType.KANA && it.id != item.id && it.japanese != item.japanese }
            .map { it.japanese }
        return choice(item.id, ExerciseKind.LISTENING, "", item.japanese, distractors, audio = item.japanese, japanese = true, hidePrompt = true)
    }

    fun kanaInput(item: StudyItem): InputExercise? {
        if (!item.romaji.all { it in 'a'..'z' || it == '-' }) return null
        return InputExercise(
            itemId = item.id,
            kind = ExerciseKind.INPUT,
            prompt = "Напишите каной: «${item.romaji}»",
            accepted = listOf(item.japanese) + item.extra.alt,
            answer = item.japanese,
            katakana = item.stage == Stage.KATAKANA,
        )
    }

    fun writing(item: StudyItem): WritingExercise? {
        if (item.japanese.length != 1) return null
        val s = strokes(item.japanese) ?: return null
        if (s.isEmpty()) return null
        val hint = if (item.type == ItemType.KANA) item.romaji else item.meaning
        return WritingExercise(item.id, ExerciseKind.WRITING, item.japanese, s, hint, audio = item.speech)
    }

    // ---------- Слова ----------

    private fun wordExercises(items: List<StudyItem>, pool: List<StudyItem>): List<Exercise> {
        val out = mutableListOf<Exercise>()
        items.mapNotNullTo(out) { wordRecognition(it, pool) }
        items.shuffled(random).take(4).mapNotNullTo(out) { wordListening(it, pool) }
        items.shuffled(random).take(3).mapNotNullTo(out) { wordReverse(it, pool) }
        // Ввод — только для коротких слов; длинные фразы тренируем выбором и на слух.
        items.filter { it.reading.replace(" ", "").length <= 8 }.shuffled(random).take(4).mapNotNullTo(out) { wordInput(it) }
        return out
    }

    private fun wordPool(item: StudyItem, pool: List<StudyItem>) =
        pool.filter { it.type == ItemType.WORD && it.id != item.id && it.meaning != item.meaning }

    fun wordRecognition(item: StudyItem, pool: List<StudyItem>): ChoiceExercise? =
        choice(item.id, ExerciseKind.RECOGNITION, item.furiganaMarkup, item.meaning, wordPool(item, pool).map { it.meaning },
            audio = item.speech, hint = item.romaji)

    fun wordListening(item: StudyItem, pool: List<StudyItem>): ChoiceExercise? =
        choice(item.id, ExerciseKind.LISTENING, "", item.meaning, wordPool(item, pool).map { it.meaning },
            audio = item.speech, hidePrompt = true)

    fun wordReverse(item: StudyItem, pool: List<StudyItem>): ChoiceExercise? =
        choice(item.id, ExerciseKind.REVERSE, item.meaning, item.furiganaMarkup,
            wordPool(item, pool).filter { it.japanese != item.japanese }.map { it.furiganaMarkup }, japanese = true)

    fun wordInput(item: StudyItem): InputExercise = InputExercise(
        itemId = item.id,
        kind = ExerciseKind.INPUT,
        prompt = item.meaning,
        accepted = listOf(item.reading, item.japanese) + item.extra.alt,
        answer = if (item.reading != item.japanese) "${item.japanese} (${item.reading})" else item.japanese,
        katakana = item.reading.any { it in '゠'..'ヿ' },
        audio = item.speech,
    )

    // ---------- Кандзи ----------

    private fun kanjiExercises(items: List<StudyItem>, pool: List<StudyItem>): List<Exercise> {
        val out = mutableListOf<Exercise>()
        items.mapNotNullTo(out) { kanjiMeaning(it, pool) }
        items.shuffled(random).take(4).mapNotNullTo(out) { kanjiReading(it, pool) }
        items.mapNotNullTo(out) { writing(it) }
        return out
    }

    fun kanjiMeaning(item: StudyItem, pool: List<StudyItem>): ChoiceExercise? {
        val distractors = pool.filter { it.type == ItemType.KANJI && it.id != item.id }.map { it.meaning }
        return choice(item.id, ExerciseKind.KANJI_MEANING, item.japanese, item.meaning, distractors, hint = item.reading)
    }

    fun kanjiReading(item: StudyItem, pool: List<StudyItem>): ChoiceExercise? {
        val word = item.extra.words.randomOrNull(random) ?: return null
        val distractors = (pool.flatMap { p -> p.extra.words.map { it.reading } } +
            pool.filter { it.type == ItemType.WORD }.map { it.reading })
            .filter { it != word.reading && it.isNotBlank() }
        return choice(item.id, ExerciseKind.KANJI_READING, word.ja, word.reading, distractors,
            japanese = true, audio = null, hint = word.ru)
    }

    // ---------- Грамматика ----------

    private fun grammarExercises(items: List<StudyItem>, pool: List<StudyItem>): List<Exercise> {
        val out = mutableListOf<Exercise>()
        for (item in items) {
            item.extra.sentences.mapTo(out) { fillBlank(item, it) }
            item.extra.sentences.shuffled(random).take(2).mapNotNullTo(out) { assembly(item, it) }
            item.extra.sentences.randomOrNull(random)?.let { s ->
                val others = (pool + items).flatMap { it.extra.sentences }.map { it.ru }.filter { it != s.ru }
                choice(item.id, ExerciseKind.SENTENCE_LISTENING, "", s.ru, others,
                    audio = Furigana.reading(s.segments.joinToString("")), hidePrompt = true)?.let(out::add)
            }
        }
        return out
    }

    fun fillBlank(item: StudyItem, s: GrammarSentence): ChoiceExercise {
        val prompt = s.segments.mapIndexed { i, seg -> if (i == s.blank) "＿＿" else seg }.joinToString("")
        val opts = (listOf(s.answer) + s.options.filter { it != s.answer }.distinct().take(3)).shuffled(random)
        return ChoiceExercise(
            itemId = item.id,
            kind = ExerciseKind.FILL_BLANK,
            prompt = prompt,
            options = opts,
            correctIndex = opts.indexOf(s.answer),
            hint = s.ru,
            japaneseOptions = true,
            audio = Furigana.reading(s.segments.joinToString("")),
        )
    }

    fun assembly(item: StudyItem, s: GrammarSentence): AssemblyExercise? {
        if (s.chunks.size < 3) return null
        var order = s.chunks.indices.shuffled(random)
        var guard = 0
        while (AnswerChecker.checkAssembly(order, s.chunks) && guard++ < 10) order = s.chunks.indices.shuffled(random)
        return AssemblyExercise(item.id, ExerciseKind.ASSEMBLY, s.ru, s.chunks, order, Furigana.reading(s.chunks.joinToString("")))
    }

    // ---------- Общее ----------

    private fun choice(
        itemId: String,
        kind: ExerciseKind,
        prompt: String,
        correct: String,
        distractorPool: List<String>,
        audio: String? = null,
        hint: String? = null,
        japanese: Boolean = false,
        hidePrompt: Boolean = false,
    ): ChoiceExercise? {
        val distractors = distractorPool.asSequence().filter { it != correct && it.isNotBlank() }
            .distinct().toList().shuffled(random).take(3)
        if (distractors.isEmpty()) return null
        val options = (distractors + correct).shuffled(random)
        return ChoiceExercise(
            itemId = itemId,
            kind = kind,
            prompt = prompt,
            options = options,
            correctIndex = options.indexOf(correct),
            audio = audio,
            hint = hint?.takeIf { it.isNotBlank() },
            japaneseOptions = japanese,
            hidePrompt = hidePrompt,
        )
    }
}
