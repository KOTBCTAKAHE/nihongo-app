package com.nihongo.app.domain

import com.nihongo.app.domain.game.ChestKind
import com.nihongo.app.domain.game.Chests
import com.nihongo.app.domain.game.KanjiRarity
import com.nihongo.app.domain.game.League
import com.nihongo.app.domain.game.LeagueTable
import com.nihongo.app.domain.game.Quests
import com.nihongo.app.domain.game.Rarity
import com.nihongo.app.domain.game.StreakFreeze
import com.nihongo.app.domain.model.DayActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class EconomyTest {
    private val today = LocalDate.of(2026, 11, 29)

    @Test fun `gold chest is richer than wood`() {
        val wood = (1..200).sumOf { Chests.open(ChestKind.WOOD, Random(it)).coins }
        val gold = (1..200).sumOf { Chests.open(ChestKind.GOLD, Random(it)).coins }
        assertTrue(gold > wood * 2)
        assertEquals(ChestKind.GOLD, Chests.forLesson(100))
        assertEquals(ChestKind.WOOD, Chests.forLesson(60))
    }

    @Test fun `freeze saves missed yesterday`() {
        val met = setOf(today.minusDays(2), today.minusDays(3))
        val (frozen, left) = StreakFreeze.apply(met, emptySet(), today, 1)
        assertEquals(setOf(today.minusDays(1)), frozen)
        assertEquals(0, left)
    }

    @Test fun `freeze not used without streak or when yesterday done`() {
        assertEquals(emptySet<LocalDate>() to 2, StreakFreeze.apply(emptySet(), emptySet(), today, 2))
        assertEquals(emptySet<LocalDate>() to 2, StreakFreeze.apply(setOf(today.minusDays(1)), emptySet(), today, 2))
        assertEquals(emptySet<LocalDate>() to 0, StreakFreeze.apply(setOf(today.minusDays(2)), emptySet(), today, 0))
    }

    @Test fun `three distinct daily quests stable within day`() {
        val q = Quests.forDay(today)
        assertEquals(3, q.size)
        assertEquals(3, q.map { it.metric }.toSet().size)
        assertEquals(q, Quests.forDay(today))
    }

    @Test fun `quest progress capped`() {
        val q = Quests.forDay(today).first()
        val day = DayActivity("x", 99999, 999, 999, 999, 999, 9999, 99, 99, 99)
        assertEquals(q.target, q.progress(day))
        assertTrue(q.done(day))
    }

    @Test fun `league table has user and is sorted`() {
        val t = LeagueTable.table(today, League.SILVER, 120, 0.5)
        assertEquals(LeagueTable.SIZE, t.size)
        assertEquals(1, t.count { it.isUser })
        assertEquals(t.sortedByDescending { it.xp }, t)
    }

    @Test fun `promotion and demotion`() {
        assertEquals(League.GOLD, LeagueTable.resultLeague(League.SILVER, 1))
        assertEquals(League.BRONZE, LeagueTable.resultLeague(League.SILVER, LeagueTable.SIZE))
        assertEquals(League.SILVER, LeagueTable.resultLeague(League.SILVER, 7))
        assertEquals(League.DIAMOND, LeagueTable.resultLeague(League.DIAMOND, 1))
        assertEquals(League.BRONZE, LeagueTable.resultLeague(League.BRONZE, LeagueTable.SIZE))
    }

    @Test fun `week starts monday`() {
        assertEquals(LocalDate.of(2026, 11, 23), LeagueTable.weekStart(today)) // воскресенье → понедельник
    }

    @Test fun `kanji rarity`() {
        assertEquals(Rarity.LOCKED, KanjiRarity.of(false, 100.0))
        assertEquals(Rarity.COMMON, KanjiRarity.of(true, 1.0))
        assertEquals(Rarity.RARE, KanjiRarity.of(true, 10.0))
        assertEquals(Rarity.GOLD, KanjiRarity.of(true, 45.0))
    }
}
