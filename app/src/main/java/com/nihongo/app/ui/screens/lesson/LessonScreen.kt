package com.nihongo.app.ui.screens.lesson

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nihongo.app.domain.game.Xp
import com.nihongo.app.ui.components.Confetti
import com.nihongo.app.ui.components.GameButton
import com.nihongo.app.ui.components.GameColorSets
import com.nihongo.app.ui.components.GameProgress
import com.nihongo.app.ui.components.Mascot
import com.nihongo.app.ui.components.MascotSays
import com.nihongo.app.ui.components.Mood
import com.nihongo.app.ui.components.Flame
import com.nihongo.app.ui.components.Gold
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

enum class LessonPhase { LOADING, INTRO, EXERCISES, RESULT, OUT_OF_HEARTS, MISSING }

data class LessonUiState(
    val phase: LessonPhase = LessonPhase.LOADING,
    val content: LessonContent? = null,
    val current: Exercise? = null,
    val step: Int = 0,
    val progress: Float = 0f,
    val score: Int = 0,
    val passed: Boolean = false,
    val mistakes: List<StudyItem> = emptyList(),
    val combo: Int = 0,
    val maxCombo: Int = 0,
    val sessionXp: Int = 0,
    val xpEarned: Int = 0,
    val total: Int = 0,
    val durationSec: Long = 0,
    /** null — сердечки выключены. */
    val hearts: Int? = null,
    val chest: com.nihongo.app.domain.game.ChestKind? = null,
    val reward: com.nihongo.app.domain.game.Reward? = null,
    val levelUp: Int? = null,
)

@HiltViewModel
class LessonViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val study: StudyRepository,
    private val strokes: StrokeRepository,
    settingsRepository: SettingsRepository,
    private val activity: com.nihongo.app.domain.repository.ActivityRepository,
    private val gameState: com.nihongo.app.domain.repository.GameStateRepository,
) : ViewModel() {

    private val lessonId: String = checkNotNull(savedStateHandle["lessonId"])
    private val _state = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = _state.asStateFlow()
    val settings: StateFlow<UserSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    private var session: LessonSession? = null
    private var startedAt = 0L
    private var listeningCorrect = 0
    private var xpBefore = 0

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
            listeningCorrect = 0
            xpBefore = activity.observeTotalXp().first()
            _state.value = _state.value.copy(
                hearts = if (settings.value.heartsEnabled) com.nihongo.app.domain.game.Hearts.MAX else null,
                chest = null, reward = null, levelUp = null,
            )
            publish(s)
        }
    }

    fun answer(correct: Boolean) {
        val s = session ?: return
        val ex = s.current
        if (correct && ex != null && (ex.kind == com.nihongo.app.domain.exercise.ExerciseKind.LISTENING ||
                ex.kind == com.nihongo.app.domain.exercise.ExerciseKind.SENTENCE_LISTENING)
        ) listeningCorrect++
        val combo = if (correct) _state.value.combo + 1 else 0
        val hearts = _state.value.hearts?.let { if (correct) it else it - 1 }
        _state.value = _state.value.copy(
            combo = combo,
            maxCombo = maxOf(_state.value.maxCombo, combo),
            sessionXp = _state.value.sessionXp + if (correct) Xp.CORRECT_ANSWER else 0,
            hearts = hearts,
        )
        s.submit(correct)
        when {
            hearts != null && hearts <= 0 -> outOfHearts(s)
            s.isFinished -> finish(s)
            else -> publish(s)
        }
    }

    private fun outOfHearts(s: LessonSession) {
        val content = _state.value.content ?: return
        _state.value = _state.value.copy(phase = LessonPhase.OUT_OF_HEARTS, current = null)
        viewModelScope.launch {
            study.finishLesson(
                content = content, mistakes = s.mistakes, score = 0, passed = false,
                durationMs = System.currentTimeMillis() - startedAt, answered = s.answered, correct = s.correctAnswers,
                xp = s.firstTryCorrect * Xp.CORRECT_ANSWER / 2, listening = listeningCorrect,
            )
        }
    }

    /** Открыть сундук после урока: монеты, бонусный XP, иногда заморозка серии. */
    fun openChest() {
        val kind = _state.value.chest ?: return
        if (_state.value.reward != null) return
        val reward = com.nihongo.app.domain.game.Chests.open(kind, Random(System.nanoTime()))
        _state.value = _state.value.copy(reward = reward)
        viewModelScope.launch {
            gameState.addReward(reward)
            if (reward.xp > 0) activity.addStudy(seconds = 0, xp = reward.xp)
        }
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
        val xp = Xp.forLesson(s.firstTryCorrect, passed, s.score == 100 && s.total > 0, _state.value.maxCombo)
        val duration = (System.currentTimeMillis() - startedAt).coerceAtMost(60 * 60_000L)
        val before = Xp.levelOf(xpBefore).level
        val after = Xp.levelOf(xpBefore + xp).level
        _state.value = _state.value.copy(
            phase = LessonPhase.RESULT, current = null, score = s.score, passed = passed, mistakes = mistakes,
            progress = 1f, xpEarned = xp, total = s.total, durationSec = duration / 1000,
            chest = if (passed) com.nihongo.app.domain.game.Chests.forLesson(s.score) else null,
            levelUp = after.takeIf { it > before },
        )
        viewModelScope.launch {
            study.finishLesson(
                content = content,
                mistakes = s.mistakes,
                score = s.score,
                passed = passed,
                durationMs = duration,
                answered = s.answered,
                correct = s.correctAnswers,
                xp = xp,
                listening = listeningCorrect,
            )
        }
    }

    fun retry() {
        _state.value = _state.value.copy(phase = LessonPhase.INTRO, current = null, step = 0, progress = 0f, combo = 0, maxCombo = 0, sessionXp = 0)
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
                LessonTopBar(state)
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
            LessonPhase.RESULT -> Result(state, modifier, onRetry = viewModel::retry, onDone = onBack, onOpenChest = viewModel::openChest)
            LessonPhase.OUT_OF_HEARTS -> OutOfHearts(modifier, onRetry = viewModel::retry, onBack = onBack)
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
        MascotSays(
            when (lesson.kind) {
                LessonKind.LESSON -> "Сначала посмотрим новое! Нажимай 🔊, чтобы послушать, а потом — упражнения."
                LessonKind.REVIEW -> "Повторим пройденное! Ошибки я запомню и напомню позже."
                LessonKind.READING -> "Прочитай текст и ответь на вопросы. Можно послушать 🔊"
                LessonKind.EXAM -> "Большой тест! Без подсказок. Ты справишься! 💪"
            },
            mood = if (lesson.kind == LessonKind.EXAM) Mood.THINK else Mood.HAPPY,
        )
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
        val st = content.lesson.state
        if (st == com.nihongo.app.domain.model.LessonState.NEEDS_REVIEW || st == com.nihongo.app.domain.model.LessonState.TOMORROW) {
            MascotSays(
                if (st == com.nihongo.app.domain.model.LessonState.NEEDS_REVIEW)
                    "Сначала повтори карточки прошлого урока — тогда этот откроется. Так ничего не забудется!"
                else "На сегодня новых уроков хватит 🌙 Завтра продолжим, а сейчас можно повторить карточки.",
                Mood.THINK,
            )
        }
        GameButton(
            if (lesson.kind == LessonKind.EXAM) "Начать тест" else "К упражнениям",
            onClick = onStart,
            modifier = Modifier.fillMaxWidth(),
            enabled = st == com.nihongo.app.domain.model.LessonState.AVAILABLE || st == com.nihongo.app.domain.model.LessonState.COMPLETED,
            colors = if (lesson.kind == LessonKind.EXAM) GameColorSets.Orange else GameColorSets.Green,
        )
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
                    ItemType.KANA -> {
                        Text(item.romaji, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
                        item.extra.note?.let { Text("💡 $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    ItemType.WORD -> {
                        if (item.extra.topic == "travel") item.extra.note?.let { Text("🧳 $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
private fun LessonTopBar(state: LessonUiState) {
    val p by animateFloatAsState(state.progress, tween(400), label = "p")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        state.hearts?.let { h ->
            val scale by animateFloatAsState(1f, label = "h")
            androidx.compose.animation.AnimatedContent(h, label = "hearts") { v ->
                Text("❤️ $v", style = MaterialTheme.typography.titleMedium, color = com.nihongo.app.ui.theme.Palette.Red,
                    fontWeight = FontWeight.Bold, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
            }
        }
        GameProgress(p, Modifier.weight(1f))
        AnimatedVisibility(state.combo >= 2) {
            Text("🔥×${state.combo}", style = MaterialTheme.typography.titleMedium, color = Flame, fontWeight = FontWeight.Bold)
        }
        // XP «подпрыгивает» при каждом начислении
        androidx.compose.animation.AnimatedContent(
            state.sessionXp,
            transitionSpec = {
                (androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutVertically { -it } + androidx.compose.animation.fadeOut())
            },
            label = "xp",
        ) { xp ->
            Text("⭐ $xp", style = MaterialTheme.typography.titleMedium, color = Gold, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Result(state: LessonUiState, modifier: Modifier, onRetry: () -> Unit, onDone: () -> Unit, onOpenChest: () -> Unit) {
    val sfx = com.nihongo.app.ui.components.LocalSfx.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        sfx?.play(if (state.passed) com.nihongo.app.data.tts.Sfx.COMPLETE else com.nihongo.app.data.tts.Sfx.WRONG)
        if (state.levelUp != null) {
            kotlinx.coroutines.delay(900)
            sfx?.play(com.nihongo.app.data.tts.Sfx.LEVEL_UP)
        }
    }
    Box(modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Mascot(if (state.passed) Mood.CHEER else Mood.SAD, size = 140.dp)
        Text(
            when {
                state.score == 100 -> "Идеально! Без единой ошибки"
                state.passed -> "Урок пройден!"
                else -> "Почти получилось"
            },
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ResultTile("Опыт", "+${state.xpEarned}", Gold, Modifier.weight(1f))
            ResultTile("Точность", "${state.score}%", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            ResultTile("Комбо", "×${state.maxCombo}", Flame, Modifier.weight(1f))
        }
        Text("Время: ${state.durationSec / 60} мин ${state.durationSec % 60} с", style = MaterialTheme.typography.bodyMedium)
        state.levelUp?.let { lvl ->
            val rank = com.nihongo.app.domain.game.Rank.of(lvl)
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(com.nihongo.app.ui.theme.Palette.Purple, com.nihongo.app.ui.theme.Palette.Sky)))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🎊 НОВЫЙ УРОВЕНЬ $lvl!", style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.Color.White)
                    Text("${rank.japanese} · ${rank.titleRu}", style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        state.chest?.let { kind -> ChestCard(kind, state.reward, onOpenChest) }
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
        GameButton(if (state.passed) "Продолжить" else "К учебному пути", onClick = onDone, modifier = Modifier.fillMaxWidth())
        GameButton("Пройти ещё раз", onClick = onRetry, modifier = Modifier.fillMaxWidth(), colors = GameColorSets.Sky)
    }
    if (state.passed) Confetti()
    }
}

@Composable
private fun ChestCard(kind: com.nihongo.app.domain.game.ChestKind, reward: com.nihongo.app.domain.game.Reward?, onOpen: () -> Unit) {
    val sfx = com.nihongo.app.ui.components.LocalSfx.current
    val wobble = androidx.compose.animation.core.rememberInfiniteTransition(label = "chest")
    val angle by wobble.animateFloat(
        -8f, 8f,
        androidx.compose.animation.core.infiniteRepeatable(tween(220), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "a",
    )
    val pop by animateFloatAsState(if (reward != null) 1.25f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f), label = "pop")
    SectionCard(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (reward == null) kind.emoji else "✨",
                fontSize = 64.sp,
                modifier = Modifier.graphicsLayer {
                    rotationZ = if (reward == null) angle else 0f
                    scaleX = pop; scaleY = pop
                },
            )
            Text(kind.titleRu, style = MaterialTheme.typography.titleMedium)
            if (reward == null) {
                GameButton("Открыть", onClick = { sfx?.play(com.nihongo.app.data.tts.Sfx.CHEST); onOpen() },
                    modifier = Modifier.fillMaxWidth(), colors = GameColorSets.Gold)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("🪙 +${reward.coins}", style = MaterialTheme.typography.titleLarge)
                    if (reward.xp > 0) Text("⭐ +${reward.xp}", style = MaterialTheme.typography.titleLarge)
                    if (reward.freezes > 0) Text("❄️ +1", style = MaterialTheme.typography.titleLarge)
                }
                if (reward.freezes > 0) Text("Заморозка серии спасёт 🔥, если пропустите день", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun OutOfHearts(modifier: Modifier, onRetry: () -> Unit, onBack: () -> Unit) {
    val sfx = com.nihongo.app.ui.components.LocalSfx.current
    androidx.compose.runtime.LaunchedEffect(Unit) { sfx?.play(com.nihongo.app.data.tts.Sfx.WRONG) }
    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Mascot(Mood.SAD, size = 140.dp)
        Text("💔 Сердечки закончились", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Ничего страшного! Ошибки уже добавлены в повторение. Посмотрите объяснение ещё раз и попробуйте снова.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        GameButton("Попробовать снова", onClick = onRetry, modifier = Modifier.fillMaxWidth())
        GameButton("К учебному пути", onClick = onBack, modifier = Modifier.fillMaxWidth(), colors = GameColorSets.Sky)
        Text("Сердечки можно выключить в настройках", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ResultTile(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).border(2.dp, color, RoundedCornerShape(16.dp)).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}
