package com.nihongo.app.ui.screens.lesson

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import com.nihongo.app.domain.exercise.Exercise
import com.nihongo.app.domain.exercise.ExerciseGenerator
import com.nihongo.app.domain.exercise.LessonSession
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.LessonContent
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.domain.repository.StrokeRepository
import com.nihongo.app.domain.repository.StudyRepository
import com.nihongo.app.ui.components.FuriganaText
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.components.SpeakButton
import com.nihongo.app.ui.exercise.ExerciseHost
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

enum class LessonPhase { LOADING, INTRO, EXERCISES, RESULT, MISSING }

data class LessonUiState(
    val phase: LessonPhase = LessonPhase.LOADING,
    val content: LessonContent? = null,
    val current: Exercise? = null,
    val step: Int = 0,
    val progress: Float = 0f,
    val score: Int = 0,
    val passed: Boolean = false,
    val mistakes: List<StudyItem> = emptyList(),
)

@HiltViewModel
class LessonViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val study: StudyRepository,
    private val strokes: StrokeRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val lessonId: String = checkNotNull(savedStateHandle["lessonId"])
    private val _state = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = _state.asStateFlow()
    val settings: StateFlow<UserSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    private var session: LessonSession? = null
    private var startedAt = 0L

    init {
        viewModelScope.launch {
            val content = study.loadLesson(lessonId)
            _state.value = if (content == null) LessonUiState(phase = LessonPhase.MISSING)
            else LessonUiState(phase = LessonPhase.INTRO, content = content)
        }
    }

    fun start() {
        val content = _state.value.content ?: return
        viewModelScope.launch {
            val strokeMap = HashMap<String, List<String>>()
            for (it in content.items) {
                if (it.japanese.length == 1 && (it.type == ItemType.KANA || it.type == ItemType.KANJI)) {
                    strokes.strokes(it.japanese)?.let { s -> strokeMap[it.japanese] = s }
                }
            }
            val gen = ExerciseGenerator(Random(System.nanoTime()), strokes = { strokeMap[it] })
            val lesson = content.lesson.lesson
            val exercises = when (lesson.kind) {
                LessonKind.REVIEW -> gen.forReview(content.items, content.pool)
                LessonKind.READING -> lesson.payload.reading?.let { gen.forReading(it) }.orEmpty()
                else -> gen.forLesson(content.items, content.pool)
            }
            val s = LessonSession(exercises)
            session = s
            startedAt = System.currentTimeMillis()
            publish(s)
        }
    }

    fun answer(correct: Boolean) {
        val s = session ?: return
        s.submit(correct)
        if (s.isFinished) finish(s) else publish(s)
    }

    private fun publish(s: LessonSession) {
        _state.value = _state.value.copy(
            phase = if (s.isFinished) LessonPhase.RESULT else LessonPhase.EXERCISES,
            current = s.current,
            step = s.answered,
            progress = s.progress,
        )
        if (s.isFinished) finish(s)
    }

    private fun finish(s: LessonSession) {
        val content = _state.value.content ?: return
        val passed = s.score >= LessonSession.PASS_SCORE
        val mistakes = content.items.filter { it.id in s.mistakes }
        _state.value = _state.value.copy(phase = LessonPhase.RESULT, current = null, score = s.score, passed = passed, mistakes = mistakes, progress = 1f)
        viewModelScope.launch {
            study.finishLesson(
                content = content,
                mistakes = s.mistakes,
                score = s.score,
                passed = passed,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtMost(60 * 60_000L),
                answered = s.answered,
                correct = s.correctAnswers,
            )
        }
    }

    fun retry() {
        _state.value = _state.value.copy(phase = LessonPhase.INTRO, current = null, step = 0, progress = 0f)
    }
}

@Composable
fun LessonScreen(
    onBack: () -> Unit,
    onOpenExam: (String) -> Unit,
    viewModel: LessonViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val content = state.content
    val title = content?.lesson?.lesson?.title ?: "Урок"

    NihongoScaffold(title = title, onBack = onBack) { modifier ->
        when (state.phase) {
            LessonPhase.LOADING -> Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.padding(32.dp))
            }
            LessonPhase.MISSING -> Text("Урок не найден", modifier.padding(16.dp))
            LessonPhase.INTRO -> Intro(content!!, settings, modifier, onStart = {
                if (content.lesson.lesson.kind == LessonKind.EXAM) onOpenExam(content.lesson.lesson.id) else viewModel.start()
            })
            LessonPhase.EXERCISES -> Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                val ex = state.current
                if (ex != null) {
                    key(state.step) {
                        ExerciseHost(
                            exercise = ex,
                            showRomaji = settings.showRomajiFor(content!!.lesson.lesson.stage),
                            onContinue = viewModel::answer,
                        )
                    }
                }
            }
            LessonPhase.RESULT -> Result(state, modifier, onRetry = viewModel::retry, onDone = onBack)
        }
    }
}

@Composable
private fun Intro(content: LessonContent, settings: UserSettings, modifier: Modifier, onStart: () -> Unit) {
    val lesson = content.lesson.lesson
    val showRomaji = settings.showRomajiFor(lesson.stage)
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (lesson.explanation.isNotBlank()) {
            SectionCard {
                Text("Объяснение", style = MaterialTheme.typography.titleMedium)
                Text(lesson.explanation, style = MaterialTheme.typography.bodyMedium)
            }
        }
        when (lesson.kind) {
            LessonKind.REVIEW -> Text(
                "Повторим ${content.items.size} элементов вперемешку. Ошибки попадут в интервальное повторение.",
                style = MaterialTheme.typography.bodyMedium,
            )
            LessonKind.READING -> lesson.payload.reading?.let { r ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        SpeakButton(r.text)
                    }
                    FuriganaText(r.text, style = JpText.body())
                }
            }
            LessonKind.EXAM -> Text(
                "Тест займёт около 15 минут. Порог: не менее 60% в сумме и 40% в каждом разделе.",
                style = MaterialTheme.typography.bodyMedium,
            )
            LessonKind.LESSON -> content.items.forEach { ItemCard(it, showRomaji) }
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
            Text(if (lesson.kind == LessonKind.EXAM) "Начать тест" else "К упражнениям")
        }
    }
}

@Composable
fun ItemCard(item: StudyItem, showRomaji: Boolean) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val big = item.type == ItemType.KANA || item.type == ItemType.KANJI
            Column(Modifier.widthIn(min = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FuriganaText(item.furiganaMarkup, style = if (big) JpText.headline() else JpText.title())
            }
            Column(Modifier.weight(1f)) {
                when (item.type) {
                    ItemType.KANA -> Text(item.romaji, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
                    ItemType.WORD -> {
                        if (item.reading != item.japanese) Text(item.reading, style = JpText.small(), color = MaterialTheme.colorScheme.secondary)
                        if (showRomaji) Text(item.romaji, style = MaterialTheme.typography.labelMedium)
                        Text(item.meaning, style = MaterialTheme.typography.bodyLarge)
                    }
                    ItemType.KANJI -> {
                        Text(item.meaning, style = MaterialTheme.typography.bodyLarge)
                        if (item.extra.on.isNotEmpty()) Text("Он: ${item.extra.on.joinToString(", ")}", style = JpText.small())
                        if (item.extra.kun.isNotEmpty()) Text("Кун: ${item.extra.kun.joinToString(", ")}", style = JpText.small())
                        if (item.extra.strokes > 0) Text("Черт: ${item.extra.strokes}", style = MaterialTheme.typography.labelSmall)
                    }
                    ItemType.GRAMMAR -> Text(item.meaning, style = MaterialTheme.typography.bodyLarge)
                }
            }
            SpeakButton(item.speech)
        }
        if (item.type == ItemType.KANJI) {
            item.extra.words.forEach { w ->
                Row(Modifier.fillMaxWidth().clickable { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FuriganaText("{${w.ja}|${w.reading}}", style = JpText.body())
                    Text("— ${w.ru}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
        item.examples.forEach { ex ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FuriganaText(ex.furigana.ifBlank { ex.japanese }, style = JpText.body())
                    Text(ex.translation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.type == ItemType.GRAMMAR || item.type == ItemType.KANA) SpeakButton(ex.furigana.ifBlank { ex.japanese })
            }
        }
    }
}

@Composable
private fun Result(state: LessonUiState, modifier: Modifier, onRetry: () -> Unit, onDone: () -> Unit) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(if (state.passed) "🎉" else "💪", style = MaterialTheme.typography.displayMedium)
        Text(if (state.passed) "Урок пройден!" else "Почти получилось", style = MaterialTheme.typography.headlineSmall)
        Text("Верно с первой попытки: ${state.score}%", style = MaterialTheme.typography.titleMedium)
        if (!state.passed) {
            Text(
                "Нужно не меньше ${LessonSession.PASS_SCORE}%, чтобы открыть следующий урок.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (state.mistakes.isNotEmpty()) {
            SectionCard {
                Text("Добавлено в повторение", style = MaterialTheme.typography.titleSmall)
                state.mistakes.forEach { m ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FuriganaText(m.furiganaMarkup, style = JpText.body())
                        Text(m.meaning, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("К учебному пути") }
        OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Пройти ещё раз") }
    }
}
