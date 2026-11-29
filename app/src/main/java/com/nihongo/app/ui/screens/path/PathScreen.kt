package com.nihongo.app.ui.screens.path

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.CourseUnit
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.LessonState
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.ui.components.Gold
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.theme.NotoSansJp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.sin

@HiltViewModel
class PathViewModel @Inject constructor(curriculum: CurriculumRepository) : ViewModel() {
    val units: StateFlow<List<CourseUnit>?> = curriculum.observeUnits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private sealed interface PathRow {
    val key: String

    data class StageHeader(val stage: Stage, val done: Int, val total: Int) : PathRow {
        override val key get() = "s_${stage.name}"
    }

    data class UnitBanner(val unit: CourseUnit, val index: Int) : PathRow {
        override val key get() = "u_${unit.id}"
    }

    data class Node(val lesson: LessonWithState, val position: Int, val stage: Stage) : PathRow {
        override val key get() = "l_${lesson.lesson.id}"
    }
}

@Composable
fun PathScreen(onOpenLesson: (String) -> Unit, onOpenReview: () -> Unit = {}, viewModel: PathViewModel = hiltViewModel()) {
    val units by viewModel.units.collectAsStateWithLifecycle()
    val rows = remember(units) { buildRows(units.orEmpty()) }
    val listState = rememberLazyListState()
    var scrolled by remember { mutableStateOf(false) }

    LaunchedEffect(rows) {
        if (!scrolled && rows.isNotEmpty()) {
            val idx = rows.indexOfFirst { it is PathRow.Node && it.lesson.state in setOf(LessonState.AVAILABLE, LessonState.NEEDS_REVIEW, LessonState.TOMORROW) }
            if (idx > 2) listState.scrollToItem(idx - 2)
            scrolled = true
        }
    }

    NihongoScaffold(title = "Учебный путь") { modifier ->
        LazyColumn(modifier = modifier, state = listState, contentPadding = PaddingValues(16.dp)) {
            items(rows, key = { it.key }) { row ->
                when (row) {
                    is PathRow.StageHeader -> StageHeader(row)
                    is PathRow.UnitBanner -> UnitBanner(row)
                    is PathRow.Node -> LessonNode(row, onOpenLesson, onOpenReview)
                }
            }
        }
    }
}

private fun buildRows(units: List<CourseUnit>): List<PathRow> {
    val rows = mutableListOf<PathRow>()
    units.groupBy { it.stage }.toSortedMap().forEach { (stage, us) ->
        val all = us.flatMap { it.lessons }
        rows += PathRow.StageHeader(stage, all.count { it.state == LessonState.COMPLETED }, all.size)
        us.forEachIndexed { i, u ->
            rows += PathRow.UnitBanner(u, i + 1)
            u.lessons.forEachIndexed { j, l -> rows += PathRow.Node(l, j, stage) }
        }
    }
    return rows
}

@Composable
private fun stageColor(stage: Stage): Color = when (stage) {
    Stage.HIRAGANA -> com.nihongo.app.ui.theme.Palette.Orange
    Stage.KATAKANA -> com.nihongo.app.ui.theme.Palette.Purple
    Stage.N5 -> com.nihongo.app.ui.theme.Palette.Green
    Stage.N4 -> com.nihongo.app.ui.theme.Palette.Sky
    Stage.TRAVEL -> com.nihongo.app.ui.theme.Palette.Pink
}

private data class Region(val emoji: String, val place: String, val jp: String, val scenery: String)

private fun regionOf(stage: Stage) = when (stage) {
    Stage.HIRAGANA -> Region("🏡", "Деревня Хирагана", "ひらがな村", "🌾 🐓 🌸 🏡 🌳")
    Stage.KATAKANA -> Region("⛵", "Порт Катакана", "カタカナ港", "⚓ 🐟 ⛵ 🌊 🦀")
    Stage.N5 -> Region("⛩️", "Киото · JLPT N5", "京都", "⛩️ 🍵 🦌 🏯 🍁")
    Stage.TRAVEL -> Region("🧳", "В поездку", "旅行", "✈️ 🏨 🚃 🍜 🛍️")
    Stage.N4 -> Region("🗼", "Токио · JLPT N4", "東京", "🗼 🚅 🍣 🌃 🎌")
}

@Composable
private fun StageHeader(row: PathRow.StageHeader) {
    val r = regionOf(row.stage)
    val c = stageColor(row.stage)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(c.copy(alpha = 0.95f), androidx.compose.ui.graphics.lerp(c, Color.Black, 0.2f))))
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.emoji, fontSize = 40.sp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(r.place, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(r.jp, fontFamily = NotoSansJp, fontSize = 18.sp, color = Color.White.copy(alpha = 0.9f))
                }
            }
            Text(r.scenery, fontSize = 22.sp, modifier = Modifier.padding(vertical = 8.dp))
            com.nihongo.app.ui.components.GameProgress(
                if (row.total == 0) 0f else row.done.toFloat() / row.total,
                color = com.nihongo.app.ui.theme.Palette.Gold,
            )
            Text("Пройдено ${row.done} из ${row.total} уроков", style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun UnitBanner(row: PathRow.UnitBanner) {
    val u = row.unit
    val c = stageColor(u.stage)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(c, c.copy(alpha = 0.75f))))
            .padding(16.dp),
    ) {
        Column {
            Text("РАЗДЕЛ ${row.index}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            Text(u.title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            if (u.description.isNotBlank()) Text(u.description, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
            Text("${u.completedCount} / ${u.lessons.size} ✓", style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun nodeGlyph(l: LessonWithState): String {
    val lesson = l.lesson
    return when (lesson.kind) {
        LessonKind.EXAM -> "試"
        LessonKind.READING -> "読"
        LessonKind.REVIEW -> "復"
        LessonKind.LESSON -> when {
            lesson.id.contains("_g_") -> "文"
            lesson.id.contains("_k_") -> "字"
            lesson.id.contains("_w_") -> "語"
            lesson.stage == Stage.KATAKANA -> "ア"
            else -> "あ"
        }
    }
}

@Composable
private fun LessonNode(row: PathRow.Node, onOpen: (String) -> Unit, onOpenReview: () -> Unit) {
    val l = row.lesson
    val c = stageColor(row.stage)
    val state = l.state
    val shift = (sin(row.position * 0.9) * 70).dp
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(
        1f, if (state == LessonState.AVAILABLE) 1.08f else 1f,
        infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "s",
    )
    val locked = MaterialTheme.colorScheme.surfaceVariant
    val edgeColor = when (state) {
        LessonState.COMPLETED -> com.nihongo.app.ui.theme.Palette.GoldDark
        LessonState.AVAILABLE -> androidx.compose.ui.graphics.lerp(c, Color.Black, 0.25f)
        LessonState.LOCKED -> MaterialTheme.colorScheme.outlineVariant
        LessonState.NEEDS_REVIEW -> com.nihongo.app.ui.theme.Palette.SkyDark
        LessonState.TOMORROW -> com.nihongo.app.ui.theme.Palette.PurpleDark
    }
    val bg = when (state) {
        LessonState.COMPLETED -> Brush.linearGradient(listOf(com.nihongo.app.ui.theme.Palette.Gold, com.nihongo.app.ui.theme.Palette.Gold))
        LessonState.AVAILABLE -> Brush.linearGradient(listOf(c, c.copy(alpha = 0.8f)))
        LessonState.LOCKED -> Brush.linearGradient(listOf(locked, locked))
        LessonState.NEEDS_REVIEW -> Brush.linearGradient(listOf(com.nihongo.app.ui.theme.Palette.Sky, com.nihongo.app.ui.theme.Palette.Sky))
        LessonState.TOMORROW -> Brush.linearGradient(listOf(com.nihongo.app.ui.theme.Palette.Purple.copy(alpha = 0.6f), com.nihongo.app.ui.theme.Palette.Purple.copy(alpha = 0.6f)))
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.offset(x = shift), horizontalAlignment = Alignment.CenterHorizontally) {
            val badge = when (state) {
                LessonState.AVAILABLE -> "НАЧАТЬ" to c
                LessonState.NEEDS_REVIEW -> "СНАЧАЛА ПОВТОРИТЬ 🧠" to com.nihongo.app.ui.theme.Palette.Sky
                LessonState.TOMORROW -> "ЗАВТРА 🌙" to com.nihongo.app.ui.theme.Palette.Purple
                else -> null
            }
            badge?.let { (t, bc) ->
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(bc).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text(t, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .scale(scale)
                    .size(if (l.lesson.kind == LessonKind.EXAM) 84.dp else 68.dp)
                    .drawBehind {
                        drawCircle(edgeColor, radius = size.minDimension / 2, center = androidx.compose.ui.geometry.Offset(center.x, center.y + 6.dp.toPx()))
                    }
                    .clip(CircleShape)
                    .background(bg)
                    .border(3.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(enabled = state != LessonState.LOCKED && state != LessonState.TOMORROW) {
                        if (state == LessonState.NEEDS_REVIEW) onOpenReview() else onOpen(l.lesson.id)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (state) {
                        LessonState.LOCKED -> "🔒"
                        LessonState.TOMORROW -> "🌙"
                        LessonState.NEEDS_REVIEW -> "🧠"
                        else -> nodeGlyph(l)
                    },
                    fontFamily = NotoSansJp,
                    fontSize = 28.sp,
                    color = if (state == LessonState.LOCKED) MaterialTheme.colorScheme.outline else Color.White,
                )
            }
            Text(
                l.lesson.title.removePrefix("Слова: ").removePrefix("Грамматика: ").removePrefix("Чтение: "),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                color = if (state == LessonState.LOCKED) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(150.dp).padding(top = 4.dp),
                maxLines = 2,
            )
            if (state == LessonState.COMPLETED) {
                Text("✓ ${l.bestScore ?: 100}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}
