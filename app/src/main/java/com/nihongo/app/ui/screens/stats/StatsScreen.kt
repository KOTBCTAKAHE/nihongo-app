package com.nihongo.app.ui.screens.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StageProgress
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.DictionaryRepository
import com.nihongo.app.domain.repository.ExamRecord
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.domain.repository.StudyRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class Counter(val learned: Int, val total: Int)

data class StatsUiState(
    val counters: Map<ItemType, Counter> = emptyMap(),
    val accuracy: Int? = null,
    val streak: Int = 0,
    val longest: Int = 0,
    val totalMinutes: Long = 0,
    val forecast: IntArray = IntArray(7),
    val stages: List<StageProgress> = emptyList(),
    val exams: List<ExamRecord> = emptyList(),
    val totalXp: Int = 0,
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    reviews: ReviewRepository,
    dictionary: DictionaryRepository,
    activity: ActivityRepository,
    curriculum: CurriculumRepository,
    study: StudyRepository,
) : ViewModel() {

    private val counters = combine(
        ItemType.entries.map { t ->
            combine(reviews.observeLearnedCount(t), dictionary.observeTotalCount(t)) { l, total -> t to Counter(l, total) }
        }
    ) { it.toMap() }

    private val activityStats = combine(activity.observeActivity(), activity.observeStreak(), activity.observeLongestStreak()) { days, s, l ->
        val answered = days.sumOf { it.answered }
        Triple(if (answered == 0) null else days.sumOf { it.correct } * 100 / answered, s to l, days.sumOf { it.studySeconds } / 60)
    }

    val state: StateFlow<StatsUiState> = combine(
        combine(counters, activity.observeTotalXp()) { c, xp -> c to xp },
        activityStats, reviews.observeForecast(), curriculum.observeStageProgress(), study.observeExamResults(),
    ) { cx, a, f, p, e ->
        StatsUiState(cx.first, a.first, a.second.first, a.second.second, a.third, f, p, e, cx.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())
}

@Composable
fun StatsScreen(onOpenAchievements: () -> Unit, onBack: (() -> Unit)? = null, viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NihongoScaffold(title = "Статистика", onBack = onBack) { modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                val level = com.nihongo.app.domain.game.Xp.levelOf(state.totalXp)
                com.nihongo.app.ui.components.LevelBadge(level)
                com.nihongo.app.ui.components.XpBar(level, Modifier.fillMaxWidth())
                androidx.compose.material3.TextButton(onClick = onOpenAchievements) { Text("🏅 Достижения и звания →") }
            }
            SectionCard {
                Row {
                    Metric("Серия", "🔥 ${state.streak}", Modifier.weight(1f))
                    Metric("Рекорд", "${state.longest} дн.", Modifier.weight(1f))
                }
                Row {
                    Metric("Точность", state.accuracy?.let { "$it%" } ?: "—", Modifier.weight(1f))
                    Metric("Время", "${state.totalMinutes} мин", Modifier.weight(1f))
                }
            }

            SectionCard {
                Text("Уровни JLPT", style = MaterialTheme.typography.titleMedium)
                state.stages.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.stage.titleRu, Modifier.weight(1f))
                        Text("${(p.fraction * 100).toInt()}%", style = MaterialTheme.typography.titleMedium,
                            color = if (p.stage == Stage.N5 || p.stage == Stage.N4) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                    LinearProgressIndicator(progress = { p.fraction }, modifier = Modifier.fillMaxWidth())
                    Text("Уроков: ${p.completedLessons} из ${p.totalLessons}", style = MaterialTheme.typography.labelSmall)
                }
            }

            SectionCard {
                Text("Выучено", style = MaterialTheme.typography.titleMedium)
                CounterRow("Кана", state.counters[ItemType.KANA])
                CounterRow("Слова", state.counters[ItemType.WORD])
                CounterRow("Кандзи", state.counters[ItemType.KANJI])
                CounterRow("Грамматика", state.counters[ItemType.GRAMMAR])
            }

            SectionCard {
                Text("Прогноз повторений на 7 дней", style = MaterialTheme.typography.titleMedium)
                ForecastChart(state.forecast)
            }

            if (state.exams.isNotEmpty()) {
                SectionCard {
                    Text("Пробные тесты", style = MaterialTheme.typography.titleMedium)
                    state.exams.take(6).forEach { e ->
                        val date = java.time.Instant.ofEpochMilli(e.takenAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        Row {
                            Text("${Stage.fromId(e.level).shortRu} · $date", Modifier.weight(1f))
                            Text("${e.total}% ${if (e.passed) "✓" else "✗"}",
                                color = if (e.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                        }
                        Text("Лексика ${e.vocabulary}% · Грамматика ${e.grammar}% · Чтение ${e.reading}% · Аудирование ${e.listening}%",
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun ForecastChart(values: IntArray) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.primary
    val today = LocalDate.now()
    Column {
        Row(Modifier.fillMaxWidth()) {
            values.forEach { v ->
                Text("$v", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val w = size.width / values.size
            values.forEachIndexed { i, v ->
                val h = size.height * v / max
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(i * w + w * 0.15f, size.height - h),
                    size = Size(w * 0.7f, h),
                    cornerRadius = CornerRadius(8f, 8f),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            values.indices.forEach { i ->
                val d = today.plusDays(i.toLong())
                val label = if (i == 0) "сегодня" else d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("ru"))
                Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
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
