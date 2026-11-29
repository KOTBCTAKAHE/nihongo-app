package com.nihongo.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nihongo.app.ui.components.LocalTts
import com.nihongo.app.ui.theme.JpText

private data class Page(val big: String, val title: String, val text: String)

private val pages = listOf(
    Page("日本語", "Японский с нуля до N4", "Хирагана → катакана → JLPT N5 → JLPT N4. Всё офлайн, всё на русском. Уроки открываются по порядку — просто идите по пути."),
    Page("学", "Короткие уроки", "Каждый урок — 5–10 новых элементов: сначала объяснение и озвучка, потом упражнения: выбор ответа, ввод, аудирование, письмо пальцем."),
    Page("🧠", "Умные повторения", "Приложение запоминает, что вы знаете хуже, и напоминает это вовремя. Заходите каждый день хотя бы на 5 минут."),
    Page("🔥", "Опыт, уровни и серии", "Получайте XP, повышайте звание от 初心者 до 将軍, держите серию дней и собирайте достижения."),
)

@Composable
fun OnboardingScreen(onFinish: (goalMinutes: Int) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var goal by rememberSaveable { mutableIntStateOf(10) }
    val tts = LocalTts.current
    val last = page == pages.size

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (!last) TextButton(onClick = { page = pages.size }) { Text("Пропустить") }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            AnimatedContent(page, label = "page") { p ->
                if (p < pages.size) {
                    val pg = pages[p]
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (p == 0) {
                            com.nihongo.app.ui.components.Mascot(com.nihongo.app.ui.components.Mood.CHEER, size = 150.dp)
                            Text("Привет! Я Онигири-кун 🍙", style = MaterialTheme.typography.titleMedium)
                        } else {
                            Box(
                                Modifier.size(160.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer))),
                                contentAlignment = Alignment.Center,
                            ) { Text(pg.big, style = JpText.headline(), fontSize = if (pg.big.length > 2) 40.sp else 64.sp) }
                        }
                        Text(pg.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(pg.text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                        if (p == 0) TextButton(onClick = { tts?.speak("にほんご") }) { Text("▶ Послушать: «нихонго»") }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("🎯", fontSize = 64.sp)
                        Text("Сколько минут в день?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Цель можно поменять в настройках.", style = MaterialTheme.typography.bodyMedium)
                        listOf(5 to "Легко", 10 to "Нормально", 15 to "Серьёзно", 20 to "Интенсивно").forEach { (m, label) ->
                            FilterChip(
                                selected = goal == m,
                                onClick = { goal = m },
                                label = { Text("$m мин · $label", style = MaterialTheme.typography.titleMedium) },
                                modifier = Modifier.fillMaxWidth(0.8f).height(52.dp),
                            )
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 16.dp)) {
            repeat(pages.size + 1) { i ->
                Box(
                    Modifier.size(if (i == page) 24.dp else 8.dp, 8.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        com.nihongo.app.ui.components.GameButton(
            if (last) "Начать учиться!" else "Далее",
            onClick = { if (!last) page++ else onFinish(goal) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
