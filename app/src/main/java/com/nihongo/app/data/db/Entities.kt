package com.nihongo.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// ---------- Учебный контент (перезаписывается при обновлении версии контента) ----------

@Entity(tableName = "units", indices = [Index("stage")])
data class UnitEntity(
    @PrimaryKey val id: String,
    val stage: String,
    val orderIndex: Int,
    val title: String,
    val description: String,
)

@Entity(tableName = "lessons", indices = [Index("unitId"), Index("globalOrder")])
data class LessonEntity(
    @PrimaryKey val id: String,
    val unitId: String,
    val stage: String,
    val orderIndex: Int,
    val globalOrder: Int,
    val kind: String,
    val title: String,
    val explanation: String,
    val itemCount: Int,
    /** JSON LessonPayload: текст для чтения, уровень экзамена, reviewOf. */
    val payloadJson: String? = null,
)

@Entity(tableName = "items", indices = [Index("lessonId"), Index("type"), Index("stage")])
data class ItemEntity(
    @PrimaryKey val id: String,
    val type: String,
    val stage: String,
    val lessonId: String?,
    val orderIndex: Int,
    val japanese: String,
    val reading: String,
    val romaji: String,
    val meaning: String,
    /** Доп. поля в JSON: черты, онъёми/кунъёми, теги, формы и т.п. */
    val extraJson: String?,
    /** Нормализованная строка для поиска (нижний регистр, все поля через пробел). */
    val searchText: String,
)

@Entity(tableName = "examples", indices = [Index("itemId")])
data class ExampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: String,
    val orderIndex: Int,
    val japanese: String,
    /** Разметка фуриганы: 「{漢字|かんじ}を{書|か}く」. */
    val furigana: String,
    val translation: String,
)

@Entity(tableName = "content_meta")
data class ContentMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

// ---------- Прогресс пользователя (никогда не перезаписывается импортом) ----------

@Entity(tableName = "lesson_progress")
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    val completed: Boolean,
    val bestScore: Int,
    val completedAt: Long?,
)

@Entity(tableName = "review_cards", indices = [Index("due"), Index("state")])
data class ReviewCardEntity(
    @PrimaryKey val itemId: String,
    val state: Int,
    val due: Long,
    val stability: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val lastReview: Long?,
    val scheduledDays: Int,
)

@Entity(tableName = "review_logs", indices = [Index("itemId"), Index("reviewedAt")])
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: String,
    val rating: Int,
    val stateBefore: Int,
    val reviewedAt: Long,
    val elapsedDays: Double,
    val scheduledDays: Int,
    val durationMs: Long,
)

@Entity(tableName = "daily_activity")
data class DailyActivityEntity(
    @PrimaryKey val date: String,
    val studySeconds: Long,
    val reviews: Int,
    val newItems: Int,
    val correct: Int,
    val answered: Int,
    @ColumnInfo(defaultValue = "0") val xp: Int = 0,
    @ColumnInfo(defaultValue = "0") val lessons: Int = 0,
    @ColumnInfo(defaultValue = "0") val perfect: Int = 0,
    @ColumnInfo(defaultValue = "0") val listening: Int = 0,
)

@Entity(tableName = "mock_exam_results", indices = [Index("level")])
data class MockExamResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: String,
    val takenAt: Long,
    val vocabulary: Int,
    val grammar: Int,
    val reading: Int,
    val listening: Int,
    val total: Int,
    val passed: Boolean,
)

// ---------- Проекции ----------

/** Сколько элементов урока уже прошли повторение (карточка в состоянии REVIEW/RELEARNING). */
data class LessonConsolidation(
    val lessonId: String,
    val total: Int,
    val reviewed: Int,
)

data class ItemWithCard(
    @Embedded val item: ItemEntity,
    @ColumnInfo(name = "learned") val learned: Boolean,
)
