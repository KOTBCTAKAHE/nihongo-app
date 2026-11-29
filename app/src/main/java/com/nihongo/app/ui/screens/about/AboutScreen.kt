package com.nihongo.app.ui.screens.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nihongo.app.BuildConfig
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard

private data class Source(val name: String, val author: String, val license: String, val url: String, val usage: String)

private val sources = listOf(
    Source(
        name = "JMdict",
        author = "Electronic Dictionary Research and Development Group (EDRDG)",
        license = "Creative Commons Attribution-ShareAlike 4.0",
        url = "https://www.edrdg.org/jmdict/j_jmdict.html",
        usage = "Чтения и базовые значения слов (русские переводы адаптированы).",
    ),
    Source(
        name = "KANJIDIC2",
        author = "Electronic Dictionary Research and Development Group (EDRDG)",
        license = "Creative Commons Attribution-ShareAlike 4.0",
        url = "https://www.edrdg.org/wiki/index.php/KANJIDIC_Project",
        usage = "Онъёми, кунъёми и количество черт кандзи.",
    ),
    Source(
        name = "KanjiVG",
        author = "Ulrich Apel и участники проекта KanjiVG",
        license = "Creative Commons Attribution-ShareAlike 3.0",
        url = "https://kanjivg.tagaini.net",
        usage = "Контуры и порядок черт каны и кандзи для упражнений на написание.",
    ),
    Source(
        name = "Списки слов JLPT",
        author = "Jonathan Waller (tanos.co.uk); open-anki-jlpt-decks (Jamie Sinclair)",
        license = "CC BY 4.0 / MIT; значения — JMdict (CC BY-SA 4.0)",
        url = "https://github.com/jamsinclair/open-anki-jlpt-decks",
        usage = "Состав словаря уровней N5 и N4 и чтения слов.",
    ),
    Source(
        name = "kanji-data",
        author = "David Luz Gouveia",
        license = "MIT; данные KANJIDIC2 — CC BY-SA 4.0",
        url = "https://github.com/davidluzgouveia/kanji-data",
        usage = "Распределение кандзи по уровням JLPT, чтения и число черт.",
    ),
    Source(
        name = "VOICEVOX:春日部つむぎ",
        author = "VOICEVOX (Hiroshiba) · голос © 春日部つむぎ",
        license = "Бесплатно с указанием «VOICEVOX:春日部つむぎ»; VOICEVOX CORE — MIT",
        url = "https://voicevox.hiroshiba.jp",
        usage = "Озвучка всех знаков, слов, примеров и текстов (записи сгенерированы заранее, работает офлайн).",
    ),
    Source(
        name = "Kokoro-82M (голос jf_alpha)",
        author = "hexgrad; ONNX-версия — thewh1teagle/kokoro-onnx; G2P — misaki",
        license = "Apache License 2.0",
        url = "https://github.com/hexgrad/kokoro",
        usage = "Запасной нейросетевой движок озвучки в инструментах сборки.",
    ),
    Source(
        name = "Голос HTS «Mei» и Open JTalk",
        author = "Nagoya Institute of Technology, MMDAgent Project Team",
        license = "Голос — CC BY 3.0; Open JTalk — Modified BSD",
        url = "https://open-jtalk.sourceforge.net",
        usage = "Запасной синтез и разбор японского текста для озвучки.",
    ),
    Source(
        name = "Noto Sans JP",
        author = "Google, Adobe",
        license = "SIL Open Font License 1.1",
        url = "https://fonts.google.com/noto/specimen/Noto+Sans+JP",
        usage = "Шрифт для японского текста (подмножество: кана и кандзи JIS X 0208).",
    ),
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    NihongoScaffold(title = "Об источниках", onBack = onBack) { modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Нихонго ${BuildConfig.VERSION_NAME}. Приложение работает полностью офлайн. Голос: VOICEVOX:春日部つむぎ. " +
                    "Объяснения грамматики и русские переводы написаны для этого приложения.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Производные данные из JMdict, KANJIDIC2 и KanjiVG распространяются на тех же условиях (ShareAlike).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            sources.forEach { s ->
                SectionCard {
                    Text(s.name, style = MaterialTheme.typography.titleMedium)
                    Text(s.author, style = MaterialTheme.typography.bodyMedium)
                    Text("Лицензия: ${s.license}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text(s.usage, style = MaterialTheme.typography.bodySmall)
                    Text(s.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}
