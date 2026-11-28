package com.nihongo.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nihongo.app.R
import com.nihongo.app.domain.model.ThemeMode

// Палитра: «ай-иро» (японский индиго) + киноварь.
private val Indigo = Color(0xFF1F3A5F)
private val IndigoLight = Color(0xFFA9C7F0)
private val Vermilion = Color(0xFFD9480F)
private val VermilionLight = Color(0xFFFFB59A)
private val Paper = Color(0xFFFBF7F2)
private val Ink = Color(0xFF1B1C1F)
private val Matcha = Color(0xFF5B7F3A)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4E3FF),
    onPrimaryContainer = Color(0xFF001C3A),
    secondary = Vermilion,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBCF),
    onSecondaryContainer = Color(0xFF3A0B00),
    tertiary = Matcha,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCEBC8),
    onTertiaryContainer = Color(0xFF162B05),
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFECE6DF),
    onSurfaceVariant = Color(0xFF4A4640),
    surfaceContainer = Color(0xFFF3EEE7),
    surfaceContainerHigh = Color(0xFFEDE8E1),
    surfaceContainerLow = Color(0xFFF7F2EC),
    outline = Color(0xFF7C766E),
)

private val DarkColors = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF00315E),
    primaryContainer = Color(0xFF2C4A72),
    onPrimaryContainer = Color(0xFFD4E3FF),
    secondary = VermilionLight,
    onSecondary = Color(0xFF5E1700),
    secondaryContainer = Color(0xFF842400),
    onSecondaryContainer = Color(0xFFFFDBCF),
    tertiary = Color(0xFFB4D19A),
    onTertiary = Color(0xFF213610),
    tertiaryContainer = Color(0xFF3A5424),
    onTertiaryContainer = Color(0xFFDCEBC8),
    background = Color(0xFF15171C),
    onBackground = Color(0xFFE4E2E6),
    surface = Color(0xFF15171C),
    onSurface = Color(0xFFE4E2E6),
    surfaceVariant = Color(0xFF2E3036),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainer = Color(0xFF1E2026),
    surfaceContainerHigh = Color(0xFF282A30),
    surfaceContainerLow = Color(0xFF1A1C21),
    outline = Color(0xFF8F9099),
)

val NotoSansJp = FontFamily(
    Font(R.font.noto_sans_jp_regular, FontWeight.Normal),
    Font(R.font.noto_sans_jp_bold, FontWeight.Bold),
)

/** Масштаб японского текста из настроек. */
val LocalJapaneseScale = staticCompositionLocalOf { 1.15f }

/** Стили для японского текста: всегда Noto Sans JP, размер учитывает масштаб. */
object JpText {
    @Composable fun display() = jp(56, FontWeight.Normal)
    @Composable fun headline() = jp(32, FontWeight.Normal)
    @Composable fun title() = jp(22, FontWeight.Normal)
    @Composable fun body() = jp(18, FontWeight.Normal)
    @Composable fun small() = jp(14, FontWeight.Normal)

    @Composable
    private fun jp(size: Int, weight: FontWeight): TextStyle {
        val scale = LocalJapaneseScale.current
        return TextStyle(fontFamily = NotoSansJp, fontWeight = weight, fontSize = (size * scale).sp, lineHeight = (size * scale * 1.4f).sp)
    }
}

private val AppTypography = Typography()

@Composable
fun NihongoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    japaneseScale: Float = 1.15f,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalJapaneseScale provides japaneseScale) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            content = content,
        )
    }
}
