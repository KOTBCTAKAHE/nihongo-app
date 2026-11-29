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
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    curriculum: CurriculumRepository,
    reviews: ReviewRepository,
    activity: ActivityRepository,
    private val settings: SettingsRepository,
    game: GameRepository,
) : ViewModel() {

    private val lessonPart = combine(curriculum.observeNextLesson(), curriculum.observeUnits()) { next, units ->
        next to units.firstOrNull { u -> u.lessons.any { it.lesson.id == next?.lesson?.id } }
    }
    private val reviewPart = combine(reviews.observeDueCount(), reviews.observeNewToday(), settings.settings) { due, n, s -> Triple(due, n, s) }
    private val dayPart = combine(activity.observeToday(), activity.observeStreak(), activity.observeWeekXp()) { d, st, w -> Triple(d, st, w) }
    private val gamePart = combine(game.observeStats(), settings.seenAchievements) { s, seen -> s to Achievements.fresh(s, seen) }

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
            next = l.first, nextUnit = l.second,
            dueCount = r.first, newToday = r.second, newLimit = s.newItemsPerDay,
            streak = d.second, goalFraction = fraction, goalLabel = label,
            weekXp = d.third, todayXp = today.xp,
            level = Xp.levelOf(g.first.totalXp), stats = g.first, fresh = g.second,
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
        ContinueCard(state, onOpenLesson, onOpenPath)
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
                StreakFlame(state.streak)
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
private fun ContinueCard(state: HomeUiState, onOpenLesson: (String) -> Unit, onOpenPath: () -> Unit) {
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
                com.nihongo.app.ui.components.GameButton(
                    "Начать ▶",
                    onClick = { onOpenLesson(next.lesson.id) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = com.nihongo.app.ui.components.GameColorSets.Orange,
                )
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
