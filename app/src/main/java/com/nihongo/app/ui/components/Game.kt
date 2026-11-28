package com.nihongo.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongo.app.domain.game.Achievement
import com.nihongo.app.domain.game.PlayerStats
import com.nihongo.app.domain.game.Xp
import com.nihongo.app.ui.theme.JpText
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Плашка уровня: кружок с номером + звание по-японски и по-русски. */
@Composable
fun LevelBadge(info: Xp.LevelInfo, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary))),
            contentAlignment = Alignment.Center,
        ) {
            Text("${info.level}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.4f).sp)
        }
        Column {
            Text(info.rank.japanese, style = JpText.title(), color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("${info.rank.titleRu} · уровень ${info.level}", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Полоса опыта с анимацией. */
@Composable
fun XpBar(info: Xp.LevelInfo, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(info.fraction, tween(800, easing = FastOutSlowInEasing), label = "xp")
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(p.coerceIn(0.02f, 1f))
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Brush.horizontalGradient(listOf(Gold, MaterialTheme.colorScheme.secondary))),
            )
        }
        Text(
            "${info.intoLevel} / ${info.needed} XP до уровня ${info.level + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

val Gold = Color(0xFFF2B705)
val Flame = Color(0xFFFF7A1A)

/** Кольцо прогресса (дневная цель). */
@Composable
fun ProgressRing(
    fraction: Float,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    stroke: Dp = 10.dp,
    color: Color = MaterialTheme.colorScheme.tertiary,
    content: @Composable () -> Unit = {},
) {
    val p by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(900), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val s = Size(this.size.width - w, this.size.height - w)
            val o = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, o, s, style = Stroke(w))
            drawArc(color, -90f, 360f * p, false, o, s, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Пламя серии: «дышит», когда серия активна. */
@Composable
fun StreakFlame(streak: Int, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "flame")
    val scale by t.animateFloat(1f, if (streak > 0) 1.12f else 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "s")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (streak > 0) "🔥" else "🪵", fontSize = 34.sp, modifier = Modifier.scale(scale))
        Text("$streak", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (streak > 0) Flame else MaterialTheme.colorScheme.outline)
        Text(daysWord(streak), style = MaterialTheme.typography.labelSmall)
    }
}

fun daysWord(n: Int): String {
    val mod100 = n % 100
    val mod10 = n % 10
    return when {
        mod100 in 11..14 -> "дней подряд"
        mod10 == 1 -> "день подряд"
        mod10 in 2..4 -> "дня подряд"
        else -> "дней подряд"
    }
}

/** Значок достижения: цветной, если получено, иначе серый с прогрессом. */
@Composable
fun AchievementBadge(a: Achievement, stats: PlayerStats, modifier: Modifier = Modifier) {
    val unlocked = a.unlocked(stats)
    Column(modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    if (unlocked) Brush.linearGradient(listOf(Gold, Flame))
                    else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant))
                )
                .border(2.dp, if (unlocked) Gold else MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(a.icon, fontSize = 28.sp, color = if (unlocked) Color.White else MaterialTheme.colorScheme.outline,
                modifier = Modifier.then(if (unlocked) Modifier else Modifier.scale(0.85f)))
        }
        Text(a.title, style = MaterialTheme.typography.labelMedium, maxLines = 2, modifier = Modifier.padding(top = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (!unlocked) {
            Text("${a.current(stats)}/${a.target}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

/** Конфетти при завершении урока. */
@Composable
fun Confetti(modifier: Modifier = Modifier, count: Int = 80) {
    val colors = listOf(Gold, Flame, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, Color(0xFFE84A8A))
    val particles = remember {
        List(count) {
            Particle(
                x = Random.nextFloat(),
                speed = 0.5f + Random.nextFloat(),
                angle = Random.nextFloat() * 360f,
                spin = (Random.nextFloat() - 0.5f) * 720f,
                drift = (Random.nextFloat() - 0.5f) * 0.3f,
                color = colors[it % colors.size],
                size = 6f + Random.nextFloat() * 8f,
            )
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(2600, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        particles.forEach { p ->
            val y = -20f + (size.height + 40f) * (t * p.speed).coerceAtMost(1.2f)
            val x = size.width * (p.x + p.drift * sin(t * 6f + p.angle))
            rotate(p.angle + p.spin * t, Offset(x, y)) {
                drawRect(p.color.copy(alpha = 1f - t * 0.6f), Offset(x - p.size / 2, y - p.size / 4), Size(p.size, p.size / 2))
            }
        }
    }
}

private data class Particle(val x: Float, val speed: Float, val angle: Float, val spin: Float, val drift: Float, val color: Color, val size: Float)

/** Простой столбчатый график (XP по дням и т.п.). */
@Composable
fun MiniBars(values: IntArray, labels: List<String>, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary, highlightLast: Boolean = true) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            values.forEach { Text("$it", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        val dim = color.copy(alpha = 0.45f)
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val w = size.width / values.size
            values.forEachIndexed { i, v ->
                val h = (size.height * v / max).coerceAtLeast(4f)
                drawRoundRect(
                    color = if (highlightLast && i == values.lastIndex) color else dim,
                    topLeft = Offset(i * w + w * 0.18f, size.height - h),
                    size = Size(w * 0.64f, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
}

@Suppress("unused")
private fun polar(c: Offset, r: Float, deg: Float) = Offset(c.x + r * cos(Math.toRadians(deg.toDouble())).toFloat(), c.y + r * sin(Math.toRadians(deg.toDouble())).toFloat())
