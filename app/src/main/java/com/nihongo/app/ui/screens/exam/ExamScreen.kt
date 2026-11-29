package com.nihongo.app.ui.screens.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.exam.ExamQuestion
import com.nihongo.app.domain.exam.ExamResult
import com.nihongo.app.domain.exam.ExamSection
import com.nihongo.app.domain.exam.MockExam
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.StudyRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.exercise.ExerciseHost
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

data class ExamUiState(
    val loading: Boolean = true,
    val stage: Stage = Stage.N5,
    val questions: List<ExamQuestion> = emptyList(),
    val index: Int = 0,
    val result: ExamResult? = null,
)

@HiltViewModel
class ExamViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val study: StudyRepository,
    private val curriculum: CurriculumRepository,
) : ViewModel() {

    private val lessonId: String = checkNotNull(savedStateHandle["lessonId"])
    private val _state = MutableStateFlow(ExamUiState())
    val state: StateFlow<ExamUiState> = _state.asStateFlow()
    private val answers = mutableListOf<Int?>()
    private var startedAt = 0L

    init { start() }

    fun start() {
        viewModelScope.launch {
            val lesson = curriculum.getLesson(lessonId)
            val stage = lesson?.lesson?.payload?.exam?.let { Stage.fromId(it) } ?: lesson?.lesson?.stage ?: Stage.N5
            val content = study.loadExam(stage)
            val questions = MockExam.generate(content.items, content.passages, Random(System.nanoTime()))
                .sortedBy { it.section.ordinal }
            answers.clear()
            startedAt = System.currentTimeMillis()
            _state.value = ExamUiState(loading = false, stage = stage, questions = questions)
        }
    }

    fun answer(correct: Boolean, picked: Int?) {
        val st = _state.value
        answers += picked
        val next = st.index + 1
        if (next >= st.questions.size) {
            val result = MockExam.score(st.questions, answers)
            _state.value = st.copy(index = next, result = result)
            viewModelScope.launch {
                study.saveExam(
                    lessonId, st.stage, result,
                    durationMs = System.currentTimeMillis() - startedAt,
                    answered = answers.size,
                    correct = st.questions.indices.count { answers.getOrNull(it) == st.questions[it].exercise.correctIndex },
                )
            }
        } else {
            _state.value = st.copy(index = next)
        }
    }
}

@Composable
fun ExamScreen(onBack: () -> Unit, viewModel: ExamViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NihongoScaffold(title = "Пробный тест JLPT ${state.stage.shortRu}", onBack = onBack) { modifier ->
        val result = state.result
        when {
            state.loading -> CircularProgressIndicator(modifier.padding(32.dp))
            result != null -> ExamResultView(result, modifier, onRetry = viewModel::start, onDone = onBack)
            state.questions.isEmpty() -> Text("Недостаточно материала для теста", modifier.padding(16.dp))
            else -> {
                val q = state.questions[state.index]
                Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q.section.titleRu, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text("${state.index + 1} / ${state.questions.size}", style = MaterialTheme.typography.labelLarge)
                    }
                    com.nihongo.app.ui.components.GameProgress(state.index.toFloat() / state.questions.size, color = com.nihongo.app.ui.theme.Palette.Orange)
                    key(state.index) {
                        // В тесте нет подсказок и мгновенной обратной связи.
                        ExerciseHost(
                            exercise = q.exercise,
                            showRomaji = false,
                            instantFeedback = false,
                            onContinue = { ok -> viewModel.answer(ok, if (ok) q.exercise.correctIndex else -1) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamResultView(result: ExamResult, modifier: Modifier, onRetry: () -> Unit, onDone: () -> Unit) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        com.nihongo.app.ui.components.Mascot(if (result.passed) com.nihongo.app.ui.components.Mood.CHEER else com.nihongo.app.ui.components.Mood.SAD, size = 120.dp)
        Text(if (result.passed) "合格" else "不合格", style = com.nihongo.app.ui.theme.JpText.display(),
            color = if (result.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
        Text(if (result.passed) "Сдали бы! Следующий уровень открыт." else "Пока не сдали бы",
            style = MaterialTheme.typography.headlineSmall)
        Text("Итог: ${result.total}%", style = MaterialTheme.typography.titleLarge)
        SectionCard {
            ExamSection.entries.forEach { s ->
                val v = result.sectionScores[s] ?: 0
                Row {
                    Text(s.titleRu, Modifier.weight(1f))
                    Text("$v%", color = if (v >= MockExam.PASS_SECTION) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                }
                LinearProgressIndicator(progress = { v / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }
        Text(
            "Порог: не менее ${MockExam.PASS_TOTAL}% в сумме и ${MockExam.PASS_SECTION}% в каждом разделе — строже реального JLPT, " +
                "потому что вопросы здесь проще.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        com.nihongo.app.ui.components.GameButton("Готово", onClick = onDone, modifier = Modifier.fillMaxWidth())
        com.nihongo.app.ui.components.GameButton("Пройти заново", onClick = onRetry, modifier = Modifier.fillMaxWidth(), colors = com.nihongo.app.ui.components.GameColorSets.Sky)
    }
}
