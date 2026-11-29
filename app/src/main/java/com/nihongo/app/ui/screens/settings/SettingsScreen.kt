package com.nihongo.app.ui.screens.settings

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.nihongo.app.domain.repository.BackupRepository
import com.nihongo.app.domain.repository.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.RomajiMode
import com.nihongo.app.domain.model.ThemeMode
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val reminders: ReminderScheduler,
    private val backup: BackupRepository,
) : ViewModel() {

    val message = MutableStateFlow<String?>(null)

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) = io {
        repo.setReminder(enabled, hour, minute)
        reminders.schedule(enabled, hour, minute)
    }

    fun export(context: Context, uri: Uri) = io {
        runCatching {
            val json = backup.exportJson()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
        }.fold(
            onSuccess = { message.value = "Прогресс сохранён" },
            onFailure = { message.value = "Не удалось сохранить: ${it.message}" },
        )
    }

    fun importFrom(context: Context, uri: Uri) = io {
        runCatching {
            val json = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            } ?: error("файл пуст")
            backup.importJson(json)
            val s = repo.settings.first()
            reminders.schedule(s.reminderEnabled, s.reminderHour, s.reminderMinute)
        }.fold(
            onSuccess = { message.value = "Прогресс восстановлен" },
            onFailure = { message.value = "Не удалось загрузить: ${it.message}" },
        )
    }

    val settings: StateFlow<UserSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun setTheme(m: ThemeMode) = io { repo.setThemeMode(m) }
    fun setFurigana(v: Boolean) = io { repo.setShowFurigana(v) }
    fun setRomaji(m: RomajiMode) = io { repo.setRomajiMode(m) }
    fun setNewPerDay(n: Int) = io { repo.setNewItemsPerDay(n) }
    fun setGoal(t: GoalType, v: Int) = io { repo.setGoal(t, v) }
    fun setJpScale(s: Float) = io { repo.setJapaneseFontScale(s) }
    fun setAudioSpeed(s: Float) = io { repo.setAudioSpeed(s) }
    fun setSystemVoice(v: Boolean) = io { repo.setSystemVoiceFallback(v) }
    fun setSfx(v: Boolean) = io { repo.setSoundEffects(v) }
    fun setPacing(g: Boolean, n: Int) = io { repo.setPacing(g, n) }
    fun setHearts(v: Boolean) = io { repo.setHeartsEnabled(v) }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

@Composable
fun SettingsScreen(onOpenAbout: () -> Unit, onBack: (() -> Unit)? = null, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.export(context, it) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importFrom(context, it) }
    }

    NihongoScaffold(title = "Настройки", onBack = onBack) { modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                Text("Оформление", style = MaterialTheme.typography.titleMedium)
                ChipRow(ThemeMode.entries, s.themeMode, { it.titleRu }, viewModel::setTheme)
                Text("Размер японского текста: ${(s.japaneseFontScale * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = s.japaneseFontScale,
                    onValueChange = { viewModel.setJpScale((it * 20).roundToInt() / 20f) },
                    valueRange = 0.8f..2.0f,
                )
                Text("日本語の勉強", style = JpText.title())
            }

            SectionCard {
                Text("Озвучка", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Встроенный голос VOICEVOX:春日部つむぎ работает офлайн и не требует Google: все слова, знаки, примеры и тексты уже записаны в приложении. " +
                        "Системный синтезатор используется, только если записи нет.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Скорость: ${(s.audioSpeed * 100).roundToInt()}%" + when {
                        s.audioSpeed < 0.8f -> " (очень медленно)"
                        s.audioSpeed < 0.95f -> " (медленно)"
                        s.audioSpeed > 1.1f -> " (быстро)"
                        else -> " (обычно)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = s.audioSpeed,
                    onValueChange = { viewModel.setAudioSpeed((it * 20).roundToInt() / 20f) },
                    valueRange = 0.5f..1.3f,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.nihongo.app.ui.components.SpeakButton("こんにちは")
                    Text("Проверить: «こんにちは»", style = JpText.body())
                }
                SwitchRow("Системный голос, если нет записи", s.systemVoiceFallback, viewModel::setSystemVoice)
                SwitchRow("Звуки интерфейса (дзинь, фанфары)", s.soundEffects, viewModel::setSfx)
                SwitchRow("Сердечки в уроках ❤️", s.heartsEnabled, viewModel::setHearts)
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text("Установить системный японский голос (необязательно)") }
            }

            SectionCard {
                Text("Подсказки", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Фуригана над кандзи", s.showFurigana, viewModel::setFurigana)
                Text("Ромадзи", style = MaterialTheme.typography.bodyMedium)
                ChipRow(RomajiMode.entries, s.romajiMode, { it.titleRu }, viewModel::setRomaji)
            }

            SectionCard {
                Text("Темп обучения", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Рекомендуемый темп (с закреплением)", s.guidedPacing) { viewModel.setPacing(it, s.lessonsPerDay) }
                Text(
                    if (s.guidedPacing) "Новый урок откроется, когда предыдущий закреплён повторением, и не больше ${s.lessonsPerDay} новых уроков в день. " +
                        "Так знаки и слова не забываются: память укрепляется именно между занятиями."
                    else "Свободный режим: уроки открываются сразу. Легко «проскочить» материал и забыть — используйте осторожно.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (s.guidedPacing) {
                    Text("Новых уроков в день: ${s.lessonsPerDay}", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = s.lessonsPerDay.toFloat(),
                        onValueChange = { viewModel.setPacing(true, it.roundToInt()) },
                        valueRange = 1f..6f,
                        steps = 4,
                    )
                }
            }

            SectionCard {
                Text("Ежедневная цель", style = MaterialTheme.typography.titleMedium)
                ChipRow(GoalType.entries, s.goalType, { it.titleRu }) { t ->
                    viewModel.setGoal(t, if (t == GoalType.MINUTES) 10 else 30)
                }
                val (range, step) = if (s.goalType == GoalType.MINUTES) 5f..60f to 5 else 10f..200f to 10
                Text(
                    if (s.goalType == GoalType.MINUTES) "${s.goalValue} мин в день" else "${s.goalValue} карточек в день",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = s.goalValue.toFloat().coerceIn(range),
                    onValueChange = { viewModel.setGoal(s.goalType, (it / step).roundToInt() * step) },
                    valueRange = range,
                )
                Text("Новых элементов в день: ${s.newItemsPerDay}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = s.newItemsPerDay.toFloat(),
                    onValueChange = { viewModel.setNewPerDay(it.roundToInt()) },
                    valueRange = 1f..50f,
                )
            }

            SectionCard {
                Text("Напоминание", style = MaterialTheme.typography.titleMedium)
                SwitchRow("Ежедневно напоминать", s.reminderEnabled) { on ->
                    if (on && Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.setReminder(on, s.reminderHour, s.reminderMinute)
                }
                if (s.reminderEnabled) {
                    TextButton(onClick = {
                        TimePickerDialog(context, { _, h, m -> viewModel.setReminder(true, h, m) }, s.reminderHour, s.reminderMinute, true).show()
                    }) { Text("Время: %02d:%02d".format(s.reminderHour, s.reminderMinute)) }
                    Text(
                        "Напомним, только если цель на сегодня ещё не выполнена.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionCard {
                Text("Резервная копия", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Экспорт сохраняет прогресс, карточки повторений, статистику и настройки в JSON-файл. Импорт заменит текущий прогресс.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportLauncher.launch("nihongo-progress-${java.time.LocalDate.now()}.json") }) { Text("Экспорт") }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Импорт") }
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            }

            TextButton(onClick = onOpenAbout) { Text("Об источниках и лицензиях") }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
        }
    }
}
