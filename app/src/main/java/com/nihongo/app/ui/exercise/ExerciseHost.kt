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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import com.nihongo.app.ui.components.FuriganaText
import com.nihongo.app.ui.components.GameButton
import com.nihongo.app.ui.components.GameColorSets
import com.nihongo.app.ui.components.GameOption
import com.nihongo.app.ui.components.Mascot
import com.nihongo.app.ui.components.Mood
import com.nihongo.app.ui.components.OptionState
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
    DisposableEffect(Unit) { onDispose { tts?.stop() } }
    val sfx = com.nihongo.app.ui.components.LocalSfx.current
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(result) {
        result?.let {
            haptic.performHapticFeedback(if (it) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
            if (instantFeedback) sfx?.play(if (it) com.nihongo.app.data.tts.Sfx.CORRECT else com.nihongo.app.data.tts.Sfx.WRONG)
            if (!it) {
                for (x in listOf(18f, -16f, 12f, -8f, 4f, 0f)) shake.animateTo(x, tween(45))
            }
        }
    }
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 400f)) }

    LaunchedEffect(Unit) {
        val audio = when (exercise) {
            is ChoiceExercise -> exercise.audio.takeIf { exercise.hidePrompt }
            else -> null
        }
        audio?.let { tts?.speak(it) }
    }

    Column(
        modifier.fillMaxWidth().graphicsLayer {
            translationX = shake.value * density
            scaleX = 0.9f + 0.1f * appear.value
            scaleY = 0.9f + 0.1f * appear.value
            alpha = appear.value.coerceIn(0f, 1f)
        },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            ex.audio?.let {
                SpeakButton(it, size = 96.dp)
                SpeakButton(it, slow = true, size = 64.dp)
            }
        }
        Text(
            "🔊 — прослушать ещё раз, 🐢 — медленно.",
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
            val showHint = ex.hint != null && (ex.kind == ExerciseKind.FILL_BLANK || result != null ||
                (showRomaji && ex.kind != ExerciseKind.KANA_READING))
            if (showHint) {
                Text(ex.hint!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ex.options.forEachIndexed { i, opt ->
            val st = when {
                result == null -> if (picked == i) OptionState.SELECTED else OptionState.IDLE
                i == ex.correctIndex -> OptionState.CORRECT
                i == picked -> OptionState.WRONG
                else -> OptionState.DIMMED
            }
            GameOption(
                state = st,
                onClick = { if (result == null) { picked = i; onPick(i) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (ex.japaneseOptions) FuriganaText(opt, style = JpText.title(), color = MaterialTheme.colorScheme.onSurface, center = true)
                else Text(opt, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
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
        GameButton("Проверить", onClick = { onCheck(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth())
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
                GameOption(OptionState.SELECTED, onClick = { if (result == null) chosen.remove(idx) }) {
                    FuriganaText(ex.chunks[idx], style = JpText.body(), color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ex.shuffled.filter { it !in chosen }.forEach { idx ->
            GameOption(OptionState.IDLE, onClick = { if (result == null) chosen.add(idx) }) {
                FuriganaText(ex.chunks[idx], style = JpText.body(), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    if (result == null) {
        GameButton(
            "Проверить",
            onClick = { onCheck(chosen.toList()) },
            enabled = chosen.size == ex.chunks.size,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun FeedbackBar(correct: Boolean, text: String, onContinue: () -> Unit) {
    val bg: Color = if (correct) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    val fg: Color = if (correct) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
    val praise = remember { listOf("Верно!", "Отлично!", "すごい！", "Так держать!", "Правильно!", "Супер!").random() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Mascot(if (correct) Mood.CHEER else Mood.SAD, size = 56.dp)
            Column(Modifier.weight(1f)) {
                Text(if (correct) praise else "Не совсем…", style = MaterialTheme.typography.titleLarge, color = fg)
                if (text.isNotBlank()) Text(text, style = JpText.body(), color = fg)
            }
        }
        GameButton(
            if (correct) "Дальше" else "Понятно",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
            colors = if (correct) GameColorSets.Green else GameColorSets.Red,
        )
    }
}
