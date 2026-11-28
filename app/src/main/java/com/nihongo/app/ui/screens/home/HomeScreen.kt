package com.nihongo.app.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.StageProgress
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HomeUiState(
    val nextLesson: LessonWithState? = null,
    val dueCount: Int = 0,
    val streak: Int = 0,
    val goalProgress: Float = 0f,
    val goalLabel: String = "",
    val stages: List<StageProgress> = emptyList(),
    val newToday: Int = 0,
    val newLimit: Int = 10,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    curriculum: CurriculumRepository,
    reviews: ReviewRepository,
    activity: ActivityRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val goal = combine(activity.observeToday(), settings.settings) { today, s -> goalOf(today.studySeconds, today.reviews + today.newItems, s) }

    private val newInfo = combine(reviews.observeNewToday(), settings.settings) { n, s -> n to s.newItemsPerDay }

    val state: StateFlow<HomeUiState> = combine(
        combine(curriculum.observeNextLesson(), reviews.observeDueCount(), activity.observeStreak()) { a, b, c -> Triple(a, b, c) },
        goal,
        curriculum.observeStageProgress(),
        newInfo,
    ) { (next, due, streak), g, stages, nl ->
        HomeUiState(next, due, streak, g.first, g.second, stages, nl.first, nl.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun goalOf(seconds: Long, cards: Int, s: UserSettings): Pair<Float, String> = when (s.goalType) {
        GoalType.MINUTES -> {
            val min = (seconds / 60).toInt()
            (min.toFloat() / s.goalValue).coerceIn(0f, 1f) to "$min из ${s.goalValue} мин"
        }
        GoalType.CARDS -> (cards.toFloat() / s.goalValue).coerceIn(0f, 1f) to "$cards из ${s.goalValue} карточек"
    }
}

@Composable
fun HomeScreen(
    onOpenLesson: (String) -> Unit,
    onOpenReview: () -> Unit,
    onOpenPath: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    NihongoScaffold(title = "Нихонго") { modifier ->
        Column(
            modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Цель и серия
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Цель на сегодня", style = MaterialTheme.typography.titleMedium)
                        Text(state.goalLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🔥 ${state.streak}", style = MaterialTheme.typography.headlineSmall)
                        Text(daysWord(state.streak), style = MaterialTheme.typography.labelSmall)
                    }
                }
                LinearProgressIndicator(progress = { state.goalProgress }, modifier = Modifier.fillMaxWidth())
            }

            // Повторения
            SectionCard(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                Text("Повторение", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.dueCount > 0) "Ждут повторения: ${state.dueCount}" else "Сейчас повторять нечего — отлично!",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Новых карточек сегодня: ${state.newToday} из ${state.newLimit}",
                    style = MaterialTheme.typography.bodySmall,
                )
                FilledTonalButton(onClick = onOpenReview, enabled = state.dueCount > 0) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Повторить")
                }
            }

            // Следующий урок
            SectionCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                Text("Следующий урок", style = MaterialTheme.typography.titleMedium)
                val next = state.nextLesson
                if (next != null) {
                    Text(next.lesson.stage.shortRu, style = JpText.small(), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(next.lesson.title, style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { onOpenLesson(next.lesson.id) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Начать")
                    }
                } else {
                    Text("Все доступные уроки пройдены. Повторяйте карточки или пройдите пробный тест ещё раз.", style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = onOpenPath) { Text("Весь учебный путь") }
            }

            // Прогресс по блокам
            SectionCard {
                Text("Прогресс по блокам", style = MaterialTheme.typography.titleMedium)
                state.stages.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.stage.titleRu, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${(p.fraction * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    }
                    LinearProgressIndicator(progress = { p.fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

internal fun daysWord(n: Int): String {
    val mod100 = n % 100
    val mod10 = n % 10
    return when {
        mod100 in 11..14 -> "дней подряд"
        mod10 == 1 -> "день подряд"
        mod10 in 2..4 -> "дня подряд"
        else -> "дней подряд"
    }
}
