package com.nihongo.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.data.tts.Speaker
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.ui.screens.onboarding.OnboardingScreen
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.ReminderScheduler
import com.nihongo.app.ui.components.LocalShowFurigana
import com.nihongo.app.ui.components.LocalTts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.nihongo.app.domain.repository.ContentRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.ui.navigation.NihongoNavHost
import com.nihongo.app.ui.theme.JpText
import com.nihongo.app.ui.theme.NihongoTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface StartupState {
    data object Loading : StartupState
    data object Ready : StartupState
    data class Failed(val message: String) : StartupState
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val content: ContentRepository,
    settingsRepository: SettingsRepository,
    reminders: ReminderScheduler,
    private val maintenance: com.nihongo.app.data.repository.GameMaintenance,
    gameState: com.nihongo.app.domain.repository.GameStateRepository,
) : ViewModel() {

    val outfit: StateFlow<com.nihongo.app.domain.game.Outfit> = gameState.state
        .map { it.equipped }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.nihongo.app.domain.game.Outfit.NONE)

    private val _startup = MutableStateFlow<StartupState>(StartupState.Loading)
    val startup: StateFlow<StartupState> = _startup.asStateFlow()

    val settings: StateFlow<UserSettings?> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val onboarded: StateFlow<Boolean?> =
        settingsRepository.onboarded.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val repo = settingsRepository

    fun finishOnboarding(goalMinutes: Int) {
        viewModelScope.launch {
            repo.setGoal(GoalType.MINUTES, goalMinutes)
            repo.setOnboarded()
        }
    }

    init {
        importContent()
        // Пересоздаём расписание напоминаний при запуске (на случай обновления приложения).
        viewModelScope.launch {
            val s = settingsRepository.settings.first()
            if (s.reminderEnabled) reminders.schedule(true, s.reminderHour, s.reminderMinute)
        }
    }

    fun importContent() {
        _startup.value = StartupState.Loading
        viewModelScope.launch {
            _startup.value = runCatching {
                content.ensureContentImported()
                runCatching { maintenance.run() }
            }.fold(
                onSuccess = { StartupState.Ready },
                onFailure = { StartupState.Failed(it.message ?: it.javaClass.simpleName) },
            )
        }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject lateinit var speaker: Speaker
    @Inject lateinit var sfx: com.nihongo.app.data.tts.SfxPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        speaker.warmUp()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val startup by viewModel.startup.collectAsStateWithLifecycle()
            val onboarded by viewModel.onboarded.collectAsStateWithLifecycle()
            val outfit by viewModel.outfit.collectAsStateWithLifecycle()
            val s = settings ?: UserSettings()
            NihongoTheme(themeMode = s.themeMode, japaneseScale = s.japaneseFontScale) {
              CompositionLocalProvider(LocalTts provides speaker, com.nihongo.app.ui.components.LocalOutfit provides outfit, com.nihongo.app.ui.components.LocalSfx provides sfx, LocalShowFurigana provides s.showFurigana) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (val st = startup) {
                        StartupState.Loading -> Splash(null, onRetry = {})
                        is StartupState.Failed -> Splash(st.message, onRetry = viewModel::importContent)
                        StartupState.Ready -> when {
                            settings == null || onboarded == null -> Splash(null, onRetry = {})
                            onboarded == false -> OnboardingScreen(onFinish = viewModel::finishOnboarding)
                            else -> NihongoNavHost()
                        }
                    }
                }
              }
            }
        }
    }
}

@Composable
private fun Splash(error: String?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("日本語", style = JpText.display(), color = MaterialTheme.colorScheme.primary)
            if (error == null) {
                CircularProgressIndicator()
                Text("Готовим уроки…", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    "Не удалось загрузить учебные материалы:\n$error",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.error,
                )
                Button(onClick = onRetry) { Text("Повторить") }
            }
        }
    }
}
