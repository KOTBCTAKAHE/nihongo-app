package com.nihongo.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import com.nihongo.app.data.tts.Speaker
import com.nihongo.app.domain.model.Furigana
import com.nihongo.app.ui.theme.JpText

val LocalShowFurigana = compositionLocalOf { true }
val LocalTts = staticCompositionLocalOf<Speaker?> { null }
val LocalSfx = staticCompositionLocalOf<com.nihongo.app.data.tts.SfxPlayer?> { null }

/**
 * Японский текст с фуриганой над кандзи. Разметка: «{漢字|かんじ}を書く».
 * При выключенной фуригане (настройка) выводится обычный текст.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FuriganaText(
    markup: String,
    modifier: Modifier = Modifier,
    style: TextStyle = JpText.body(),
    color: Color = Color.Unspecified,
    center: Boolean = false,
    showFurigana: Boolean = LocalShowFurigana.current,
) {
    val segments = Furigana.parse(markup)
    if (!showFurigana || segments.none { it.ruby != null }) {
        Text(
            Furigana.plain(markup),
            modifier = modifier,
            style = style,
            color = color,
            textAlign = if (center) TextAlign.Center else null,
        )
        return
    }
    val fontSize: TextUnit = style.fontSize
    val rubyStyle = style.copy(
        fontSize = if (fontSize.isSpecified) fontSize * 0.5f else style.fontSize,
        lineHeight = if (fontSize.isSpecified) fontSize * 0.62f else style.lineHeight,
    )
    val baseStyle = style.copy(lineHeight = if (fontSize.isSpecified) fontSize * 1.25f else style.lineHeight)
    val lines = splitLines(segments)
    Column(modifier, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        lines.forEach { line ->
            FlowRow(horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start) {
                line.forEach { seg ->
                    if (seg.ruby != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(seg.ruby, style = rubyStyle, color = MaterialTheme.colorScheme.secondary, maxLines = 1)
                            Text(seg.base, style = baseStyle, color = color, maxLines = 1)
                        }
                    } else {
                        // Простой текст разбиваем на символы, чтобы строка переносилась.
                        seg.base.forEach { ch ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(" ", style = rubyStyle, maxLines = 1)
                                Text(ch.toString(), style = baseStyle, color = color, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun splitLines(segments: List<Furigana.Segment>): List<List<Furigana.Segment>> {
    val lines = mutableListOf(mutableListOf<Furigana.Segment>())
    for (s in segments) {
        if (s.ruby == null && '\n' in s.base) {
            val parts = s.base.split('\n')
            parts.forEachIndexed { i, p ->
                if (i > 0) lines += mutableListOf<Furigana.Segment>()
                if (p.isNotEmpty()) lines.last() += Furigana.Segment(p, null)
            }
        } else {
            lines.last() += s
        }
    }
    return lines
}

/** Кнопка «прослушать» (TTS ja-JP). */
@Composable
fun SpeakButton(text: String, modifier: Modifier = Modifier, slow: Boolean = false, size: androidx.compose.ui.unit.Dp = 44.dp) {
    val tts = LocalTts.current
    val face = if (slow) com.nihongo.app.ui.theme.Palette.Purple else com.nihongo.app.ui.theme.Palette.Sky
    val edge = if (slow) com.nihongo.app.ui.theme.Palette.PurpleDark else com.nihongo.app.ui.theme.Palette.SkyDark
    androidx.compose.foundation.layout.Box(
        modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.3f))
            .background(edge)
            .clickable { tts?.speak(text, slow) },
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .height(size - size * 0.1f)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.3f))
                .background(face),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (slow) "🐢" else "🔊", fontSize = (size.value * 0.45f).sp)
        }
    }
}
