package com.nihongo.app.domain

import com.nihongo.app.data.reminder.WorkManagerReminderScheduler
import com.nihongo.app.data.repository.BackupCard
import com.nihongo.app.data.repository.BackupCodec
import com.nihongo.app.data.repository.BackupDay
import com.nihongo.app.data.repository.BackupFile
import com.nihongo.app.data.repository.BackupProgress
import com.nihongo.app.domain.exam.ExamSection
import com.nihongo.app.domain.exam.MockExam
import com.nihongo.app.domain.model.Furigana
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.GrammarSentence
import com.nihongo.app.domain.model.ItemExtra
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.ReadingPassage
import com.nihongo.app.domain.model.ReadingQuestion
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.srs.CardState
import com.nihongo.app.domain.srs.ReviewQueue
import com.nihongo.app.domain.srs.SrsCard
import com.nihongo.app.domain.writing.Pt
import com.nihongo.app.domain.writing.StrokeMatcher
import com.nihongo.app.domain.writing.SvgPath
import com.nihongo.app.ui.components.KanaMod
import com.nihongo.app.ui.components.KanaModifier
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random

class FuriganaTest {
    private val m = "{漢字|かんじ}を{書|か}く"

    @Test fun plain() = assertEquals("漢字を書く", Furigana.plain(m))
    @Test fun reading() = assertEquals("かんじをかく", Furigana.reading(m))

    @Test fun parse() {
        val s = Furigana.parse(m)
        assertEquals(listOf("漢字", "を", "書", "く"), s.map { it.base })
        assertEquals(listOf("かんじ", null, "か", null), s.map { it.ruby })
    }

    @Test fun noMarkup() = assertEquals(listOf(Furigana.Segment("ねこ", null)), Furigana.parse("ねこ"))
}

class StrokeGeometryTest {

    @Test fun `parses absolute line`() {
        val p = SvgPath.parse("M10,20L30,40")
        assertEquals(Pt(10f, 20f), p.first())
        assertEquals(Pt(30f, 40f), p.last())
    }

    @Test fun `parses relative cubic with negative numbers`() {
        val p = SvgPath.parse("M10,10c0,0,10-5,20,0", samplesPerCurve = 4)
        assertEquals(5, p.size)
        assertEquals(30f, p.last().x, 0.001f)
        assertEquals(10f, p.last().y, 0.001f)
    }

    @Test fun `parses real KanjiVG stroke`() {
        val p = SvgPath.parse("M31.01,33c0.88,0.88,2.75,1.82,5.25,1.75c8.62-0.25,20-2.12,29.5-4.25c1.51-0.34,4.62-0.88,6.62-0.5")
        assertTrue(p.size > 10)
        assertEquals(31.01f, p.first().x, 0.01f)
        assertTrue(p.last().x > 70f)
    }

    @Test fun `smooth curve S reflects control point`() {
        val p = SvgPath.parse("M0,0C0,10,10,10,10,0S20,-10,20,0", samplesPerCurve = 2)
        assertEquals(20f, p.last().x, 0.001f)
    }

    private val horizontal = SvgPath.parse("M20,50L90,50")

    @Test fun `similar stroke matches`() {
        val user = (0..10).map { Pt(22f + it * 6.8f, 52f + (it % 2)) }
        assertTrue(StrokeMatcher.matches(user, horizontal))
    }

    @Test fun `reversed direction fails`() {
        val user = (0..10).map { Pt(90f - it * 7f, 50f) }
        assertFalse(StrokeMatcher.matches(user, horizontal))
    }

    @Test fun `wrong place fails`() {
        val user = (0..10).map { Pt(20f + it * 7f, 95f) }
        assertFalse(StrokeMatcher.matches(user, horizontal))
    }

    @Test fun `vertical instead of horizontal fails`() {
        val user = (0..10).map { Pt(55f, 15f + it * 7f) }
        assertFalse(StrokeMatcher.matches(user, horizontal))
    }

    @Test fun `resample returns requested count`() {
        assertEquals(16, StrokeMatcher.resample(horizontal, 16).size)
        assertEquals(16, StrokeMatcher.resample(listOf(Pt(1f, 1f)), 16).size)
    }
}

class ReviewQueueTest {
    private fun card(id: String, state: CardState, due: Long) = SrsCard(id, state, due)

    @Test fun `reviews first then new within limit`() {
        val due = listOf(card("r2", CardState.REVIEW, 20), card("r1", CardState.LEARNING, 10))
        val fresh = (1..10).map { card("n$it", CardState.NEW, it.toLong()) }
        val q = ReviewQueue.build(due, fresh, newLimit = 5, introducedToday = 2)
        assertEquals(listOf("r1", "r2", "n1", "n2", "n3"), q.map { it.itemId })
    }

    @Test fun `limit reached means no new`() {
        val q = ReviewQueue.build(emptyList(), listOf(card("n", CardState.NEW, 0)), newLimit = 3, introducedToday = 5)
        assertTrue(q.isEmpty())
    }

    @Test fun `forecast buckets by day and folds overdue into today`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 11, 28)
        val day = 86_400_000L
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val f = ReviewQueue.forecast(listOf(start - day, start + 1000, start + day + 5, start + 6 * day, start + 9 * day), today, zone)
        assertArrayEquals(intArrayOf(2, 1, 0, 0, 0, 0, 1), f)
    }
}

class MockExamTest {
    private val words = (1..30).map {
        StudyItem("w$it", ItemType.WORD, Stage.N5, "l", "漢$it", "かん$it", "kan$it", "значение $it")
    }
    private val grammar = (1..5).map { g ->
        StudyItem("g$g", ItemType.GRAMMAR, Stage.N5, "l", "パターン$g", "", "", "смысл $g", extra = ItemExtra(sentences = (1..3).map {
            GrammarSentence(listOf("あ", "は", "い$g$it"), 1, "は", listOf("が", "を", "に"), "перевод $g-$it")
        }))
    }
    private val passage = ReadingPassage("t", "テキスト", listOf(ReadingQuestion("в1", listOf("a", "b", "c")), ReadingQuestion("в2", listOf("a", "b", "c"))))

    @Test fun `exam has all four sections`() {
        val q = MockExam.generate(words + grammar, listOf(passage), Random(1))
        assertEquals(ExamSection.entries.toSet(), q.map { it.section }.toSet())
        assertTrue(q.size >= 25)
    }

    @Test fun `all correct passes`() {
        val q = MockExam.generate(words + grammar, listOf(passage), Random(2))
        val r = MockExam.score(q, q.map { it.exercise.correctIndex })
        assertEquals(100, r.total)
        assertTrue(r.passed)
    }

    @Test fun `failing one section fails the exam`() {
        val q = MockExam.generate(words + grammar, listOf(passage), Random(3))
        val answers = q.map { if (it.section == ExamSection.LISTENING) -1 else it.exercise.correctIndex }
        val r = MockExam.score(q, answers)
        assertEquals(0, r.sectionScores[ExamSection.LISTENING])
        assertFalse(r.passed)
    }
}

class BackupCodecTest {
    @Test fun `round trip`() {
        val file = BackupFile(
            exportedAt = 42,
            settings = BackupCodec.settingsOf(UserSettings(goalType = GoalType.CARDS, goalValue = 30)),
            lessons = listOf(BackupProgress("hira_01", true, 90, 1)),
            cards = listOf(BackupCard("h_a", 2, 100, 3.2, 5.1, 3, 0, 50, 4)),
            days = listOf(BackupDay("2026-11-28", 600, 10, 5, 9, 10)),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(file))
        assertEquals(file, decoded)
        val s = BackupCodec.settingsFrom(decoded.settings!!)
        assertEquals(GoalType.CARDS, s.goalType)
        assertEquals(30, s.goalValue)
    }

    @Test fun `foreign json is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode("""{"format":"other","exportedAt":1}""")
        }
    }
}

class KanaModifierTest {
    @Test fun dakuten() = assertEquals("が", KanaModifier.apply("か", KanaMod.DAKUTEN))
    @Test fun dakutenToggle() = assertEquals("か", KanaModifier.apply("が", KanaMod.DAKUTEN))
    @Test fun handakuten() = assertEquals("ぱ", KanaModifier.apply("は", KanaMod.HANDAKUTEN))
    @Test fun handakutenFromVoiced() = assertEquals("ぱ", KanaModifier.apply("ば", KanaMod.HANDAKUTEN))
    @Test fun small() = assertEquals("きゃ", KanaModifier.apply("きや", KanaMod.SMALL))
    @Test fun katakana() = assertEquals("ガ", KanaModifier.apply("カ", KanaMod.DAKUTEN))
    @Test fun smallTsuKatakana() = assertEquals("ッ", KanaModifier.apply("ツ", KanaMod.SMALL))
    @Test fun empty() = assertEquals("", KanaModifier.apply("", KanaMod.SMALL))
}

class ReminderDelayTest {
    @Test fun `later today`() {
        val d = WorkManagerReminderScheduler.delayUntil(LocalDateTime.of(2026, 11, 28, 10, 0), 19, 30)
        assertEquals(9 * 60 + 30, d.toMinutes())
    }

    @Test fun `already passed means tomorrow`() {
        val d = WorkManagerReminderScheduler.delayUntil(LocalDateTime.of(2026, 11, 28, 20, 0), 19, 0)
        assertEquals(23 * 60, d.toMinutes())
    }
}
