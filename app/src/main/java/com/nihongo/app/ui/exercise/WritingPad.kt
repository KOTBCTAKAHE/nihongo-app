package com.nihongo.app.ui.exercise

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nihongo.app.domain.writing.Pt
import com.nihongo.app.domain.writing.StrokeMatcher
import com.nihongo.app.domain.writing.SvgPath

/**
 * Холст для написания знака пальцем. Каждая черта сверяется с эталоном KanjiVG по форме,
 * положению и направлению; после двух ошибок подряд показывается подсказка.
 * [onFinished] получает общее число ошибок.
 */
@Composable
fun WritingPad(strokes: List<String>, onFinished: (mistakes: Int) -> Unit, modifier: Modifier = Modifier) {
    val expected = remember(strokes) { strokes.map { SvgPath.parse(it) } }
    var index by remember(strokes) { mutableIntStateOf(0) }
    var mistakes by remember(strokes) { mutableIntStateOf(0) }
    var strokeMistakes by remember(strokes) { mutableIntStateOf(0) }
    var showOutline by remember { mutableStateOf(true) }
    var flashError by remember(strokes) { mutableStateOf(false) }
    val current = remember(strokes) { mutableStateListOf<Offset>() }

    val ink = MaterialTheme.colorScheme.onSurface
    val guide = MaterialTheme.colorScheme.outline
    val hintColor = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error
    val done = index >= expected.size

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .pointerInput(strokes, index) {
                    if (index >= expected.size) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        current.clear()
                        current += down.position
                        flashError = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            current += change.position
                            change.consume()
                        }
                        val scale = size.width / StrokeMatcher.BOX
                        val user = current.map { Pt(it.x / scale, it.y / scale) }
                        if (StrokeMatcher.matches(user, expected[index])) {
                            index++
                            strokeMistakes = 0
                            if (index >= expected.size) onFinished(mistakes)
                        } else {
                            mistakes++
                            strokeMistakes++
                            flashError = true
                        }
                        current.clear()
                    }
                },
        ) {
            val scale = size.width / StrokeMatcher.BOX
            drawGuides(guide)
            val strokeWidth = 5.5f * scale
            if (showOutline || done) {
                expected.forEachIndexed { i, pts ->
                    if (i >= index) drawPolyline(pts, scale, guide.copy(alpha = 0.22f), strokeWidth)
                }
            }
            for (i in 0 until index.coerceAtMost(expected.size)) drawPolyline(expected[i], scale, ink, strokeWidth)
            if (!done && strokeMistakes >= 2) {
                val pts = expected[index]
                drawPolyline(pts, scale, hintColor.copy(alpha = 0.7f), strokeWidth)
                pts.firstOrNull()?.let { drawCircle(hintColor, radius = 4f * scale, center = Offset(it.x * scale, it.y * scale)) }
            }
            if (current.size > 1) {
                val path = Path().apply {
                    moveTo(current[0].x, current[0].y)
                    for (p in current.drop(1)) lineTo(p.x, p.y)
                }
                drawPath(path, if (flashError) errorColor else ink.copy(alpha = 0.8f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (done) "Готово!" else "Черта ${index + 1} из ${expected.size}",
                style = MaterialTheme.typography.labelLarge,
                color = if (flashError) errorColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilterChip(selected = showOutline, onClick = { showOutline = !showOutline }, label = { Text("Контур") })
            if (!done) {
                TextButton(onClick = { strokeMistakes = 2 }) { Text("Подсказка") }
            }
        }
        if (flashError && !done) {
            Text(
                "Не та черта: проверьте порядок, направление и положение.",
                style = MaterialTheme.typography.bodySmall,
                color = errorColor,
            )
        }
    }
}

private fun DrawScope.drawGuides(color: Color) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 12f))
    val c = color.copy(alpha = 0.35f)
    drawLine(c, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 2f, pathEffect = dash)
    drawLine(c, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 2f, pathEffect = dash)
}

private fun DrawScope.drawPolyline(points: List<Pt>, scale: Float, color: Color, width: Float) {
    if (points.isEmpty()) return
    val path = Path().apply {
        moveTo(points[0].x * scale, points[0].y * scale)
        for (p in points.drop(1)) lineTo(p.x * scale, p.y * scale)
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
