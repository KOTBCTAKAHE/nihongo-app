package com.nihongo.app.domain

import com.nihongo.app.data.tts.AudioKey
import com.nihongo.app.domain.game.Achievements
import com.nihongo.app.domain.game.PlayerStats
import com.nihongo.app.domain.game.Rank
import com.nihongo.app.domain.game.Xp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GamificationTest {
    @Test fun `level 1 at zero xp`() {
        val l = Xp.levelOf(0)
        assertEquals(1, l.level)
        assertEquals(0, l.intoLevel)
        assertEquals(Rank.BEGINNER, l.rank)
    }

    @Test fun `level thresholds`() {
        assertEquals(2, Xp.levelOf(100).level)
        assertEquals(2, Xp.levelOf(249).level)
        assertEquals(3, Xp.levelOf(250).level)
        assertEquals(Rank.APPRENTICE, Xp.levelOf(250).rank)
    }

    @Test fun `lesson xp`() {
        assertEquals(10 * 8 + 20 + 20 + 5, Xp.forLesson(8, passed = true, perfect = true, maxCombo = 8))
        assertEquals(30, Xp.forLesson(3, passed = false, perfect = false, maxCombo = 2))
    }

    @Test fun `ranks are ordered`() {
        assertEquals(Rank.SHOGUN, Rank.of(100))
        assertEquals(Rank.SENPAI, Rank.of(10))
    }

    @Test fun `achievements unlock`() {
        val s = PlayerStats(lessonsCompleted = 12, longestStreak = 7, totalXp = 1500, examsPassed = setOf("N5"))
        val ids = Achievements.unlocked(s).map { it.id }.toSet()
        assertTrue("first_lesson" in ids && "lessons_10" in ids && "streak_7" in ids && "xp_1000" in ids && "n5" in ids)
        assertTrue("lessons_50" !in ids && "n4" !in ids)
        assertEquals(listOf("n5"), Achievements.fresh(s, ids - "n5").map { it.id })
    }

    @Test fun `achievement ids unique`() {
        assertEquals(Achievements.all.size, Achievements.all.map { it.id }.toSet().size)
    }

    @Test fun `audio key matches build script`() {
        // tools/build_audio.py: sha1(reading("{私|わたし}は{学生|がくせい}です。"))[:16]
        assertEquals("cb7b2f076fb364a8", AudioKey.of("{私|わたし}は{学生|がくせい}です。"))
    }

    @Test fun `audio exists for core kana`() {
        val dir = listOf("src/main/assets/audio", "app/src/main/assets/audio").map(::File).first { it.isDirectory }
        for (k in listOf("あ", "か", "は", "ア", "ねこ")) {
            assertTrue("нет записи для $k", File(dir, AudioKey.of(k) + ".ogg").exists())
        }
    }
}
