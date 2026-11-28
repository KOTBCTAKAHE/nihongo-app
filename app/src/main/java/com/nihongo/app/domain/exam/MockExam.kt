package com.nihongo.app.domain.exam

import com.nihongo.app.domain.exercise.ChoiceExercise
import com.nihongo.app.domain.exercise.ExerciseGenerator
import com.nihongo.app.domain.exercise.ExerciseKind
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.ReadingPassage
import com.nihongo.app.domain.model.StudyItem
import kotlin.random.Random

enum class ExamSection(val titleRu: String) {
    VOCABULARY("Лексика"),
    GRAMMAR("Грамматика"),
    READING("Чтение"),
    LISTENING("Аудирование"),
}

data class ExamQuestion(val section: ExamSection, val exercise: ChoiceExercise)

data class ExamResult(
    val sectionScores: Map<ExamSection, Int>,
    val total: Int,
    val passed: Boolean,
)

/**
 * Пробный тест в формате JLPT: четыре раздела. Пороги строже реального экзамена
 * (там ≈44% в сумме и ≈32% в каждом разделе), т.к. вопросы приложения проще настоящих.
 */
object MockExam {
    const val PASS_TOTAL = 60
    const val PASS_SECTION = 40

    fun generate(
        items: List<StudyItem>,
        passages: List<ReadingPassage>,
        random: Random,
    ): List<ExamQuestion> {
        val gen = ExerciseGenerator(random)
        val words = items.filter { it.type == ItemType.WORD }
        val kanji = items.filter { it.type == ItemType.KANJI }
        val grammar = items.filter { it.type == ItemType.GRAMMAR }
        val out = mutableListOf<ExamQuestion>()

        // Лексика: чтение слов с кандзи + значение
        val kanjiWords = words.filter { w -> w.japanese != w.reading && w.japanese.any { it in '一'..'鿿' } }
        kanjiWords.shuffled(random).take(6).forEach { w ->
            val distractors = kanjiWords.filter { it.reading != w.reading }.shuffled(random).take(3).map { it.reading }
            if (distractors.size >= 2) {
                val opts = (distractors + w.reading).shuffled(random)
                out += ExamQuestion(
                    ExamSection.VOCABULARY,
                    ChoiceExercise(w.id, ExerciseKind.KANJI_READING, w.japanese, opts, opts.indexOf(w.reading), japaneseOptions = true),
                )
            }
        }
        words.shuffled(random).take(6).mapNotNull { gen.wordRecognition(it, words) }
            .map { it.copy(audio = null, hint = null) }
            .forEach { out += ExamQuestion(ExamSection.VOCABULARY, it) }
        kanji.shuffled(random).take(3).mapNotNull { gen.kanjiMeaning(it, kanji) }
            .map { it.copy(hint = null) }
            .forEach { out += ExamQuestion(ExamSection.VOCABULARY, it) }

        // Грамматика
        grammar.flatMap { g -> g.extra.sentences.map { g to it } }.shuffled(random).take(10).forEach { (g, s) ->
            out += ExamQuestion(ExamSection.GRAMMAR, gen.fillBlank(g, s).copy(hint = null, audio = null))
        }

        // Чтение
        passages.shuffled(random).take(2).forEach { p ->
            gen.forReading(p).forEach { out += ExamQuestion(ExamSection.READING, it) }
        }

        // Аудирование: слова и фразы на слух
        words.shuffled(random).take(5).mapNotNull { gen.wordListening(it, words) }
            .forEach { out += ExamQuestion(ExamSection.LISTENING, it) }
        val sentences = grammar.flatMap { g -> g.extra.sentences.map { g to it } }
        sentences.shuffled(random).take(4).forEach { (g, s) ->
            val others = sentences.map { it.second.ru }.filter { it != s.ru }.distinct().shuffled(random).take(3)
            if (others.size >= 2) {
                val opts = (others + s.ru).shuffled(random)
                out += ExamQuestion(
                    ExamSection.LISTENING,
                    ChoiceExercise(
                        g.id, ExerciseKind.SENTENCE_LISTENING, "", opts, opts.indexOf(s.ru),
                        audio = com.nihongo.app.domain.model.Furigana.reading(s.segments.joinToString("")),
                        hidePrompt = true,
                    ),
                )
            }
        }
        return out
    }

    fun score(questions: List<ExamQuestion>, answers: List<Int?>): ExamResult {
        val bySection = ExamSection.entries.associateWith { section ->
            val idx = questions.indices.filter { questions[it].section == section }
            if (idx.isEmpty()) 100 else idx.count { answers.getOrNull(it) == questions[it].exercise.correctIndex } * 100 / idx.size
        }
        val correct = questions.indices.count { answers.getOrNull(it) == questions[it].exercise.correctIndex }
        val total = if (questions.isEmpty()) 0 else correct * 100 / questions.size
        val passed = total >= PASS_TOTAL && bySection.values.all { it >= PASS_SECTION }
        return ExamResult(bySection, total, passed)
    }
}
