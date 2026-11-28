package com.nihongo.app.ui.exercise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.nihongo.app.domain.exercise.AnswerChecker
import com.nihongo.app.domain.exercise.AssemblyExercise
import com.nihongo.app.domain.exercise.ChoiceExercise
import com.nihongo.app.domain.exercise.Exercise
import com.nihongo.app.domain.exercise.ExerciseKind
import com.nihongo.app.domain.exercise.InputExercise
import com.nihongo.app.domain.exercise.WritingExercise
import com.nihongo.app.ui.components.FuriganaText
import com.nihongo.app.ui.components.JapaneseInput
import com.nihongo.app.ui.components.LocalTts
import com.nihongo.app.ui.components.SpeakButton
import com.nihongo.app.ui.theme.JpText

/**
 * Показывает одно упражнение любого типа, проверяет ответ и выводит обратную связь.
 * [onContinue] вызывается после нажатия «Далее» с результатом (верно/неверно).
 * Вызывать внутри key(...), чтобы состояние сбрасывалось для каждого показа.
 */
@Composable
fun ExerciseHost(
    exercise: Exercise,
    showRomaji: Boolean,
    onContinue: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    instantFeedback: Boolean = true,
) {
    var result by remember { mutableStateOf<Boolean?>(null) }
    var feedback by remember { mutableStateOf("") }
    val tts = LocalTts.current
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(result) {
        result?.let { haptic.performHapticFeedback(if (it) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress) }
    }

    LaunchedEffect(Unit) {
        val audio = when (exercise) {
            is ChoiceExercise -> exercise.audio.takeIf { exercise.hidePrompt }
            else -> null
        }
        audio?.let { tts?.speak(it) }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(exercise.kind.titleRu, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            when (exercise) {
                is ChoiceExercise -> ChoiceBody(exercise, showRomaji, result) { idx ->
                    val ok = idx == exercise.correctIndex
                    result = ok
                    feedback = if (ok) "" else "Правильно: ${com.nihongo.app.domain.model.Furigana.plain(exercise.correctAnswer)}"
                    if (!exercise.hidePrompt) exercise.audio?.let { tts?.speak(it) }
                    if (!instantFeedback) onContinue(ok)
                }
                is InputExercise -> InputBody(exercise, result) { text ->
                    val ok = AnswerChecker.checkInput(text, exercise.accepted)
                    result = ok
                    feedback = if (ok) "Ответ: ${exercise.answer}" else "Правильно: ${exercise.answer}"
                    exercise.audio?.let { tts?.speak(it) }
                }
                is WritingExercise -> WritingBody(exercise, showRomaji) { mistakes ->
                    val ok = mistakes <= maxOf(1, exercise.strokes.size / 3)
                    result = ok
                    feedback = if (ok) "Ошибок: $mistakes" else "Ошибок: $mistakes — повторим позже"
                    tts?.speak(exercise.audio ?: exercise.character)
                }
                is AssemblyExercise -> AssemblyBody(exercise, result) { order ->
                    val ok = AnswerChecker.checkAssembly(order, exercise.chunks)
                    result = ok
                    feedback = "Правильно: " + com.nihongo.app.domain.model.Furigana.plain(exercise.chunks.joinToString(""))
                    tts?.speak(exercise.audio)
                }
            }
        }
        val r = result
        if (r != null && instantFeedback) {
            FeedbackBar(correct = r, text = feedback, onContinue = { onContinue(r) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceBody(ex: ChoiceExercise, showRomaji: Boolean, result: Boolean?, onPick: (Int) -> Unit) {
    var picked by remember { mutableStateOf<Int?>(null) }
    ex.passage?.let { passage ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Текст", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    SpeakButton(passage)
                }
                FuriganaText(passage, style = JpText.body())
            }
        }
    }
    if (ex.hidePrompt) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            ex.audio?.let {
                SpeakButton(it)
                SpeakButton(it, slow = true)
            }
        }
        Text(
            "Нажмите ▶, чтобы прослушать ещё раз (вторая кнопка — медленно).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        val big = ex.kind == ExerciseKind.KANA_READING || ex.kind == ExerciseKind.KANJI_MEANING
        val promptJapanese = ex.kind != ExerciseKind.REVERSE && ex.kind != ExerciseKind.COMPREHENSION
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (promptJapanese) {
                FuriganaText(ex.prompt, style = if (big) JpText.display() else JpText.headline(), center = true)
            } else {
                Text(ex.prompt, style = MaterialTheme.typography.headlineSmall)
            }
            val showHint = ex.hint != null && (ex.kind == ExerciseKind.FILL_BLANK || showRomaji || result != null)
            if (showHint) {
                Text(ex.hint!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ex.options.forEachIndexed { i, opt ->
            val colors = when {
                result == null -> ButtonDefaults.outlinedButtonColors()
                i == ex.correctIndex -> ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                i == picked -> ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                else -> ButtonDefaults.outlinedButtonColors()
            }
            OutlinedButton(
                onClick = { if (result == null) { picked = i; onPick(i) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = colors,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                if (ex.japaneseOptions) FuriganaText(opt, style = JpText.title(), color = MaterialTheme.colorScheme.onSurface)
                else Text(opt, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun InputBody(ex: InputExercise, result: Boolean?, onCheck: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ex.prompt, style = MaterialTheme.typography.headlineSmall)
        ex.hint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
    JapaneseInput(
        value = text,
        onValueChange = { text = it },
        katakana = ex.katakana,
        enabled = result == null,
        onSubmit = { if (result == null && text.isNotBlank()) onCheck(text) },
    )
    if (result == null) {
        Button(onClick = { onCheck(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Проверить") }
    }
}

@Composable
private fun WritingBody(ex: WritingExercise, showRomaji: Boolean, onDone: (Int) -> Unit) {
    var finished by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("«${ex.hint}»", style = MaterialTheme.typography.headlineSmall)
        if (showRomaji || finished) Text(ex.character, style = JpText.title(), color = MaterialTheme.colorScheme.secondary)
    }
    WritingPad(ex.strokes, onFinished = { m -> finished = true; onDone(m) }, modifier = Modifier.fillMaxWidth())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssemblyBody(ex: AssemblyExercise, result: Boolean?, onCheck: (List<Int>) -> Unit) {
    val chosen = remember { mutableStateListOf<Int>() }
    Text(ex.translation, style = MaterialTheme.typography.headlineSmall)
    Card(
        Modifier.fillMaxWidth().heightIn(min = 72.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        FlowRow(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            chosen.forEach { idx ->
                Button(onClick = { if (result == null) chosen.remove(idx) }) {
                    FuriganaText(ex.chunks[idx], style = JpText.body(), color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ex.shuffled.filter { it !in chosen }.forEach { idx ->
            OutlinedButton(onClick = { if (result == null) chosen.add(idx) }) {
                FuriganaText(ex.chunks[idx], style = JpText.body(), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    if (result == null) {
        Button(
            onClick = { onCheck(chosen.toList()) },
            enabled = chosen.size == ex.chunks.size,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Проверить") }
    }
}

@Composable
fun FeedbackBar(correct: Boolean, text: String, onContinue: () -> Unit) {
    val bg: Color = if (correct) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
    val fg: Color = if (correct) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = bg)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val praise = remember { listOf("Верно! 👍", "Отлично! ✨", "すごい！ 🎉", "Так держать! 💪", "Правильно! ⭐").random() }
            Text(
                if (correct) praise else "Не совсем 🙈",
                style = MaterialTheme.typography.titleLarge, color = fg,
            )
            if (text.isNotBlank()) Text(text, style = JpText.body(), color = fg)
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (correct) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error),
            ) { Text(if (correct) "Дальше" else "Понятно, дальше", style = MaterialTheme.typography.titleMedium) }
        }
    }
}
