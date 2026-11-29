package com.nihongo.app.data.tts

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.util.Log
import com.nihongo.app.domain.model.Furigana
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class TtsState { INITIALIZING, READY, NO_JAPANESE_VOICE, UNAVAILABLE }

/** Озвучка через системный TextToSpeech (ja-JP). Позже можно подменить на свои аудиофайлы. */
@Singleton
class TtsManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private val _state = MutableStateFlow(TtsState.INITIALIZING)
    val state: StateFlow<TtsState> = _state.asStateFlow()
    private var pending: String? = null

    fun init() {
        if (tts == null) {
            tts = runCatching { TextToSpeech(context, this) }.getOrElse {
                _state.value = TtsState.UNAVAILABLE
                null
            }
        }
    }

    override fun onInit(status: Int) {
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            _state.value = TtsState.UNAVAILABLE
            return
        }
        val res = engine.setLanguage(Locale.JAPAN)
        _state.value = if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            TtsState.NO_JAPANESE_VOICE
        } else {
            TtsState.READY
        }
        pending?.let { speak(it) }
        pending = null
    }

    /** Произносит текст; разметка фуриганы заменяется чтением каной. */
    fun speak(text: String, slow: Boolean = false, speed: Float = 1.0f) {
        val engine = tts
        if (engine == null || _state.value == TtsState.INITIALIZING) {
            pending = text
            init()
            return
        }
        if (_state.value != TtsState.READY) return
        runCatching {
            engine.setSpeechRate((if (slow) 0.5f else 0.75f) * speed)
            engine.speak(Furigana.reading(text), TextToSpeech.QUEUE_FLUSH, null, "nihongo")
        }.onFailure { Log.w("TtsManager", "speak failed", it) }
    }

    fun stop() {
        pending = null
        runCatching { tts?.stop() }
    }

    fun installVoiceIntent(): Intent =
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
