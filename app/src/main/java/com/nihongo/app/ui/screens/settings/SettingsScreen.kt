package com.nihongo.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.RomajiMode
import com.nihongo.app.domain.model.ThemeMode
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
) : ViewModel() {
    val settings: StateFlow<UserSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun setTheme(m: ThemeMode) = io { repo.setThemeMode(m) }
    fun setFurigana(v: Boolean) = io { repo.setShowFurigana(v) }
    fun setRomaji(m: RomajiMode) = io { repo.setRomajiMode(m) }
    fun setNewPerDay(n: Int) = io { repo.setNewItemsPerDay(n) }
    fun setGoal(t: GoalType, v: Int) = io { repo.setGoal(t, v) }
    fun setJpScale(s: Float) = io { repo.setJapaneseFontScale(s) }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

@Composable
fun SettingsScreen(onOpenAbout: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()

    NihongoScaffold(title = "Настройки") { modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                Text("Оформление", style = MaterialTheme.typography.titleMedium)
                ChipRow(ThemeMode.entries, s.themeMode, { it.titleRu }, viewModel::setTheme)
                Text("Размер японского текста: ${(s.japaneseFontScale * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = s.japaneseFontScale,
                    onValueChange = { viewModel.setJpScale((it * 20).roundToInt() / 20f) },
                    valueRange = 0.8f..2.0f,
                )
                Text("日本語の勉強", style = JpText.title())
            }

            SectionCard {
                Text("Подсказки", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Фуригана над кандзи", s.showFurigana, viewModel::setFurigana)
                Text("Ромадзи", style = MaterialTheme.typography.bodyMedium)
                ChipRow(RomajiMode.entries, s.romajiMode, { it.titleRu }, viewModel::setRomaji)
            }

            SectionCard {
                Text("Ежедневная цель", style = MaterialTheme.typography.titleMedium)
                ChipRow(GoalType.entries, s.goalType, { it.titleRu }) { t ->
                    viewModel.setGoal(t, if (t == GoalType.MINUTES) 10 else 30)
                }
                val (range, step) = if (s.goalType == GoalType.MINUTES) 5f..60f to 5 else 10f..200f to 10
                Text(
                    if (s.goalType == GoalType.MINUTES) "${s.goalValue} мин в день" else "${s.goalValue} карточек в день",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = s.goalValue.toFloat().coerceIn(range),
                    onValueChange = { viewModel.setGoal(s.goalType, (it / step).roundToInt() * step) },
                    valueRange = range,
                )
                Text("Новых элементов в день: ${s.newItemsPerDay}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = s.newItemsPerDay.toFloat(),
                    onValueChange = { viewModel.setNewPerDay(it.roundToInt()) },
                    valueRange = 1f..50f,
                )
            }

            SectionCard {
                Text("Данные", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Напоминания, экспорт и импорт прогресса в JSON появятся на этапе 6.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {}, enabled = false) { Text("Экспорт") }
                    OutlinedButton(onClick = {}, enabled = false) { Text("Импорт") }
                }
            }

            TextButton(onClick = onOpenAbout) { Text("Об источниках и лицензиях") }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
        }
    }
}
