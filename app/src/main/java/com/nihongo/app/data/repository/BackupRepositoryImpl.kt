package com.nihongo.app.data.repository

import androidx.room.withTransaction
import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.db.DailyActivityEntity
import com.nihongo.app.data.db.LessonProgressEntity
import com.nihongo.app.data.db.MockExamResultEntity
import com.nihongo.app.data.db.ReviewCardEntity
import com.nihongo.app.data.db.ReviewLogEntity
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.RomajiMode
import com.nihongo.app.domain.model.ThemeMode
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.repository.BackupRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.util.TimeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable data class BackupProgress(val lessonId: String, val completed: Boolean, val bestScore: Int, val completedAt: Long? = null)
@Serializable data class BackupCard(
    val itemId: String, val state: Int, val due: Long, val stability: Double, val difficulty: Double,
    val reps: Int, val lapses: Int, val lastReview: Long? = null, val scheduledDays: Int,
)
@Serializable data class BackupLog(
    val itemId: String, val rating: Int, val stateBefore: Int, val reviewedAt: Long,
    val elapsedDays: Double, val scheduledDays: Int, val durationMs: Long,
)
@Serializable data class BackupDay(val date: String, val studySeconds: Long, val reviews: Int, val newItems: Int, val correct: Int, val answered: Int, val xp: Int = 0, val lessons: Int = 0, val perfect: Int = 0, val listening: Int = 0)
@Serializable data class BackupExam(
    val level: String, val takenAt: Long, val vocabulary: Int, val grammar: Int, val reading: Int,
    val listening: Int, val total: Int, val passed: Boolean,
)
@Serializable data class BackupSettings(
    val themeMode: String, val showFurigana: Boolean, val romajiMode: String, val newItemsPerDay: Int,
    val goalType: String, val goalValue: Int, val reminderEnabled: Boolean, val reminderHour: Int,
    val reminderMinute: Int, val japaneseFontScale: Float, val audioSpeed: Float = 1.0f,
)

@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = 1,
    val exportedAt: Long,
    val settings: BackupSettings? = null,
    val lessons: List<BackupProgress> = emptyList(),
    val cards: List<BackupCard> = emptyList(),
    val logs: List<BackupLog> = emptyList(),
    val days: List<BackupDay> = emptyList(),
    val exams: List<BackupExam> = emptyList(),
) {
    companion object {
        const val FORMAT = "nihongo-progress"
    }
}

val BackupJson = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

/** Чистая сериализация (покрыта тестами). */
object BackupCodec {
    fun encode(file: BackupFile): String = BackupJson.encodeToString(BackupFile.serializer(), file)

    fun decode(json: String): BackupFile {
        val file = BackupJson.decodeFromString(BackupFile.serializer(), json)
        require(file.format == BackupFile.FORMAT) { "Это не файл прогресса Нихонго" }
        return file
    }

    fun settingsOf(s: UserSettings) = BackupSettings(
        s.themeMode.name, s.showFurigana, s.romajiMode.name, s.newItemsPerDay, s.goalType.name, s.goalValue,
        s.reminderEnabled, s.reminderHour, s.reminderMinute, s.japaneseFontScale, s.audioSpeed,
    )

    fun settingsFrom(b: BackupSettings): UserSettings {
        val d = UserSettings()
        return UserSettings(
            themeMode = ThemeMode.entries.firstOrNull { it.name == b.themeMode } ?: d.themeMode,
            showFurigana = b.showFurigana,
            romajiMode = RomajiMode.entries.firstOrNull { it.name == b.romajiMode } ?: d.romajiMode,
            newItemsPerDay = b.newItemsPerDay,
            goalType = GoalType.entries.firstOrNull { it.name == b.goalType } ?: d.goalType,
            goalValue = b.goalValue,
            reminderEnabled = b.reminderEnabled,
            reminderHour = b.reminderHour,
            reminderMinute = b.reminderMinute,
            japaneseFontScale = b.japaneseFontScale,
            audioSpeed = b.audioSpeed,
        )
    }
}

@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
) : BackupRepository {

    override suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val file = BackupFile(
            exportedAt = time.now(),
            settings = BackupCodec.settingsOf(settings.settings.first()),
            lessons = db.progressDao().getAll().map { BackupProgress(it.lessonId, it.completed, it.bestScore, it.completedAt) },
            cards = db.reviewDao().allCards().map {
                BackupCard(it.itemId, it.state, it.due, it.stability, it.difficulty, it.reps, it.lapses, it.lastReview, it.scheduledDays)
            },
            logs = db.reviewDao().allLogs().map {
                BackupLog(it.itemId, it.rating, it.stateBefore, it.reviewedAt, it.elapsedDays, it.scheduledDays, it.durationMs)
            },
            days = db.activityDao().getAll().map { BackupDay(it.date, it.studySeconds, it.reviews, it.newItems, it.correct, it.answered, it.xp, it.lessons, it.perfect, it.listening) },
            exams = db.examDao().getAll().map {
                BackupExam(it.level, it.takenAt, it.vocabulary, it.grammar, it.reading, it.listening, it.total, it.passed)
            },
        )
        BackupCodec.encode(file)
    }

    override suspend fun importJson(json: String) = withContext(Dispatchers.IO) {
        val file = BackupCodec.decode(json)
        db.withTransaction {
            db.progressDao().clear()
            db.reviewDao().clearCards()
            db.reviewDao().clearLogs()
            db.activityDao().clear()
            db.examDao().clear()
            db.progressDao().insertAll(file.lessons.map { LessonProgressEntity(it.lessonId, it.completed, it.bestScore, it.completedAt) })
            db.reviewDao().insertCards(file.cards.map {
                ReviewCardEntity(it.itemId, it.state, it.due, it.stability, it.difficulty, it.reps, it.lapses, it.lastReview, it.scheduledDays)
            })
            db.reviewDao().insertLogs(file.logs.map {
                ReviewLogEntity(0, it.itemId, it.rating, it.stateBefore, it.reviewedAt, it.elapsedDays, it.scheduledDays, it.durationMs)
            })
            db.activityDao().insertAll(file.days.map { DailyActivityEntity(it.date, it.studySeconds, it.reviews, it.newItems, it.correct, it.answered, it.xp, it.lessons, it.perfect, it.listening) })
            db.examDao().insertAll(file.exams.map {
                MockExamResultEntity(0, it.level, it.takenAt, it.vocabulary, it.grammar, it.reading, it.listening, it.total, it.passed)
            })
        }
        file.settings?.let { settings.replaceAll(BackupCodec.settingsFrom(it)) }
        Unit
    }
}
