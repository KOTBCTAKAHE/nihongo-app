package com.nihongo.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.data.tts.Sfx
import com.nihongo.app.domain.game.Outfit
import com.nihongo.app.domain.game.PlayerStats
import com.nihongo.app.domain.game.StreakFreeze
import com.nihongo.app.domain.game.Xp
import com.nihongo.app.domain.repository.GameRepository
import com.nihongo.app.domain.repository.GameState
import com.nihongo.app.domain.repository.GameStateRepository
import com.nihongo.app.ui.components.GameButton
import com.nihongo.app.ui.components.GameColorSets
import com.nihongo.app.ui.components.LevelBadge
import com.nihongo.app.ui.components.LocalSfx
import com.nihongo.app.ui.components.Mascot
import com.nihongo.app.ui.components.Mood
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.components.XpBar
import com.nihongo.app.ui.theme.Palette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val gameState: GameStateRepository,
    game: GameRepository,
) : ViewModel() {
    val state: StateFlow<GameState> = gameState.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GameState())
    val stats: StateFlow<PlayerStats> = game.observeStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerStats())
    val message = MutableStateFlow<String?>(null)

    fun tapOutfit(o: Outfit, level: Int) {
        viewModelScope.launch {
            val s = state.value
            message.value = when {
                o in s.owned -> { gameState.equip(o); "Надето: ${o.titleRu}" }
                level < o.unlockLevel -> "Откроется на уровне ${o.unlockLevel}"
                o.price == 0 -> { gameState.equip(o); "Надето: ${o.titleRu}" }
                gameState.buyOutfit(o) -> "Куплено: ${o.titleRu} 🎉"
                else -> "Не хватает монет: нужно ${o.price} 🪙"
            }
        }
    }

    fun buyFreeze() {
        viewModelScope.launch {
            message.value = if (gameState.buyFreeze()) "Заморозка куплена ❄️" else
                if (state.value.freezes >= StreakFreeze.MAX_OWNED) "Можно хранить не больше ${StreakFreeze.MAX_OWNED} заморозок"
                else "Нужно ${StreakFreeze.PRICE} 🪙"
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    onOpenStats: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenDictionary: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlbum: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val g by viewModel.state.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val sfx = LocalSfx.current
    val level = Xp.levelOf(stats.totalXp)
    var preview by remember { mutableStateOf<Outfit?>(null) }

    NihongoScaffold(title = "Профиль") { modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.primaryContainer)))
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Mascot(Mood.CHEER, size = 150.dp, outfit = preview ?: g.equipped)
                    LevelBadge(level)
                    XpBar(level, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Text("🪙 ${g.coins}", style = MaterialTheme.typography.titleLarge)
                        Text("❄️ ${g.freezes}", style = MaterialTheme.typography.titleLarge)
                        Text("🔥 ${stats.streak}", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = Palette.OrangeDark) }

            SectionCard {
                Text("👘 Гардероб Онигири-куна", style = MaterialTheme.typography.titleMedium)
                Text("Нажмите, чтобы надеть или купить. Монеты 🪙 дают сундуки, задания и игры.", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Outfit.entries.forEach { o ->
                        val owned = o in g.owned || (o.price == 0 && level.level >= o.unlockLevel)
                        val equipped = g.equipped == o
                        Column(
                            Modifier.width(96.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (equipped) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(2.dp, if (equipped) Palette.Green else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable { preview = o; sfx?.play(Sfx.TAP); viewModel.tapOutfit(o, level.level) }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(o.emoji, fontSize = 30.sp)
                            Text(o.titleRu, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
                            Text(
                                when {
                                    equipped -> "надето"
                                    owned -> "есть"
                                    level.level < o.unlockLevel -> "🔒 ур. ${o.unlockLevel}"
                                    else -> "🪙 ${o.price}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (equipped) Palette.GreenDark else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            SectionCard {
                Text("❄️ Заморозка серии", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Если пропустите день, заморозка автоматически сохранит серию 🔥. Можно хранить до ${StreakFreeze.MAX_OWNED}.",
                    style = MaterialTheme.typography.bodySmall,
                )
                GameButton("Купить за ${StreakFreeze.PRICE} 🪙", onClick = viewModel::buyFreeze, modifier = Modifier.fillMaxWidth(), colors = GameColorSets.Sky)
            }

            SectionCard {
                Text("Разделы", style = MaterialTheme.typography.titleMedium)
                listOf(
                    Triple("📊", "Статистика и прогноз", onOpenStats),
                    Triple("🏅", "Достижения", onOpenAchievements),
                    Triple("🎴", "Альбом кандзи", onOpenAlbum),
                    Triple("📖", "Словарь", onOpenDictionary),
                    Triple("⚙️", "Настройки", onOpenSettings),
                ).forEach { (e, t, a) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { a() }.padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(e, fontSize = 24.sp)
                        Text(t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text("›", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}
