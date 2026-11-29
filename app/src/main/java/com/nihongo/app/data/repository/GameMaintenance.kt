package com.nihongo.app.data.repository

import com.nihongo.app.domain.game.LeagueTable
import com.nihongo.app.domain.game.StreakFreeze
import com.nihongo.app.domain.model.DayActivity
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.GameStateRepository
import com.nihongo.app.util.TimeProvider
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Ежедневные проверки при запуске: заморозка серии и итоги недели в лиге. */
@Singleton
class GameMaintenance @Inject constructor(
    private val activity: ActivityRepository,
    private val gameState: GameStateRepository,
    private val time: TimeProvider,
) {
    suspend fun run() {
        val today = time.today()
        val state = gameState.state.first()

        // Заморозка серии
        val met = activity.observeMetDays().first()
        val (frozen, left) = StreakFreeze.apply(met, state.frozenDays, today, state.freezes)
        if (frozen != state.frozenDays || left != state.freezes) gameState.setFreezeState(frozen, left)

        // Лига
        val week = LeagueTable.weekStart(today)
        val last = state.leagueWeek
        when {
            last == null -> gameState.setLeague(state.league, week, null)
            last.isBefore(week) -> {
                val days = activity.observeActivity().first()
                val userXp = weekXp(days, last)
                val table = LeagueTable.table(last, state.league, userXp, 1.0)
                val place = table.indexOfFirst { it.isUser } + 1
                val next = LeagueTable.resultLeague(state.league, place)
                val msg = when {
                    next.ordinal > state.league.ordinal -> "Вы заняли $place место и перешли в лигу «${next.titleRu}» ${next.emoji}!"
                    next.ordinal < state.league.ordinal -> "Вы заняли $place место и опустились в лигу «${next.titleRu}». Вперёд, отыграемся!"
                    else -> "Вы заняли $place место и остались в лиге «${next.titleRu}» ${next.emoji}."
                }
                gameState.setLeague(next, week, msg)
            }
        }
    }

    companion object {
        fun weekXp(days: List<DayActivity>, weekStart: LocalDate): Int {
            val end = weekStart.plusDays(6)
            return days.filter {
                val d = LocalDate.parse(it.date)
                !d.isBefore(weekStart) && !d.isAfter(end)
            }.sumOf { it.xp }
        }
    }
}
