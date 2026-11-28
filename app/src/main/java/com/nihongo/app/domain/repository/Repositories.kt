package com.nihongo.app.domain.repository

import com.nihongo.app.domain.model.CourseUnit
import com.nihongo.app.domain.model.DayActivity
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.RomajiMode
import com.nihongo.app.domain.model.StageProgress
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.model.ThemeMode
import com.nihongo.app.domain.model.UserSettings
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

interface ReviewRepository {
    fun observeDueCount(): Flow<Int>
    fun observeLearnedCount(type: ItemType): Flow<Int>
}

interface DictionaryRepository {
    fun search(query: String, onlyLearned: Boolean): Flow<List<StudyItem>>
    fun observeTotalCount(type: ItemType): Flow<Int>
}

interface ActivityRepository {
    fun observeActivity(): Flow<List<DayActivity>>
    fun observeStreak(): Flow<Int>
    fun observeToday(): Flow<DayActivity>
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
}
