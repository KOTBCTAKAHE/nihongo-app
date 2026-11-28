package com.nihongo.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CurriculumDao {
    @Upsert suspend fun upsertUnits(units: List<UnitEntity>)
    @Upsert suspend fun upsertLessons(lessons: List<LessonEntity>)

    @Query("DELETE FROM units")
    suspend fun clearUnits()

    @Query("DELETE FROM lessons")
    suspend fun clearLessons()

    @Query("SELECT * FROM units ORDER BY orderIndex")
    fun observeUnits(): Flow<List<UnitEntity>>

    @Query("SELECT * FROM lessons ORDER BY globalOrder")
    fun observeLessons(): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lessons ORDER BY globalOrder")
    suspend fun getLessons(): List<LessonEntity>

    @Query("SELECT * FROM lessons WHERE id = :id")
    suspend fun getLesson(id: String): LessonEntity?
}

@Dao
interface ItemDao {
    @Upsert suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM items")
    suspend fun clearItems()

    @Query("DELETE FROM examples")
    suspend fun clearExamples()

    @androidx.room.Insert
    suspend fun insertExamples(examples: List<ExampleEntity>)

    @Query("SELECT * FROM items WHERE lessonId = :lessonId ORDER BY orderIndex")
    suspend fun itemsForLesson(lessonId: String): List<ItemEntity>

    @Query("SELECT * FROM examples WHERE itemId = :itemId ORDER BY orderIndex")
    suspend fun examplesFor(itemId: String): List<ExampleEntity>

    @Query(
        """
        SELECT items.*, (review_cards.itemId IS NOT NULL) AS learned
        FROM items LEFT JOIN review_cards ON review_cards.itemId = items.id
        WHERE items.searchText LIKE '%' || :query || '%'
          AND (:onlyLearned = 0 OR review_cards.itemId IS NOT NULL)
        ORDER BY
          CASE WHEN items.japanese = :query OR items.reading = :query OR items.romaji = :query THEN 0 ELSE 1 END,
          length(items.japanese), items.stage, items.orderIndex
        LIMIT 200
        """
    )
    fun search(query: String, onlyLearned: Boolean): Flow<List<ItemWithCard>>

    @Query("SELECT COUNT(*) FROM items WHERE type = :type")
    fun observeCount(type: String): Flow<Int>
}

@Dao
interface ProgressDao {
    @Upsert suspend fun upsert(progress: LessonProgressEntity)

    @Query("SELECT * FROM lesson_progress")
    fun observeAll(): Flow<List<LessonProgressEntity>>

    @Query("SELECT * FROM lesson_progress")
    suspend fun getAll(): List<LessonProgressEntity>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :lessonId")
    suspend fun get(lessonId: String): LessonProgressEntity?
}

@Dao
interface ReviewDao {
    @Upsert suspend fun upsertCard(card: ReviewCardEntity)
    @androidx.room.Insert suspend fun insertLog(log: ReviewLogEntity)

    @Query("SELECT * FROM review_cards WHERE itemId = :itemId")
    suspend fun getCard(itemId: String): ReviewCardEntity?

    @Query("SELECT * FROM review_cards WHERE due <= :now ORDER BY due LIMIT :limit")
    suspend fun dueCards(now: Long, limit: Int): List<ReviewCardEntity>

    @Query("SELECT COUNT(*) FROM review_cards WHERE due <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM review_cards
        JOIN items ON items.id = review_cards.itemId
        WHERE items.type = :type
        """
    )
    fun observeLearnedCount(type: String): Flow<Int>

    @Query("SELECT due FROM review_cards WHERE due < :until")
    fun observeDueBefore(until: Long): Flow<List<Long>>
}

@Dao
interface ActivityDao {
    @Upsert suspend fun upsert(day: DailyActivityEntity)

    @Query("SELECT * FROM daily_activity WHERE date = :date")
    suspend fun get(date: String): DailyActivityEntity?

    @Query("SELECT * FROM daily_activity ORDER BY date DESC")
    fun observeAll(): Flow<List<DailyActivityEntity>>
}

@Dao
interface ExamDao {
    @androidx.room.Insert suspend fun insert(result: MockExamResultEntity)

    @Query("SELECT * FROM mock_exam_results WHERE level = :level ORDER BY takenAt DESC")
    fun observeResults(level: String): Flow<List<MockExamResultEntity>>
}

@Dao
interface MetaDao {
    @Upsert suspend fun put(meta: ContentMetaEntity)

    @Query("SELECT value FROM content_meta WHERE `key` = :key")
    suspend fun get(key: String): String?
}
