package com.nihongo.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.game.Achievement
import com.nihongo.app.domain.game.Achievements
import com.nihongo.app.domain.game.PlayerStats
import com.nihongo.app.domain.game.Xp
import com.nihongo.app.domain.model.CourseUnit
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.GameRepository
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.ui.components.AchievementBadge
import com.nihongo.app.ui.components.Confetti
import com.nihongo.app.ui.components.LevelBadge
import com.nihongo.app.ui.components.MiniBars
import com.nihongo.app.ui.components.ProgressRing
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.components.StreakFlame
import com.nihongo.app.ui.components.XpBar
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class HomeUiState(
    val loaded: Boolean = false,
    val next: LessonWithState? = null,
    val nextUnit: CourseUnit? = null,
    val dueCount: Int = 0,
    val newToday: Int = 0,
    val newLimit: Int = 10,
    val streak: Int = 0,
    val goalFraction: Float = 0f,
    val goalLabel: String = "",
    val level: Xp.LevelInfo = Xp.levelOf(0),
    val weekXp: IntArray = IntArray(7),
    val todayXp: Int = 0,
    val stats: PlayerStats = PlayerStats(),
    val fresh: List<Achievement> = emptyList(),
    val today: com.nihongo.app.domain.model.DayActivity = com.nihongo.app.domain.model.DayActivity("", 0, 0, 0, 0, 0),
    val quests: List<com.nihongo.app.domain.game.Quest> = emptyList(),
    val game: com.nihongo.app.domain.repository.GameState = com.nihongo.app.domain.repository.GameState(),
    val lessonsToday: Int = 0,
    val lessonsPerDay: Int = 2,
    val guided: Boolean = true,
    /** Сколько уроков с новым материалом осталось в текущем блоке. */
    val stageLessonsLeft: Int = 0,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    curriculum: CurriculumRepository,
    reviews: ReviewRepository,
    activity: ActivityRepository,
    private val settings: SettingsRepository,
    game: GameRepository,
    private val gameState: com.nihongo.app.domain.repository.GameStateRepository,
) : ViewModel() {

    val lastReward = kotlinx.coroutines.flow.MutableStateFlow<com.nihongo.app.domain.game.Reward?>(null)

    fun claimQuest(q: com.nihongo.app.domain.game.Quest) {
        viewModelScope.launch {
            val key = com.nihongo.app.domain.game.Quests.claimKey(java.time.LocalDate.now(), q)
            if (gameState.claimQuest(key)) {
                val r = com.nihongo.app.domain.game.Chests.open(com.nihongo.app.domain.game.ChestKind.SILVER, kotlin.random.Random(System.nanoTime()))
                gameState.addReward(r)
                lastReward.value = r
            }
        }
    }

    fun dismissReward() { lastReward.value = null }

    private val lessonPart = combine(curriculum.observeNextLesson(), curriculum.observeUnits()) { next, units ->
        val unit = units.firstOrNull { u -> u.lessons.any { it.lesson.id == next?.lesson?.id } }
        val left = units.filter { it.stage == next?.lesson?.stage }.flatMap { it.lessons }
            .count { it.lesson.kind == LessonKind.LESSON && it.state != com.nihongo.app.domain.model.LessonState.COMPLETED }
        Triple(next, unit, left)
    }
    private val reviewPart = combine(reviews.observeDueCount(), reviews.observeNewToday(), settings.settings) { due, n, s -> Triple(due, n, s) }
    private val dayPart = combine(activity.observeToday(), activity.observeStreak(), activity.observeWeekXp()) { d, st, w -> Triple(d, st, w) }
    private val gamePart = combine(game.observeStats(), settings.seenAchievements, gameState.state) { s, seen, gs -> Triple(s, Achievements.fresh(s, seen), gs) }

    val state: StateFlow<HomeUiState> = combine(lessonPart, reviewPart, dayPart, gamePart) { l, r, d, g ->
        val s: UserSettings = r.third
        val today = d.first
        val (fraction, label) = when (s.goalType) {
            GoalType.MINUTES -> {
                val min = (today.studySeconds / 60).toInt()
                (min.toFloat() / s.goalValue) to "$min из ${s.goalValue} мин"
            }
            GoalType.CARDS -> {
                val c = today.reviews + today.newItems
                (c.toFloat() / s.goalValue) to "$c из ${s.goalValue} карточек"
            }
        }
        HomeUiState(
            loaded = true,
            next = l.first, nextUnit = l.second, stageLessonsLeft = l.third,
            lessonsToday = today.lessons, lessonsPerDay = s.lessonsPerDay, guided = s.guidedPacing,
            dueCount = r.first, newToday = r.second, newLimit = s.newItemsPerDay,
            streak = d.second, goalFraction = fraction, goalLabel = label,
            weekXp = d.third, todayXp = today.xp,
            level = Xp.levelOf(g.first.totalXp), stats = g.first, fresh = g.second,
            today = today, quests = com.nihongo.app.domain.game.Quests.forDay(java.time.LocalDate.now()), game = g.third,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun dismissAchievements(ids: Set<String>) {
        viewModelScope.launch { settings.markAchievementsSeen(ids) }
    }
}

@Composable
fun HomeScreen(
    onOpenLesson: (String) -> Unit,
    onOpenReview: () -> Unit,
    onOpenPath: () -> Unit,
    onOpenAchievements: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reward by viewModel.lastReward.collectAsStateWithLifecycle()
    val sfx = com.nihongo.app.ui.components.LocalSfx.current
    reward?.let { r ->
        androidx.compose.runtime.LaunchedEffect(r) { sfx?.play(com.nihongo.app.data.tts.Sfx.CHEST) }
        AlertDialog(
            onDismissRequest = viewModel::dismissReward,
            confirmButton = { Button(onClick = viewModel::dismissReward) { Text("Забрать!") } },
            title = { Text("🎁 Награда за задание", textAlign = TextAlign.Center) },
            text = {
                Box {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Text("🪙 +${r.coins}", style = MaterialTheme.typography.headlineSmall)
                        if (r.xp > 0) Text("⭐ +${r.xp}", style = MaterialTheme.typography.headlineSmall)
                        if (r.freezes > 0) Text("❄️ +1", style = MaterialTheme.typography.headlineSmall)
                    }
                    Confetti(Modifier.matchParentSize())
                }
            },
        )
    }

    if (state.loaded && state.fresh.isNotEmpty()) {
        AchievementDialog(state.fresh) { viewModel.dismissAchievements(state.fresh.mapTo(HashSet()) { it.id }) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        com.nihongo.app.ui.components.MascotSays(
            when {
                state.goalFraction >= 1f -> "Цель на сегодня выполнена! すごい！ Можно ещё немного? 😉"
                state.dueCount > 0 -> "Привет! Тебя ждут ${state.dueCount} карточек на повторение 🧠"
                state.streak > 0 -> "Серия ${state.streak} 🔥 — не прерывай её! Один урок — и готово."
                else -> "こんにちは！ Давай начнём — всего 5 минут в день!"
            },
            mood = if (state.goalFraction >= 1f) com.nihongo.app.ui.components.Mood.CHEER else com.nihongo.app.ui.components.Mood.HAPPY,
        )
        HeroCard(state)
        GoalCard(state)
        PlanCard(state)
        ContinueCard(state, onOpenLesson, onOpenPath, onOpenReview)
        QuestsCard(state, viewModel::claimQuest)
        ReviewCard(state, onOpenReview)
        if (state.stats.lessonsCompleted < 3) HowItWorks()
        WeekCard(state)
        AchievementsPreview(state, onOpenAchievements)
    }
}

@Composable
private fun HeroCard(state: HomeUiState) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer)))
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    LevelBadge(state.level)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StreakFlame(state.streak)
                    Text("🪙 ${state.game.coins}  ❄️ ${state.game.freezes}", style = MaterialTheme.typography.labelLarge)
                }
            }
            XpBar(state.level)
        }
    }
}

@Composable
private fun GoalCard(state: HomeUiState) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ProgressRing(state.goalFraction, size = 84.dp) {
                Text(
                    if (state.goalFraction >= 1f) "✓" else "${(state.goalFraction * 100).toInt().coerceAtMost(100)}%",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Цель на сегодня", style = MaterialTheme.typography.titleMedium)
                Text(state.goalLabel, style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (state.goalFraction >= 1f) "Цель выполнена — серия продолжается! 🎉"
                    else "Выполните цель, чтобы не потерять серию.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Сегодня: +${state.todayXp} XP", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun ContinueCard(state: HomeUiState, onOpenLesson: (String) -> Unit, onOpenPath: () -> Unit, onOpenReview: () -> Unit) {
    val next = state.next
    val onP = MaterialTheme.colorScheme.onPrimary
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Продолжить обучение", style = MaterialTheme.typography.labelLarge, color = onP.copy(alpha = 0.8f))
            if (next != null) {
                Text(
                    "${next.lesson.stage.titleRu} · ${state.nextUnit?.title.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = onP.copy(alpha = 0.8f),
                )
                Text(next.lesson.title, style = MaterialTheme.typography.headlineSmall, color = onP)
                Text(
                    when (next.lesson.kind) {
                        LessonKind.EXAM -> "Пробный тест JLPT"
                        LessonKind.READING -> "Чтение текста · ${next.lesson.itemCount} вопросов"
                        LessonKind.REVIEW -> "Повторение пройденного"
                        LessonKind.LESSON -> "${next.lesson.itemCount} новых элементов · ~5 минут"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = onP.copy(alpha = 0.9f),
                )
                when (next.state) {
                    com.nihongo.app.domain.model.LessonState.NEEDS_REVIEW -> {
                        Text(
                            "🧠 Сначала закрепите прошлый урок: повторите его карточки. Так знаки не забудутся — и урок сразу откроется.",
                            style = MaterialTheme.typography.bodyMedium, color = onP,
                        )
                        com.nihongo.app.ui.components.GameButton("Повторить карточки", onClick = onOpenReview,
                            modifier = Modifier.fillMaxWidth(), colors = com.nihongo.app.ui.components.GameColorSets.Sky)
                    }
                    com.nihongo.app.domain.model.LessonState.TOMORROW -> {
                        Text(
                            "🌙 На сегодня новых уроков достаточно — мозгу нужно время, чтобы запомнить. Повторяйте карточки и играйте, а завтра продолжим!",
                            style = MaterialTheme.typography.bodyMedium, color = onP,
                        )
                        com.nihongo.app.ui.components.GameButton("Повторение", onClick = onOpenReview,
                            modifier = Modifier.fillMaxWidth(), colors = com.nihongo.app.ui.components.GameColorSets.Sky)
                    }
                    else -> com.nihongo.app.ui.components.GameButton(
                        "Начать ▶",
                        onClick = { onOpenLesson(next.lesson.id) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = com.nihongo.app.ui.components.GameColorSets.Orange,
                    )
                }
            } else {
                Text("Все доступные уроки пройдены! 🎉", style = MaterialTheme.typography.titleMedium, color = onP)
            }
            TextButton(onClick = onOpenPath) { Text("Весь учебный путь →", color = onP) }
        }
    }
}

@Composable
private fun ReviewCard(state: HomeUiState, onOpenReview: () -> Unit) {
    SectionCard(containerColor = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🧠", fontSize = 32.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Повторение карточек", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.dueCount > 0) "Ждут сегодня: ${state.dueCount}" else "На сегодня всё повторено",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("Новых сегодня: ${state.newToday} из ${state.newLimit}", style = MaterialTheme.typography.labelSmall)
            }
            if (state.dueCount > 0) {
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.error).padding(horizontal = 10.dp, vertical = 4.dp),
                ) { Text("${state.dueCount}", color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.Bold) }
            }
        }
        com.nihongo.app.ui.components.GameButton(
            "Повторить · +5 XP",
            onClick = onOpenReview,
            enabled = state.dueCount > 0,
            modifier = Modifier.fillMaxWidth(),
            colors = com.nihongo.app.ui.components.GameColorSets.Sky,
        )
    }
}

@Composable
private fun PlanCard(state: HomeUiState) {
    SectionCard {
        Text("📅 План на сегодня", style = MaterialTheme.typography.titleMedium)
        val reviewDone = state.dueCount == 0
        val lessonsDone = state.guided && state.lessonsToday >= state.lessonsPerDay
        PlanStep(reviewDone, if (reviewDone) "Повторение — готово" else "Повторить карточки: ${state.dueCount}")
        PlanStep(lessonsDone,
            if (state.guided) "Новые уроки: ${state.lessonsToday.coerceAtMost(state.lessonsPerDay)} из ${state.lessonsPerDay}"
            else "Новые уроки: ${state.lessonsToday} сегодня")
        PlanStep(state.goalFraction >= 1f, "Дневная цель: ${state.goalLabel}")
        val next = state.next
        if (state.guided && next != null && state.stageLessonsLeft > 0) {
            val days = (state.stageLessonsLeft + state.lessonsPerDay - 1) / state.lessonsPerDay
            Text(
                "При таком темпе «${next.lesson.stage.titleRu}» будет пройден примерно за $days дн. " +
                    "Не спешите: регулярные повторения важнее скорости.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlanStep(done: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (done) "✅" else "⬜", fontSize = 20.sp)
        Text(text, style = MaterialTheme.typography.bodyMedium,
            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun QuestsCard(state: HomeUiState, onClaim: (com.nihongo.app.domain.game.Quest) -> Unit) {
    val date = java.time.LocalDate.now()
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🎯 Задания на сегодня", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("за каждое — 🎁", style = MaterialTheme.typography.labelMedium)
        }
        state.quests.forEach { q ->
            val progress = q.progress(state.today)
            val done = q.done(state.today)
            val claimed = com.nihongo.app.domain.game.Quests.claimKey(date, q) in state.game.claimed
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(q.emoji, fontSize = 26.sp)
                Column(Modifier.weight(1f)) {
                    Text(q.title, style = MaterialTheme.typography.bodyMedium)
                    com.nihongo.app.ui.components.GameProgress(progress.toFloat() / q.target, height = 12.dp,
                        color = if (done) com.nihongo.app.ui.theme.Palette.Green else com.nihongo.app.ui.theme.Palette.Orange)
                    Text("$progress / ${q.target}", style = MaterialTheme.typography.labelSmall)
                }
                when {
                    claimed -> Text("✅", fontSize = 26.sp)
                    done -> com.nihongo.app.ui.components.GameButton("🎁", onClick = { onClaim(q) }, colors = com.nihongo.app.ui.components.GameColorSets.Gold)
                    else -> Text("🎁", fontSize = 26.sp, modifier = Modifier.graphicsLayer { alpha = 0.35f })
                }
            }
        }
    }
}

@Composable
private fun HowItWorks() {
    SectionCard {
        Text("Как заниматься", style = MaterialTheme.typography.titleMedium)
        listOf(
            "1️⃣" to "Проходите уроки по порядку: сначала объяснение, потом упражнения.",
            "2️⃣" to "Каждый день повторяйте карточки — приложение само решит, что пора вспомнить.",
            "3️⃣" to "Ошибки не страшны: они автоматически попадут в повторение.",
            "4️⃣" to "В конце уровня сдайте пробный тест JLPT и откройте следующий.",
        ).forEach { (n, t) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(n)
                Text(t, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun WeekCard(state: HomeUiState) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Опыт за неделю", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${state.weekXp.sum()} XP", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
        }
        val today = LocalDate.now()
        val labels = (6 downTo 0).map { back ->
            if (back == 0) "сегодня" else today.minusDays(back.toLong()).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("ru"))
        }
        MiniBars(state.weekXp, labels, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun AchievementsPreview(state: HomeUiState, onOpen: () -> Unit) {
    val unlocked = Achievements.unlocked(state.stats)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Достижения", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${unlocked.size} / ${Achievements.all.size}", style = MaterialTheme.typography.labelLarge)
        }
        val show = (unlocked.takeLast(2) + Achievements.all.filter { !it.unlocked(state.stats) }).take(4)
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen), horizontalArrangement = Arrangement.SpaceEvenly) {
            show.forEach { AchievementBadge(it, state.stats, Modifier.weight(1f)) }
        }
        TextButton(onClick = onOpen) { Text("Все достижения →") }
    }
}

@Composable
private fun AchievementDialog(list: List<Achievement>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = onDismiss) { Text("Ура!") } },
        title = { Text(if (list.size == 1) "Новое достижение!" else "Новые достижения: ${list.size}", textAlign = TextAlign.Center) },
        text = {
            Box {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    list.take(4).forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(a.icon, fontSize = 36.sp)
                            Column {
                                Text(a.title, style = MaterialTheme.typography.titleMedium)
                                Text(a.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Confetti(Modifier.matchParentSize())
            }
        },
    )
}
