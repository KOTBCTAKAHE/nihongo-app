package com.nihongo.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nihongo.app.ui.theme.JpText
import com.nihongo.app.util.RomajiConverter

/** Ввод японского ответа: ромадзи с автоконвертацией или встроенная кана-клавиатура. */
@Composable
fun JapaneseInput(
    value: String,
    onValueChange: (String) -> Unit,
    katakana: Boolean,
    enabled: Boolean,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var kanaMode by rememberSaveable { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !kanaMode,
                onClick = { kanaMode = false; onValueChange("") },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("Ромадзи → кана") }
            SegmentedButton(
                selected = kanaMode,
                onClick = { kanaMode = true; onValueChange("") },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("Кана-клавиатура") }
        }
        if (!kanaMode) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("например: neko") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                    autoCorrectEnabled = false,
                    capitalization = KeyboardCapitalization.None,
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            )
            val preview = if (value.any { it in 'a'..'z' || it in 'A'..'Z' }) {
                val h = RomajiConverter.toHiragana(value, finalN = false)
                if (katakana) RomajiConverter.hiraganaToKatakana(h) else h
            } else value
            Text("→ $preview", style = JpText.title(), color = MaterialTheme.colorScheme.secondary)
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(value.ifEmpty { " " }, style = JpText.title())
            }
            if (enabled) {
                KanaKeyboard(
                    katakana = katakana,
                    onKey = { onValueChange(value + it) },
                    onModify = { onValueChange(KanaModifier.apply(value, it)) },
                    onBackspace = { onValueChange(value.dropLast(1)) },
                )
            }
        }
    }
}

enum class KanaMod { DAKUTEN, HANDAKUTEN, SMALL }

object KanaModifier {
    private const val PLAIN = "かきくけこさしすせそたちつてとはひふへほう"
    private const val VOICED = "がぎぐげござじずぜぞだぢづでどばびぶべぼゔ"
    private const val H_PLAIN = "はひふへほ"
    private const val H_SEMI = "ぱぴぷぺぽ"
    private const val BIG = "あいうえおやゆよつわ"
    private const val SMALL = "ぁぃぅぇぉゃゅょっゎ"

    /** Применяет модификатор к последнему знаку (циклически: か→が→か, は→ば→ぱ). */
    fun apply(text: String, mod: KanaMod): String {
        if (text.isEmpty()) return text
        val last = text.last()
        val isKata = last in 'ァ'..'ヶ'
        val h = if (isKata) last - 0x60 else last
        val changed: Char = when (mod) {
            KanaMod.DAKUTEN -> swap(h, PLAIN, VOICED) ?: (H_SEMI.indexOf(h).takeIf { it >= 0 }?.let { VOICED[PLAIN.indexOf(H_PLAIN[it])] }) ?: h
            KanaMod.HANDAKUTEN -> swap(h, H_PLAIN, H_SEMI)
                ?: (VOICED.indexOf(h).takeIf { it >= 0 }?.let { PLAIN[it] }?.let { swap(it, H_PLAIN, H_SEMI) }) ?: h
            KanaMod.SMALL -> swap(h, BIG, SMALL) ?: h
        }
        val out = if (isKata) changed + 0x60 else changed
        return text.dropLast(1) + out
    }

    private fun swap(c: Char, a: String, b: String): Char? {
        val i = a.indexOf(c)
        if (i >= 0) return b[i]
        val j = b.indexOf(c)
        if (j >= 0) return a[j]
        return null
    }
}

private val KEY_COLUMNS = listOf("あいうえお", "かきくけこ", "さしすせそ", "たちつてと", "なにぬねの",
    "はひふへほ", "まみむめも", "や ゆ よ", "らりるれろ", "わを ん ")

@Composable
fun KanaKeyboard(
    katakana: Boolean,
    onKey: (String) -> Unit,
    onModify: (KanaMod) -> Unit,
    onBackspace: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in 0 until 5) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (col in KEY_COLUMNS) {
                    val ch = col[row]
                    val label = if (katakana) RomajiConverter.hiraganaToKatakana(ch.toString()) else ch.toString()
                    Key(label, enabled = ch != ' ', modifier = Modifier.weight(1f)) { onKey(label) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Key("゛", modifier = Modifier.weight(1f)) { onModify(KanaMod.DAKUTEN) }
            Key("゜", modifier = Modifier.weight(1f)) { onModify(KanaMod.HANDAKUTEN) }
            Key("小", modifier = Modifier.weight(1f)) { onModify(KanaMod.SMALL) }
            Key("ー", modifier = Modifier.weight(1f)) { onKey("ー") }
            Key("⌫", modifier = Modifier.weight(1f)) { onBackspace() }
        }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .aspectRatio(if (label.length > 1) 1.6f else 1f)
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (enabled) Text(label, style = JpText.small())
    }
}
