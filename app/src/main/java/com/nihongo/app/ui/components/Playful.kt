package com.nihongo.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nihongo.app.ui.theme.Palette

/** Цветовая пара для «объёмных» кнопок: лицевая сторона и нижняя грань. */
data class GameColors(val face: Color, val edge: Color, val content: Color = Color.White)

object GameColorSets {
    val Green = GameColors(Palette.Green, Palette.GreenDark)
    val Orange = GameColors(Palette.Orange, Palette.OrangeDark)
    val Sky = GameColors(Palette.Sky, Palette.SkyDark)
    val Purple = GameColors(Palette.Purple, Palette.PurpleDark)
    val Red = GameColors(Palette.Red, Palette.RedDark)
    val Gold = GameColors(Palette.Gold, Palette.GoldDark, Color(0xFF4A3500))
}

/**
 * «Объёмная» игровая кнопка: при нажатии проседает на толщину нижней грани.
 */
@Composable
fun GameButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: GameColors = GameColorSets.Green,
    enabled: Boolean = true,
    depth: Dp = 5.dp,
    leading: (@Composable RowScope.() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift by animateDpAsState(if (pressed && enabled) depth else 0.dp, tween(60), label = "press")
    val disabledFace = MaterialTheme.colorScheme.surfaceVariant
    val disabledEdge = MaterialTheme.colorScheme.outlineVariant
    val face = if (enabled) colors.face else disabledFace
    val edge = if (enabled) colors.edge else disabledEdge
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .heightIn(min = 54.dp)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
    ) {
        Box(Modifier.matchParentSize().padding(top = depth).clip(shape).background(edge))
        Row(
            Modifier
                .fillMaxWidth()
                .offset(y = shift)
                .padding(bottom = depth)
                .clip(shape)
                .background(face)
                .heightIn(min = 50.dp - 0.dp)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke(this)
            Text(
                text.uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) colors.content else MaterialTheme.colorScheme.outline,
            )
        }
    }
}

enum class OptionState { IDLE, SELECTED, CORRECT, WRONG, DIMMED }

/** Карточка-вариант ответа с толстой нижней рамкой. */
@Composable
fun GameOption(
    state: OptionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift by animateDpAsState(if (pressed) 3.dp else 0.dp, tween(60), label = "opt")
    val (border, bg) = when (state) {
        OptionState.IDLE, OptionState.DIMMED -> MaterialTheme.colorScheme.outlineVariant to MaterialTheme.colorScheme.surfaceContainer
        OptionState.SELECTED -> Palette.Sky to MaterialTheme.colorScheme.tertiaryContainer
        OptionState.CORRECT -> Palette.Green to MaterialTheme.colorScheme.primaryContainer
        OptionState.WRONG -> Palette.Red to MaterialTheme.colorScheme.errorContainer
    }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .heightIn(min = 60.dp)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Box(Modifier.matchParentSize().padding(top = 4.dp).clip(shape).background(border))
        Box(
            Modifier
                .fillMaxWidth()
                .offset(y = shift)
                .padding(bottom = 4.dp)
                .clip(shape)
                .background(bg)
                .border(2.dp, border, shape)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

enum class Mood { HAPPY, CHEER, SAD, THINK }

/** Текущий наряд маскота (задаётся на уровне приложения). */
val LocalOutfit = androidx.compose.runtime.compositionLocalOf { com.nihongo.app.domain.game.Outfit.NONE }

/**
 * Маскот «Онигири-кун»: рисовый шарик с нори. Покачивается и меняет эмоцию.
 */
@Composable
fun Mascot(
    mood: Mood = Mood.HAPPY,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    outfit: com.nihongo.app.domain.game.Outfit = LocalOutfit.current,
) {
    Box(modifier.size(size), contentAlignment = Alignment.TopCenter) {
        MascotBody(mood, size, outfit)
        val emoji = when (outfit) {
            com.nihongo.app.domain.game.Outfit.STRAW_HAT -> "👒"
            com.nihongo.app.domain.game.Outfit.CROWN -> "👑"
            com.nihongo.app.domain.game.Outfit.HEADPHONES -> "🎧"
            com.nihongo.app.domain.game.Outfit.SAKURA -> "🌸"
            else -> null
        }
        if (emoji != null) {
            val fs = (size.value * if (outfit == com.nihongo.app.domain.game.Outfit.SAKURA) 0.22f else 0.42f)
            Text(
                emoji,
                fontSize = androidx.compose.ui.unit.TextUnit(fs, androidx.compose.ui.unit.TextUnitType.Sp),
                modifier = Modifier.offset(
                    x = if (outfit == com.nihongo.app.domain.game.Outfit.SAKURA) size * 0.22f else 0.dp,
                    y = if (outfit == com.nihongo.app.domain.game.Outfit.SAKURA) size * 0.12f else -size * 0.16f,
                ),
            )
        }
    }
}

@Composable
private fun MascotBody(mood: Mood, size: Dp, outfit: com.nihongo.app.domain.game.Outfit) {
    val modifier = Modifier
    val t = rememberInfiniteTransition(label = "mascot")
    val bounce by t.animateFloat(
        0f, if (mood == Mood.CHEER) -10f else -4f,
        infiniteRepeatable(tween(if (mood == Mood.CHEER) 380 else 900), RepeatMode.Reverse), label = "b",
    )
    val blink by t.animateFloat(1f, 0.1f, infiniteRepeatable(tween(160, delayMillis = 2600), RepeatMode.Reverse), label = "e")
    val rice = Color(0xFFFFFFFF)
    val outline = Color(0xFF3C3C3C)
    val nori = Color(0xFF1F3B2D)
    val blush = Palette.Pink.copy(alpha = 0.55f)
    Canvas(modifier.size(size).offset(y = bounce.dp)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.035f
        // Тело — скруглённый треугольник
        val body = Path().apply {
            moveTo(w * 0.5f, h * 0.06f)
            cubicTo(w * 0.62f, h * 0.06f, w * 0.95f, h * 0.62f, w * 0.95f, h * 0.78f)
            cubicTo(w * 0.95f, h * 0.92f, w * 0.85f, h * 0.95f, w * 0.5f, h * 0.95f)
            cubicTo(w * 0.15f, h * 0.95f, w * 0.05f, h * 0.92f, w * 0.05f, h * 0.78f)
            cubicTo(w * 0.05f, h * 0.62f, w * 0.38f, h * 0.06f, w * 0.5f, h * 0.06f)
            close()
        }
        drawPath(body, rice)
        drawPath(body, outline, style = Stroke(stroke))
        // Нори
        drawRoundRect(nori, Offset(w * 0.33f, h * 0.68f), Size(w * 0.34f, h * 0.27f), androidx.compose.ui.geometry.CornerRadius(w * 0.03f))
        // Щёчки
        drawCircle(blush, w * 0.07f, Offset(w * 0.24f, h * 0.6f))
        drawCircle(blush, w * 0.07f, Offset(w * 0.76f, h * 0.6f))
        // Глаза
        val eyeY = h * 0.5f
        val eyeH = w * 0.075f * (if (mood == Mood.CHEER) 1f else blink)
        if (mood == Mood.CHEER) {
            // счастливые глаза-дуги ^ ^
            for (x in listOf(0.36f, 0.64f)) {
                val p = Path().apply {
                    moveTo(w * (x - 0.06f), eyeY + w * 0.02f)
                    quadraticTo(w * x, eyeY - w * 0.07f, w * (x + 0.06f), eyeY + w * 0.02f)
                }
                drawPath(p, outline, style = Stroke(stroke * 1.2f, cap = StrokeCap.Round))
            }
        } else {
            for (x in listOf(0.36f, 0.64f)) {
                drawOval(outline, Offset(w * x - w * 0.04f, eyeY - eyeH), Size(w * 0.08f, eyeH * 2))
                drawCircle(Color.White, w * 0.015f, Offset(w * x + w * 0.012f, eyeY - eyeH * 0.4f))
            }
        }
        // Рот
        val mouthY = h * 0.6f
        when (mood) {
            Mood.HAPPY -> drawArc(outline, 20f, 140f, false, Offset(w * 0.43f, mouthY - w * 0.05f), Size(w * 0.14f, w * 0.1f), style = Stroke(stroke, cap = StrokeCap.Round))
            Mood.CHEER -> drawArc(Palette.Red, 0f, 180f, true, Offset(w * 0.42f, mouthY - w * 0.05f), Size(w * 0.16f, w * 0.14f))
            Mood.SAD -> {
                drawArc(outline, 200f, 140f, false, Offset(w * 0.43f, mouthY), Size(w * 0.14f, w * 0.1f), style = Stroke(stroke, cap = StrokeCap.Round))
                drawOval(Palette.Sky, Offset(w * 0.66f, eyeY + w * 0.05f), Size(w * 0.04f, w * 0.07f))
            }
            Mood.THINK -> drawCircle(outline, w * 0.03f, Offset(w * 0.5f, mouthY + w * 0.01f), style = Stroke(stroke))
        }
        // Наряды, нарисованные вектором
        when (outfit) {
            com.nihongo.app.domain.game.Outfit.HACHIMAKI -> {
                drawLine(Color.White, Offset(w * 0.2f, h * 0.36f), Offset(w * 0.8f, h * 0.36f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
                drawLine(outline, Offset(w * 0.2f, h * 0.32f), Offset(w * 0.8f, h * 0.32f), strokeWidth = stroke * 0.6f)
                drawLine(outline, Offset(w * 0.2f, h * 0.40f), Offset(w * 0.8f, h * 0.40f), strokeWidth = stroke * 0.6f)
                drawCircle(Palette.Red, w * 0.035f, Offset(w * 0.5f, h * 0.36f))
                drawLine(Color.White, Offset(w * 0.8f, h * 0.36f), Offset(w * 0.95f, h * 0.30f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.8f, h * 0.36f), Offset(w * 0.97f, h * 0.42f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
            }
            com.nihongo.app.domain.game.Outfit.GLASSES -> {
                for (x in listOf(0.36f, 0.64f)) drawCircle(outline, w * 0.085f, Offset(w * x, eyeY), style = Stroke(stroke))
                drawLine(outline, Offset(w * 0.445f, eyeY), Offset(w * 0.555f, eyeY), strokeWidth = stroke)
            }
            com.nihongo.app.domain.game.Outfit.CAT_EARS -> {
                for (side in listOf(-1f, 1f)) {
                    val cx = w * (0.5f + side * 0.17f)
                    val ear = Path().apply {
                        moveTo(cx - w * 0.09f, h * 0.24f); lineTo(cx + side * w * 0.04f, h * 0.02f); lineTo(cx + w * 0.09f, h * 0.24f); close()
                    }
                    drawPath(ear, Color(0xFFFFB6C8)); drawPath(ear, outline, style = Stroke(stroke))
                }
            }
            com.nihongo.app.domain.game.Outfit.KABUTO -> {
                drawArc(Color(0xFF2B2B3A), 180f, 180f, true, Offset(w * 0.22f, h * 0.06f), Size(w * 0.56f, h * 0.4f))
                drawLine(Color(0xFF2B2B3A), Offset(w * 0.14f, h * 0.27f), Offset(w * 0.86f, h * 0.27f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
                val crest = Path().apply {
                    moveTo(w * 0.5f, h * 0.12f); quadraticTo(w * 0.3f, h * -0.02f, w * 0.22f, h * -0.06f)
                    moveTo(w * 0.5f, h * 0.12f); quadraticTo(w * 0.7f, h * -0.02f, w * 0.78f, h * -0.06f)
                }
                drawPath(crest, Palette.Gold, style = Stroke(w * 0.045f, cap = StrokeCap.Round))
                drawCircle(Palette.Gold, w * 0.04f, Offset(w * 0.5f, h * 0.15f))
            }
            else -> Unit
        }
        if (mood == Mood.CHEER) {
            drawCircle(Palette.Gold, w * 0.03f, Offset(w * 0.1f, h * 0.2f))
            drawCircle(Palette.Gold, w * 0.022f, Offset(w * 0.9f, h * 0.15f))
            drawCircle(Palette.Pink, w * 0.02f, Offset(w * 0.86f, h * 0.35f))
        }
    }
}

/** Маскот с репликой в «облачке». */
@Composable
fun MascotSays(text: String, mood: Mood = Mood.HAPPY, modifier: Modifier = Modifier, mascotSize: Dp = 72.dp) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Mascot(mood, size = mascotSize)
        Box(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** Полоса прогресса с «бликом» — как в играх. */
@Composable
fun GameProgress(fraction: Float, modifier: Modifier = Modifier, color: Color = Palette.Green, height: Dp = 16.dp) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = (size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(if (fraction > 0f) size.height else 0f)
        if (w > 0f) {
            drawRoundRect(color, size = Size(w, size.height), cornerRadius = r)
            drawRoundRect(
                lerp(color, Color.White, 0.45f),
                topLeft = Offset(size.height * 0.4f, size.height * 0.22f),
                size = Size((w - size.height * 0.8f).coerceAtLeast(0f), size.height * 0.22f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.11f),
            )
        }
    }
}
