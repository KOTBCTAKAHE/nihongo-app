package com.nihongo.app.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.nihongo.app.R
import com.nihongo.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class Sfx(val res: Int) {
    CORRECT(R.raw.sfx_correct),
    WRONG(R.raw.sfx_wrong),
    COMPLETE(R.raw.sfx_complete),
    CHEST(R.raw.sfx_chest),
    LEVEL_UP(R.raw.sfx_levelup),
    TAP(R.raw.sfx_tap),
    TICK(R.raw.sfx_tick),
}

/** Короткие звуки интерфейса через SoundPool (низкая задержка). */
@Singleton
class SfxPlayer @Inject constructor(
    @ApplicationContext context: Context,
    settings: SettingsRepository,
) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val ids: Map<Sfx, Int> = Sfx.entries.associateWith { pool.load(context, it.res, 1) }
    @Volatile private var enabled = true

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            settings.settings.collect { enabled = it.soundEffects }
        }
    }

    fun play(sfx: Sfx, volume: Float = 0.7f) {
        if (!enabled) return
        ids[sfx]?.let { pool.play(it, volume, volume, 1, 0, 1f) }
    }
}
