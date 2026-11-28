package com.nihongo.app.domain.exercise

import com.nihongo.app.domain.model.GrammarSentence
import com.nihongo.app.domain.model.ItemExtra
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.KanjiWord
import com.nihongo.app.domain.model.ReadingPassage
import com.nihongo.app.domain.model.ReadingQuestion
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StudyItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ExerciseLogicTest {

    private fun kana(j: String, r: String) = StudyItem("h_$r", ItemType.KANA, Stage.HIRAGANA, "l", j, j, r, "слог «$r»")
    private fun word(j: String, r: String, m: String) = StudyItem("w_$r", ItemType.WORD, Stage.N5, "l", j, r, r, m)

    private val kanaPool = listOf(kana("あ", "a"), kana("い", "i"), kana("う", "u"), kana("え", "e"), kana("お", "o"))
    private val words = listOf(
        word("猫", "ねこ", "кошка"), word("犬", "いぬ", "собака"), word("水", "みず", "вода"),
        word("本", "ほん", "книга"), word("山", "やま", "гора"),
    )

    @Test
    fun `kana lesson contains reading, writing, listening and input`() {
        val gen = ExerciseGenerator(Random(1)) { listOf("M10,10L50,50") }
        val ex = gen.forLesson(kanaPool, kanaPool)
        val kinds = ex.map { it.kind }.toSet()
        assertTrue(ExerciseKind.KANA_READING in kinds)
        assertTrue(ExerciseKind.WRITING in kinds)
        assertTrue(ExerciseKind.LISTENING in kinds)
        assertTrue(ExerciseKind.INPUT in kinds)
        assertEquals(5, ex.count { it.kind == ExerciseKind.WRITING })
    }

    @Test
    fun `choice options are distinct and contain the answer`() {
        val gen = ExerciseGenerator(Random(7))
        repeat(20) {
            val e = gen.wordRecognition(words[it % words.size], words)!!
            assertEquals(e.options.size, e.options.toSet().size)
            assertEquals(words[it % words.size].meaning, e.correctAnswer)
            assertTrue(e.options.size in 2..4)
        }
    }

    @Test
    fun `no exercise without distractors`() {
        val gen = ExerciseGenerator(Random(1))
        val single = listOf(words[0])
        assertEquals(null, gen.wordRecognition(words[0], single))
    }

    @Test
    fun `word input accepts reading and kanji`() {
        val input = ExerciseGenerator(Random(1)).wordInput(words[0])
        assertTrue(AnswerChecker.checkInput("neko", input.accepted))
        assertTrue(AnswerChecker.checkInput("ねこ", input.accepted))
        assertTrue(AnswerChecker.checkInput("ネコ", input.accepted))
        assertTrue(AnswerChecker.checkInput("猫", input.accepted))
        assertFalse(AnswerChecker.checkInput("inu", input.accepted))
        assertFalse(AnswerChecker.checkInput("", input.accepted))
    }

    @Test
    fun `long vowel mark equals repeated vowel`() {
        assertTrue(AnswerChecker.checkInput("koohii", listOf("コーヒー")))
        assertTrue(AnswerChecker.checkInput("ko-hi-", listOf("コーヒー")))
        assertTrue(AnswerChecker.checkInput(" Sushi ", listOf("すし")))
    }

    @Test
    fun `kanji reading exercise uses example word`() {
        val k = StudyItem(
            "k_日", ItemType.KANJI, Stage.N5, "l", "日", "ニチ · ひ", "", "день",
            extra = ItemExtra(words = listOf(KanjiWord("毎日", "まいにち", "каждый день"))),
        )
        val e = ExerciseGenerator(Random(3)).kanjiReading(k, words)!!
        assertEquals("毎日", e.prompt)
        assertEquals("まいにち", e.correctAnswer)
    }

    private val grammar = StudyItem(
        "g", ItemType.GRAMMAR, Stage.N5, "l", "AはBです", "", "", "А — это Б",
        extra = ItemExtra(sentences = listOf(
            GrammarSentence(listOf("{私|わたし}", "は", "{学生|がくせい}", "です。"), 1, "は", listOf("が", "を", "に"), "Я студент."),
        )),
    )

    @Test
    fun `fill blank hides the answer segment`() {
        val e = ExerciseGenerator(Random(1)).fillBlank(grammar, grammar.extra.sentences[0])
        assertEquals("{私|わたし}＿＿{学生|がくせい}です。", e.prompt)
        assertEquals("は", e.correctAnswer)
        assertEquals(4, e.options.size)
    }

    @Test
    fun `assembly is shuffled and checker validates order`() {
        val a = ExerciseGenerator(Random(5)).assembly(grammar, grammar.extra.sentences[0])!!
        assertFalse(AnswerChecker.checkAssembly(a.shuffled, a.chunks))
        assertTrue(AnswerChecker.checkAssembly(listOf(0, 1, 2, 3), a.chunks))
        assertFalse(AnswerChecker.checkAssembly(listOf(0, 1, 2), a.chunks))
    }

    @Test
    fun `reading questions keep the correct answer after shuffle`() {
        val p = ReadingPassage("t", "テキスト", listOf(ReadingQuestion("?", listOf("верно", "а", "б", "в"), 0)))
        repeat(10) { seed ->
            val e = ExerciseGenerator(Random(seed)).forReading(p).single()
            assertEquals("верно", e.correctAnswer)
            assertEquals("テキスト", e.passage)
        }
    }

    @Test
    fun `review lesson takes at most limit items`() {
        val many = (1..40).map { word("語$it", "ご$it", "слово $it") }
        val ex = ExerciseGenerator(Random(2)).forReview(many, many, limit = 20)
        assertEquals(20, ex.size)
    }
}

class LessonSessionTest {

    private fun ex(id: String) = InputExercise(id, ExerciseKind.INPUT, "?", listOf("a"), "a")

    @Test
    fun `all correct gives 100`() {
        val s = LessonSession(listOf(ex("1"), ex("2")))
        s.submit(true); s.submit(true)
        assertTrue(s.isFinished)
        assertEquals(100, s.score)
        assertTrue(s.mistakes.isEmpty())
    }

    @Test
    fun `wrong answer is repeated and counted as mistake`() {
        val s = LessonSession(listOf(ex("1"), ex("2")))
        s.submit(false) // 1 → в конец
        assertEquals("2", s.current?.itemId)
        s.submit(true)
        assertEquals("1", s.current?.itemId)
        s.submit(true)
        assertTrue(s.isFinished)
        assertEquals(50, s.score)
        assertEquals(setOf("1"), s.mistakes)
        assertEquals(3, s.answered)
    }

    @Test
    fun `repeats are limited`() {
        val s = LessonSession(listOf(ex("1")), maxRepeats = 2)
        repeat(3) { s.submit(false) }
        assertTrue(s.isFinished)
        assertEquals(0, s.score)
    }

    @Test
    fun `progress counts original exercises`() {
        val s = LessonSession(listOf(ex("1"), ex("2"), ex("3"), ex("4")))
        s.submit(true); s.submit(false)
        assertEquals(0.5f, s.progress, 0.001f)
    }
}
