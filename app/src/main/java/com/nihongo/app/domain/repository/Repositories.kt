package com.nihongo.app.domain.repository

import com.nihongo.app.domain.exam.ExamResult
import com.nihongo.app.domain.model.CourseUnit
import com.nihongo.app.domain.model.DayActivity
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.ReadingPassage
import com.nihongo.app.domain.model.RomajiMode
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StageProgress
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.model.ThemeMode
import com.nihongo.app.domain.model.UserSettings
import com.nihongo.app.domain.srs.Rating
import com.nihongo.app.domain.srs.SrsCard
import kotlinx.coroutines.flow.Flow

interface ContentRepository {
    /** Импортирует JSON-контент из assets в Room, если версия контента изменилась. */
    suspend fun ensureContentImported()
}

interface CurriculumRepository {
    fun observeUnits(): Flow<List<CourseUnit>>
    fun observeNextLesson(): Flow<LessonWithState?>
    fun observeStageProgress(): Flow<List<StageProgress>>
    suspend fun getLesson(id: String): LessonWithState?
    suspend fun getLessonItems(lessonId: String): List<StudyItem>
    suspend fun markLessonCompleted(lessonId: String, score: Int)
}

data class LessonContent(
    val lesson: LessonWithState,
    /** Новые элементы урока (или повторяемые — для уроков-повторений). */
    val items: List<StudyItem>,
    /** Элементы того же блока для вариантов-ловушек. */
    val pool: List<StudyItem>,
)

data class ExamContent(val items: List<StudyItem>, val passages: List<ReadingPassage>)

data class ExamRecord(
    val level: String,
    val takenAt: Long,
    val vocabulary: Int,
    val grammar: Int,
    val reading: Int,
    val listening: Int,
    val total: Int,
    val passed: Boolean,
)

interface StudyRepository {
    suspend fun loadLesson(lessonId: String): LessonContent?

    /** Сохраняет итог урока: прогресс, карточки SRS (ошибки → сразу в повторение), активность. */
    suspend fun finishLesson(
        content: LessonContent,
        mistakes: Set<String>,
        score: Int,
        passed: Boolean,
        durationMs: Long,
        answered: Int,
        correct: Int,
        xp: Int,
    )

    suspend fun loadExam(stage: Stage): ExamContent
    suspend fun saveExam(lessonId: String, stage: Stage, result: ExamResult, durationMs: Long, answered: Int, correct: Int)
    fun observeExamResults(): Flow<List<ExamRecord>>
    suspend fun itemDetails(id: String): StudyItem?
}

data class ReviewEntry(val card: SrsCard, val item: StudyItem)

interface ReviewRepository {
    /** Сколько карточек ждёт сегодня: повторения + доступные новые (с учётом лимита). */
    fun observeDueCount(): Flow<Int>
    fun observeLearnedCount(type: ItemType): Flow<Int>
    fun observeNewToday(): Flow<Int>
    fun observeForecast(): Flow<IntArray>
    suspend fun buildQueue(): List<ReviewEntry>
    suspend fun rate(entry: ReviewEntry, rating: Rating, durationMs: Long): SrsCard
    fun preview(card: SrsCard): Map<Rating, Long>
}

interface DictionaryRepository {
    fun search(query: String, onlyLearned: Boolean): Flow<List<StudyItem>>
    fun observeTotalCount(type: ItemType): Flow<Int>
}

interface ActivityRepository {
    fun observeActivity(): Flow<List<DayActivity>>
    fun observeStreak(): Flow<Int>
    fun observeLongestStreak(): Flow<Int>
    fun observeToday(): Flow<DayActivity>
    suspend fun addStudy(seconds: Long, reviews: Int = 0, newItems: Int = 0, correct: Int = 0, answered: Int = 0, xp: Int = 0)
    fun observeTotalXp(): Flow<Int>
    /** XP за последние 7 дней (индекс 6 — сегодня). */
    fun observeWeekXp(): Flow<IntArray>
    suspend fun isGoalMetToday(): Boolean
}

interface StrokeRepository {
    suspend fun strokes(character: String): List<String>?
}

interface BackupRepository {
    suspend fun exportJson(): String
    suspend fun importJson(json: String)
}

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setShowFurigana(enabled: Boolean)
    suspend fun setRomajiMode(mode: RomajiMode)
    suspend fun setNewItemsPerDay(count: Int)
    suspend fun setGoal(type: GoalType, value: Int)
    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int)
    suspend fun setJapaneseFontScale(scale: Float)
    suspend fun setAudioSpeed(speed: Float)
    suspend fun setSystemVoiceFallback(enabled: Boolean)
    suspend fun replaceAll(settings: UserSettings)
    val onboarded: Flow<Boolean>
    suspend fun setOnboarded()
    val seenAchievements: Flow<Set<String>>
    suspend fun markAchievementsSeen(ids: Set<String>)
}

interface GameRepository {
    fun observeStats(): Flow<com.nihongo.app.domain.game.PlayerStats>
}

interface ReminderScheduler {
    fun schedule(enabled: Boolean, hour: Int, minute: Int)
}
