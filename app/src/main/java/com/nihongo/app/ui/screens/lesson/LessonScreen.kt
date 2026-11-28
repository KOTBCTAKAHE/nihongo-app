package com.nihongo.app.ui.screens.lesson

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.LessonState
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LessonUiState(
    val loading: Boolean = true,
    val lesson: LessonWithState? = null,
    val items: List<StudyItem> = emptyList(),
    val finished: Boolean = false,
)

@HiltViewModel
class LessonViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val curriculum: CurriculumRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val lessonId: String = checkNotNull(savedStateHandle["lessonId"])

    private val _state = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    val settings: StateFlow<UserSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    init {
        viewModelScope.launch {
            val lesson = curriculum.getLesson(lessonId)
            val items = curriculum.getLessonItems(lessonId)
            _state.value = LessonUiState(loading = false, lesson = lesson, items = items)
        }
    }

    /** Этап 1: упражнений ещё нет, урок отмечается пройденным вручную. Движок уроков — этапы 2–3. */
    fun completeLesson() {
        viewModelScope.launch {
            curriculum.markLessonCompleted(lessonId, score = 100)
            _state.value = _state.value.copy(finished = true)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LessonScreen(onBack: () -> Unit, viewModel: LessonViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val lesson = state.lesson

    NihongoScaffold(title = lesson?.lesson?.title ?: "Урок", onBack = onBack) { modifier ->
        if (state.loading) {
            Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
            }
            return@NihongoScaffold
        }
        if (lesson == null) {
            Text("Урок не найден", modifier.padding(16.dp))
            return@NihongoScaffold
        }
        val showRomaji = settings.showRomajiFor(lesson.lesson.stage)

        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (lesson.lesson.explanation.isNotBlank()) {
                SectionCard {
                    Text("Объяснение", style = MaterialTheme.typography.titleMedium)
                    Text(lesson.lesson.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (state.items.isNotEmpty()) {
                Text("Новые элементы", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.items.forEach { item ->
                        Card(Modifier.width(96.dp)) {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(item.japanese, style = JpText.headline(), textAlign = TextAlign.Center)
                                if (showRomaji && item.romaji.isNotBlank()) {
                                    Text(item.romaji, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                }
            }

            SectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text("Упражнения появятся на этапе 2", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Сейчас это каркас приложения. Чтобы проверить последовательное открытие уроков, " +
                        "урок можно отметить пройденным вручную.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.finished || lesson.state == LessonState.COMPLETED) {
                    Text("✓ Урок пройден", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleSmall)
                    Button(onClick = onBack) { Text("К учебному пути") }
                } else {
                    Button(onClick = viewModel::completeLesson) { Text("Отметить пройденным") }
                }
            }
        }
    }
}
