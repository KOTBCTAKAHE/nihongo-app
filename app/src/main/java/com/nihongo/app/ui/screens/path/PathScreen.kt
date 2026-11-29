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
fun PathScreen(onOpenLesson: (String) -> Unit, viewModel: PathViewModel = hiltViewModel()) {
    val units by viewModel.units.collectAsStateWithLifecycle()
    val rows = remember(units) { buildRows(units.orEmpty()) }
    val listState = rememberLazyListState()
    var scrolled by remember { mutableStateOf(false) }

    LaunchedEffect(rows) {
        if (!scrolled && rows.isNotEmpty()) {
            val idx = rows.indexOfFirst { it is PathRow.Node && it.lesson.state == LessonState.AVAILABLE }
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
                    is PathRow.Node -> LessonNode(row, onOpenLesson)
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
}

@Composable
private fun StageHeader(row: PathRow.StageHeader) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(row.stage.titleRu, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(row.stage.shortRu, fontFamily = NotoSansJp, fontSize = 22.sp, color = stageColor(row.stage))
        }
        LinearProgressIndicator(
            progress = { if (row.total == 0) 0f else row.done.toFloat() / row.total },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            color = stageColor(row.stage),
        )
        Text("Пройдено ${row.done} из ${row.total} уроков", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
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
private fun LessonNode(row: PathRow.Node, onOpen: (String) -> Unit) {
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
    }
    val bg = when (state) {
        LessonState.COMPLETED -> Brush.linearGradient(listOf(com.nihongo.app.ui.theme.Palette.Gold, com.nihongo.app.ui.theme.Palette.Gold))
        LessonState.AVAILABLE -> Brush.linearGradient(listOf(c, c.copy(alpha = 0.8f)))
        LessonState.LOCKED -> Brush.linearGradient(listOf(locked, locked))
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.offset(x = shift), horizontalAlignment = Alignment.CenterHorizontally) {
            if (state == LessonState.AVAILABLE) {
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(c).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("НАЧАТЬ", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
                    .clickable(enabled = state != LessonState.LOCKED) { onOpen(l.lesson.id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (state == LessonState.LOCKED) "🔒" else nodeGlyph(l),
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
