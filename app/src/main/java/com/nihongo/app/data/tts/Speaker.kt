package com.nihongo.app.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import com.nihongo.app.domain.model.Furigana
import com.nihongo.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Ключ аудиофайла: первые 16 hex SHA-1 от чтения каной (совпадает с tools/build_audio.py). */
object AudioKey {
    fun of(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(Furigana.reading(text).trim().toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(16)
    }
}

/**
 * Озвучка: сначала встроенные офлайн-записи (голос Mei, Open JTalk), иначе — системный TTS.
 */
@Singleton
class Speaker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tts: TtsManager,
    settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var speed: Float = 1.0f

    init {
        scope.launch { settings.settings.collect { speed = it.audioSpeed } }
    }
    @Volatile private var available: Set<String>? = null
    private var player: MediaPlayer? = null

    fun warmUp() {
        scope.launch { index() }
    }

    private fun index(): Set<String> = available ?: runCatching {
        context.assets.list("audio").orEmpty().filter { it.endsWith(".ogg") }.map { it.removeSuffix(".ogg") }.toSet()
    }.getOrDefault(emptySet()).also { available = it }

    fun hasRecording(text: String): Boolean = AudioKey.of(text) in index()

    fun speak(text: String, slow: Boolean = false) {
        if (text.isBlank()) return
        scope.launch {
            val key = AudioKey.of(text)
            if (key in index()) play(key, slow) else tts.speak(text, slow, speed)
        }
    }

    @Synchronized
    private fun play(key: String, slow: Boolean) {
        runCatching {
            player?.release()
            val afd = context.assets.openFd("audio/$key.ogg")
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.prepare()
            val rate = (if (slow) speed * 0.7f else speed).coerceIn(0.4f, 1.5f)
            if (rate != 1.0f) mp.playbackParams = PlaybackParams().setSpeed(rate)
            mp.setOnCompletionListener { it.release(); if (player === it) player = null }
            mp.start()
            player = mp
        }.onFailure { Log.w("Speaker", "play $key failed", it) }
    }
}
