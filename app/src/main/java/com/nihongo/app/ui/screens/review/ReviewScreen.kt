package com.nihongo.app.ui.screens.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.ReviewEntry
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.domain.srs.Rating
import com.nihongo.app.domain.srs.formatInterval
import com.nihongo.app.ui.components.ComingSoon
import com.nihongo.app.ui.components.FuriganaText
import com.nihongo.app.ui.components.LocalTts
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.components.SpeakButton
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewUiState(
    val loading: Boolean = true,
    val current: ReviewEntry? = null,
    val revealed: Boolean = false,
    val remaining: Int = 0,
    val done: Int = 0,
    val again: Int = 0,
    val intervals: Map<Rating, Long> = emptyMap(),
)

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val repo: ReviewRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val queue = ArrayDeque<ReviewEntry>()
    private val _state = MutableStateFlow(ReviewUiState())
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()
    val settings: StateFlow<UserSettings> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())
    private var shownAt = 0L

    init {
        viewModelScope.launch {
            queue.addAll(repo.buildQueue())
            show()
        }
    }

    private fun show() {
        val cur = queue.firstOrNull()
        shownAt = System.currentTimeMillis()
        _state.value = _state.value.copy(
            loading = false,
            current = cur,
            revealed = false,
            remaining = queue.size,
            intervals = cur?.let { repo.preview(it.card) } ?: emptyMap(),
        )
    }

    fun reveal() {
        _state.value = _state.value.copy(revealed = true)
    }

    fun rate(rating: Rating) {
        val entry = queue.removeFirstOrNull() ?: return
        val duration = System.currentTimeMillis() - shownAt
        viewModelScope.launch {
            val updated = repo.rate(entry, rating, duration)
            // Карточки с коротким шагом (≤ 20 мин) возвращаем в конец текущей сессии.
            if (updated.due - System.currentTimeMillis() <= 20 * 60_000L) queue.addLast(entry.copy(card = updated))
            _state.value = _state.value.copy(
                done = _state.value.done + 1,
                again = _state.value.again + if (rating == Rating.AGAIN) 1 else 0,
            )
            show()
        }
    }
}

@Composable
fun ReviewScreen(onBack: () -> Unit, viewModel: ReviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tts = LocalTts.current

    NihongoScaffold(title = "Повторение", onBack = onBack) { modifier ->
        val entry = state.current
        when {
            state.loading -> CircularProgressIndicator(modifier.padding(32.dp))
            entry == null -> ComingSoon(
                kanji = if (state.done > 0) "🎉" else "😴",
                title = if (state.done > 0) "Повторение завершено!" else "Сейчас повторять нечего",
                text = if (state.done > 0) "Карточек: ${state.done}, из них «Не помню»: ${state.again}. Возвращайтесь завтра!"
                else "Пройдите новый урок — его слова появятся здесь.",
                modifier = modifier,
            )
            else -> {
                val item = entry.item
                LaunchedEffect(entry.card.itemId, state.done) {
                    if (item.type != ItemType.GRAMMAR) tts?.speak(item.speech)
                }
                Column(
                    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Осталось: ${state.remaining}", style = MaterialTheme.typography.labelLarge)
                    SectionCard {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val big = item.type == ItemType.KANA || item.type == ItemType.KANJI
                            Text(
                                when (item.type) {
                                    ItemType.KANA -> "Как читается?"
                                    ItemType.WORD -> "Что означает слово?"
                                    ItemType.KANJI -> "Значение и чтения кандзи?"
                                    ItemType.GRAMMAR -> "Что означает конструкция?"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            FuriganaText(item.japanese, style = if (big) JpText.display() else JpText.headline(), center = true, showFurigana = false)
                            SpeakButton(item.speech)
                        }
                    }
                    if (!state.revealed) {
                        com.nihongo.app.ui.components.MascotSays("Вспомни ответ, а потом открой карточку!", com.nihongo.app.ui.components.Mood.THINK, mascotSize = 56.dp)
                        com.nihongo.app.ui.components.GameButton("Показать ответ", onClick = viewModel::reveal, modifier = Modifier.fillMaxWidth(), colors = com.nihongo.app.ui.components.GameColorSets.Sky)
                    } else {
                        SectionCard {
                            if (item.reading.isNotBlank() && item.reading != item.japanese) Text(item.reading, style = JpText.title(), color = MaterialTheme.colorScheme.secondary)
                            if (item.type == ItemType.KANA || settings.showRomajiFor(item.stage)) {
                                if (item.romaji.isNotBlank()) Text(item.romaji, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(item.meaning, style = MaterialTheme.typography.titleLarge)
                            if (item.type == ItemType.KANA) item.extra.note?.let { Text("💡 $it", style = MaterialTheme.typography.bodyMedium) }
                            item.extra.sentences.firstOrNull()?.let { s ->
                                FuriganaText(s.segments.joinToString(""), style = JpText.body())
                                Text(s.ru, style = MaterialTheme.typography.bodySmall)
                            }
                            item.extra.words.take(2).forEach { w ->
                                FuriganaText("{${w.ja}|${w.reading}} — ${w.ru}", style = JpText.small())
                            }
                        }
                        RatingButtons(state.intervals, viewModel::rate)
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingButtons(intervals: Map<Rating, Long>, onRate: (Rating) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Rating.entries.forEach { r ->
            val colors = when (r) {
                Rating.AGAIN -> com.nihongo.app.ui.components.GameColorSets.Red
                Rating.HARD -> com.nihongo.app.ui.components.GameColorSets.Orange
                Rating.GOOD -> com.nihongo.app.ui.components.GameColorSets.Green
                Rating.EASY -> com.nihongo.app.ui.components.GameColorSets.Sky
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                com.nihongo.app.ui.components.GameButton(
                    when (r) { Rating.AGAIN -> "😵"; Rating.HARD -> "😬"; Rating.GOOD -> "🙂"; Rating.EASY -> "😎" },
                    onClick = { onRate(r) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = colors,
                )
                Text(r.titleRu, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                intervals[r]?.let { Text(formatInterval(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
