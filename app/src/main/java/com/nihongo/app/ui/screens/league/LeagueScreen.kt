package com.nihongo.app.ui.screens.league

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.data.repository.GameMaintenance
import com.nihongo.app.domain.game.League
import com.nihongo.app.domain.game.LeagueEntry
import com.nihongo.app.domain.game.LeagueTable
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.GameStateRepository
import com.nihongo.app.ui.components.MascotSays
import com.nihongo.app.ui.components.Mood
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.theme.Palette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

data class LeagueUi(
    val league: League = League.BRONZE,
    val table: List<LeagueEntry> = emptyList(),
    val daysLeft: Int = 7,
    val message: String? = null,
)

@HiltViewModel
class LeagueViewModel @Inject constructor(
    activity: ActivityRepository,
    private val gameState: GameStateRepository,
) : ViewModel() {
    val state: StateFlow<LeagueUi> = combine(activity.observeActivity(), gameState.state) { days, g ->
        val today = LocalDate.now()
        val week = LeagueTable.weekStart(today)
        val elapsed = Duration.between(week.atStartOfDay(), LocalDateTime.now()).toMinutes() / (7.0 * 24 * 60)
        val userXp = GameMaintenance.weekXp(days, week)
        LeagueUi(
            league = g.league,
            table = LeagueTable.table(week, g.league, userXp, elapsed.coerceIn(0.0, 1.0)),
            daysLeft = (7 - (today.toEpochDay() - week.toEpochDay())).toInt(),
            message = g.lastLeagueMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LeagueUi())

    fun dismissMessage() {
        viewModelScope.launch { gameState.clearLeagueMessage() }
    }
}

@Composable
fun LeagueScreen(viewModel: LeagueViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    NihongoScaffold(title = "Лига недели") { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(Palette.Purple, Palette.Sky)))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.league.emoji, fontSize = 56.sp)
                        Text("${s.league.titleRu} лига", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text("До конца недели: ${s.daysLeft} дн.", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        Text("Топ-${LeagueTable.PROMOTE} переходят выше, последние ${LeagueTable.DEMOTE} — ниже", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f))
                    }
                }
            }
            s.message?.let { m ->
                item { MascotSays(m, Mood.CHEER) }
            }
            item {
                Text("Очки — это XP за неделю. Проходите уроки, повторяйте карточки и играйте, чтобы подняться!", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
            }
            itemsIndexed(s.table) { i, e ->
                val place = i + 1
                val zone = when {
                    place <= LeagueTable.PROMOTE -> Palette.Green
                    place > LeagueTable.SIZE - LeagueTable.DEMOTE -> Palette.Red
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (e.isUser) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .border(2.dp, if (e.isUser) Palette.Sky else zone.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        when (place) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "$place" },
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(32.dp),
                        color = zone,
                    )
                    Text(e.avatar, fontSize = 26.sp)
                    Text(e.name, style = MaterialTheme.typography.titleMedium, fontWeight = if (e.isUser) FontWeight.Black else FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${e.xp} XP", style = MaterialTheme.typography.titleMedium, color = Palette.OrangeDark)
                }
                if (place == LeagueTable.PROMOTE) Text("▲ Зона повышения", style = MaterialTheme.typography.labelMedium, color = Palette.Green, modifier = Modifier.padding(start = 8.dp))
                if (place == LeagueTable.SIZE - LeagueTable.DEMOTE) Text("▼ Зона понижения", style = MaterialTheme.typography.labelMedium, color = Palette.Red, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
