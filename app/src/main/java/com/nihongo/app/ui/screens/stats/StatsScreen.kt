package com.nihongo.app.ui.screens.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.StageProgress
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.DictionaryRepository
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class Counter(val learned: Int, val total: Int)

data class StatsUiState(
    val counters: Map<ItemType, Counter> = emptyMap(),
    val accuracy: Int? = null,
    val streak: Int = 0,
    val stages: List<StageProgress> = emptyList(),
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    reviews: ReviewRepository,
    dictionary: DictionaryRepository,
    activity: ActivityRepository,
    curriculum: CurriculumRepository,
) : ViewModel() {

    private val counters = combine(
        ItemType.entries.map { t ->
            combine(reviews.observeLearnedCount(t), dictionary.observeTotalCount(t)) { l, total -> t to Counter(l, total) }
        }
    ) { it.toMap() }

    private val accuracy = activity.observeActivity().map { days ->
        val answered = days.sumOf { it.answered }
        if (answered == 0) null else days.sumOf { it.correct } * 100 / answered
    }

    val state: StateFlow<StatsUiState> =
        combine(counters, accuracy, activity.observeStreak(), curriculum.observeStageProgress()) { c, a, s, p ->
            StatsUiState(c, a, s, p)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())
}

@Composable
fun StatsScreen(viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NihongoScaffold(title = "Прогресс") { modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                Text("Выучено", style = MaterialTheme.typography.titleMedium)
                CounterRow("Кана", state.counters[ItemType.KANA])
                CounterRow("Слова", state.counters[ItemType.WORD])
                CounterRow("Кандзи", state.counters[ItemType.KANJI])
                CounterRow("Грамматика", state.counters[ItemType.GRAMMAR])
            }
            SectionCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("Точность", style = MaterialTheme.typography.labelLarge)
                        Text(state.accuracy?.let { "$it%" } ?: "—", style = MaterialTheme.typography.headlineMedium)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Серия", style = MaterialTheme.typography.labelLarge)
                        Text("🔥 ${state.streak}", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
            SectionCard {
                Text("Учебный путь", style = MaterialTheme.typography.titleMedium)
                state.stages.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.stage.titleRu, Modifier.weight(1f))
                        Text("${p.completedLessons}/${p.totalLessons} · ${(p.fraction * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    }
                    LinearProgressIndicator(progress = { p.fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
            SectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text("Прогноз повторений на 7 дней", style = MaterialTheme.typography.titleSmall)
                Text(
                    "График появится на этапе 6 вместе с уведомлениями.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CounterRow(label: String, counter: Counter?) {
    val c = counter ?: Counter(0, 0)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("${c.learned} / ${c.total}", style = MaterialTheme.typography.labelLarge)
        }
        LinearProgressIndicator(
            progress = { if (c.total == 0) 0f else c.learned.toFloat() / c.total },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
