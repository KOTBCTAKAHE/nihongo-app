package com.nihongo.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.RomajiMode
import com.nihongo.app.domain.model.ThemeMode
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val FURIGANA = booleanPreferencesKey("show_furigana")
        val ROMAJI = stringPreferencesKey("romaji_mode")
        val NEW_PER_DAY = intPreferencesKey("new_per_day")
        val GOAL_TYPE = stringPreferencesKey("goal_type")
        val GOAL_VALUE = intPreferencesKey("goal_value")
        val REMINDER_ON = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val JP_SCALE = floatPreferencesKey("jp_font_scale")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val AUDIO_SPEED = floatPreferencesKey("audio_speed")
        val SYS_VOICE = booleanPreferencesKey("system_voice_fallback")
        val SFX = booleanPreferencesKey("sound_effects")
        val HEARTS = booleanPreferencesKey("hearts_enabled")
        val GUIDED = booleanPreferencesKey("guided_pacing")
        val LESSONS_PER_DAY = intPreferencesKey("lessons_per_day")
        val SEEN = stringSetPreferencesKey("seen_achievements")
    }

    override val settings: Flow<UserSettings> = dataStore.data.map { p ->
        val d = UserSettings()
        UserSettings(
            themeMode = enumOr(p[Keys.THEME], d.themeMode),
            showFurigana = p[Keys.FURIGANA] ?: d.showFurigana,
            romajiMode = enumOr(p[Keys.ROMAJI], d.romajiMode),
            newItemsPerDay = p[Keys.NEW_PER_DAY] ?: d.newItemsPerDay,
            goalType = enumOr(p[Keys.GOAL_TYPE], d.goalType),
            goalValue = p[Keys.GOAL_VALUE] ?: d.goalValue,
            reminderEnabled = p[Keys.REMINDER_ON] ?: d.reminderEnabled,
            reminderHour = p[Keys.REMINDER_HOUR] ?: d.reminderHour,
            reminderMinute = p[Keys.REMINDER_MINUTE] ?: d.reminderMinute,
            japaneseFontScale = p[Keys.JP_SCALE] ?: d.japaneseFontScale,
            audioSpeed = p[Keys.AUDIO_SPEED] ?: d.audioSpeed,
            systemVoiceFallback = p[Keys.SYS_VOICE] ?: d.systemVoiceFallback,
            soundEffects = p[Keys.SFX] ?: d.soundEffects,
            heartsEnabled = p[Keys.HEARTS] ?: d.heartsEnabled,
            guidedPacing = p[Keys.GUIDED] ?: d.guidedPacing,
            lessonsPerDay = p[Keys.LESSONS_PER_DAY] ?: d.lessonsPerDay,
        )
    }

    override suspend fun setThemeMode(mode: ThemeMode) { dataStore.edit { it[Keys.THEME] = mode.name } }
    override suspend fun setShowFurigana(enabled: Boolean) { dataStore.edit { it[Keys.FURIGANA] = enabled } }
    override suspend fun setRomajiMode(mode: RomajiMode) { dataStore.edit { it[Keys.ROMAJI] = mode.name } }
    override suspend fun setNewItemsPerDay(count: Int) {
        dataStore.edit { it[Keys.NEW_PER_DAY] = count.coerceIn(1, 50) }
    }
    override suspend fun setGoal(type: GoalType, value: Int) {
        dataStore.edit {
            it[Keys.GOAL_TYPE] = type.name
            it[Keys.GOAL_VALUE] = value.coerceIn(1, 500)
        }
    }
    override suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        dataStore.edit {
            it[Keys.REMINDER_ON] = enabled
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }
    override suspend fun setJapaneseFontScale(scale: Float) {
        dataStore.edit { it[Keys.JP_SCALE] = scale.coerceIn(0.8f, 2.0f) }
    }

    override suspend fun setAudioSpeed(speed: Float) {
        dataStore.edit { it[Keys.AUDIO_SPEED] = speed.coerceIn(0.5f, 1.5f) }
    }

    override suspend fun setSystemVoiceFallback(enabled: Boolean) {
        dataStore.edit { it[Keys.SYS_VOICE] = enabled }
    }

    override suspend fun setSoundEffects(enabled: Boolean) { dataStore.edit { it[Keys.SFX] = enabled } }
    override suspend fun setPacing(guided: Boolean, lessonsPerDay: Int) {
        dataStore.edit {
            it[Keys.GUIDED] = guided
            it[Keys.LESSONS_PER_DAY] = lessonsPerDay.coerceIn(1, 10)
        }
    }
    override suspend fun setHeartsEnabled(enabled: Boolean) { dataStore.edit { it[Keys.HEARTS] = enabled } }

    override val onboarded: Flow<Boolean> = dataStore.data.map { it[Keys.ONBOARDED] ?: false }
    override suspend fun setOnboarded() { dataStore.edit { it[Keys.ONBOARDED] = true } }
    override val seenAchievements: Flow<Set<String>> = dataStore.data.map { it[Keys.SEEN] ?: emptySet() }
    override suspend fun markAchievementsSeen(ids: Set<String>) {
        dataStore.edit { it[Keys.SEEN] = (it[Keys.SEEN] ?: emptySet()) + ids }
    }

    override suspend fun replaceAll(settings: UserSettings) {
        dataStore.edit {
            it[Keys.THEME] = settings.themeMode.name
            it[Keys.FURIGANA] = settings.showFurigana
            it[Keys.ROMAJI] = settings.romajiMode.name
            it[Keys.NEW_PER_DAY] = settings.newItemsPerDay.coerceIn(1, 50)
            it[Keys.GOAL_TYPE] = settings.goalType.name
            it[Keys.GOAL_VALUE] = settings.goalValue.coerceIn(1, 500)
            it[Keys.REMINDER_ON] = settings.reminderEnabled
            it[Keys.REMINDER_HOUR] = settings.reminderHour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = settings.reminderMinute.coerceIn(0, 59)
            it[Keys.JP_SCALE] = settings.japaneseFontScale.coerceIn(0.8f, 2.0f)
            it[Keys.AUDIO_SPEED] = settings.audioSpeed.coerceIn(0.5f, 1.5f)
        }
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}
