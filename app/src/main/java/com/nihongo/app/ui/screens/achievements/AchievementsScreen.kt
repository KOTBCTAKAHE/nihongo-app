package com.nihongo.app.ui.screens.achievements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.game.Achievements
import com.nihongo.app.domain.game.PlayerStats
import com.nihongo.app.domain.game.Xp
import com.nihongo.app.domain.repository.GameRepository
import com.nihongo.app.ui.components.AchievementBadge
import com.nihongo.app.ui.components.LevelBadge
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.components.XpBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class AchievementsViewModel @Inject constructor(game: GameRepository) : ViewModel() {
    val stats: StateFlow<PlayerStats> = game.observeStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerStats())
}

@Composable
fun AchievementsScreen(onBack: () -> Unit, viewModel: AchievementsViewModel = hiltViewModel()) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val level = Xp.levelOf(stats.totalXp)
    NihongoScaffold(title = "Достижения", onBack = onBack) { modifier ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = modifier,
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard {
                    LevelBadge(level)
                    XpBar(level, Modifier.fillMaxWidth())
                    Text("Всего опыта: ${stats.totalXp} XP", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "XP начисляется за верные ответы (+10), прохождение урока (+20), урок без ошибок (+20), " +
                            "серии верных ответов, повторение карточек (+5) и пробные тесты (до +180).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Получено ${Achievements.unlocked(stats).size} из ${Achievements.all.size}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(Achievements.all, key = { it.id }) { a ->
                androidx.compose.foundation.layout.Column {
                    AchievementBadge(a, stats, Modifier.fillMaxWidth())
                    Text(a.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
