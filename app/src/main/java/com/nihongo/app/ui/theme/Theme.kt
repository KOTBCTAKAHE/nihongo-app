package com.nihongo.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongo.app.R
import com.nihongo.app.domain.model.ThemeMode

// Игровая палитра: сочные, дружелюбные цвета.
object Palette {
    val Green = Color(0xFF2EBD59)
    val GreenDark = Color(0xFF1E9A45)
    val Orange = Color(0xFFFF9600)
    val OrangeDark = Color(0xFFD97E00)
    val Sky = Color(0xFF1CB0F6)
    val SkyDark = Color(0xFF1592CF)
    val Purple = Color(0xFFA46BF5)
    val PurpleDark = Color(0xFF8250D6)
    val Red = Color(0xFFFF4B4B)
    val RedDark = Color(0xFFD93636)
    val Gold = Color(0xFFFFC800)
    val GoldDark = Color(0xFFE0A800)
    val Pink = Color(0xFFFF6FA8)
}

private val LightColors = lightColorScheme(
    primary = Palette.Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F7E2),
    onPrimaryContainer = Color(0xFF0C3B1B),
    secondary = Palette.Orange,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEBCC),
    onSecondaryContainer = Color(0xFF4A2B00),
    tertiary = Palette.Sky,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6F1FF),
    onTertiaryContainer = Color(0xFF003550),
    error = Palette.Red,
    onError = Color.White,
    errorContainer = Color(0xFFFFE1E1),
    onErrorContainer = Color(0xFF5C0000),
    background = Color(0xFFFFFCF5),
    onBackground = Color(0xFF3C3C3C),
    surface = Color(0xFFFFFCF5),
    onSurface = Color(0xFF3C3C3C),
    surfaceVariant = Color(0xFFEFEAE0),
    onSurfaceVariant = Color(0xFF6F6A62),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF6F2EA),
    surfaceContainerHighest = Color(0xFFEFEAE0),
    outline = Color(0xFFB5AFA5),
    outlineVariant = Color(0xFFE7E1D6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF58D68D),
    onPrimary = Color(0xFF00391A),
    primaryContainer = Color(0xFF1D4D30),
    onPrimaryContainer = Color(0xFFD9F7E2),
    secondary = Color(0xFFFFB13D),
    onSecondary = Color(0xFF452B00),
    secondaryContainer = Color(0xFF5A3A00),
    onSecondaryContainer = Color(0xFFFFEBCC),
    tertiary = Color(0xFF5CC8FF),
    onTertiary = Color(0xFF00344E),
    tertiaryContainer = Color(0xFF0B4A6B),
    onTertiaryContainer = Color(0xFFD6F1FF),
    error = Color(0xFFFF7A7A),
    onError = Color(0xFF5C0000),
    errorContainer = Color(0xFF7A1F1F),
    onErrorContainer = Color(0xFFFFE1E1),
    background = Color(0xFF131F24),
    onBackground = Color(0xFFEAF1F4),
    surface = Color(0xFF131F24),
    onSurface = Color(0xFFEAF1F4),
    surfaceVariant = Color(0xFF263840),
    onSurfaceVariant = Color(0xFFB4C3CA),
    surfaceContainerLowest = Color(0xFF0F191D),
    surfaceContainerLow = Color(0xFF18272D),
    surfaceContainer = Color(0xFF1B2B32),
    surfaceContainerHigh = Color(0xFF22343C),
    surfaceContainerHighest = Color(0xFF2A3F48),
    outline = Color(0xFF5B707A),
    outlineVariant = Color(0xFF34474F),
)

/** Японский: округлый M PLUS Rounded 1c. */
val JpFamily = FontFamily(
    Font(R.font.jp_rounded_regular, FontWeight.Normal),
    Font(R.font.jp_rounded_bold, FontWeight.Bold),
)

/** Старое имя оставлено для совместимости. */
val NotoSansJp = JpFamily

/** Интерфейс: округлый Nunito (с кириллицей). */
val UiFamily = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_bold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Medium),
    Font(R.font.nunito_black, FontWeight.ExtraBold),
    Font(R.font.nunito_black, FontWeight.Black),
)

/** Масштаб японского текста из настроек. */
val LocalJapaneseScale = staticCompositionLocalOf { 1.15f }

/** Стили для японского текста: всегда M PLUS Rounded, размер учитывает масштаб. */
object JpText {
    @Composable fun display() = jp(56, FontWeight.Bold)
    @Composable fun headline() = jp(32, FontWeight.Bold)
    @Composable fun title() = jp(22, FontWeight.Normal)
    @Composable fun body() = jp(18, FontWeight.Normal)
    @Composable fun small() = jp(14, FontWeight.Normal)

    @Composable
    private fun jp(size: Int, weight: FontWeight): TextStyle {
        val scale = LocalJapaneseScale.current
        return TextStyle(fontFamily = JpFamily, fontWeight = weight, fontSize = (size * scale).sp, lineHeight = (size * scale * 1.4f).sp)
    }
}

private val AppTypography: Typography = Typography().let { t ->
    fun TextStyle.ui(w: FontWeight) = copy(fontFamily = UiFamily, fontWeight = w)
    t.copy(
        displayLarge = t.displayLarge.ui(FontWeight.Black),
        displayMedium = t.displayMedium.ui(FontWeight.Black),
        displaySmall = t.displaySmall.ui(FontWeight.Black),
        headlineLarge = t.headlineLarge.ui(FontWeight.ExtraBold),
        headlineMedium = t.headlineMedium.ui(FontWeight.ExtraBold),
        headlineSmall = t.headlineSmall.ui(FontWeight.ExtraBold),
        titleLarge = t.titleLarge.ui(FontWeight.ExtraBold),
        titleMedium = t.titleMedium.ui(FontWeight.Bold),
        titleSmall = t.titleSmall.ui(FontWeight.Bold),
        bodyLarge = t.bodyLarge.ui(FontWeight.Normal),
        bodyMedium = t.bodyMedium.ui(FontWeight.Normal),
        bodySmall = t.bodySmall.ui(FontWeight.Normal),
        labelLarge = t.labelLarge.ui(FontWeight.Bold),
        labelMedium = t.labelMedium.ui(FontWeight.Bold),
        labelSmall = t.labelSmall.ui(FontWeight.Bold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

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
            shapes = AppShapes,
            content = content,
        )
    }
}
