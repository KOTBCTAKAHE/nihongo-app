package com.nihongo.app.data.db

import androidx.room.Dao
import androidx.room.Insert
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

    @Query("SELECT * FROM lessons WHERE stage = :stage AND kind = :kind ORDER BY globalOrder")
    suspend fun lessonsOfKind(stage: String, kind: String): List<LessonEntity>
}

@Dao
interface ItemDao {
    @Upsert suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM items")
    suspend fun clearItems()

    @Query("DELETE FROM examples")
    suspend fun clearExamples()

    @Insert
    suspend fun insertExamples(examples: List<ExampleEntity>)

    @Query("SELECT * FROM items WHERE lessonId = :lessonId ORDER BY orderIndex")
    suspend fun itemsForLesson(lessonId: String): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id IN (:ids)")
    suspend fun itemsByIds(ids: List<String>): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun item(id: String): ItemEntity?

    @Query("SELECT * FROM items WHERE stage = :stage")
    suspend fun itemsOfStage(stage: String): List<ItemEntity>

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

    @Query(
        """
        SELECT items.lessonId AS lessonId, COUNT(*) AS total,
               SUM(CASE WHEN review_cards.state >= 2 THEN 1 ELSE 0 END) AS reviewed
        FROM items LEFT JOIN review_cards ON review_cards.itemId = items.id
        WHERE items.lessonId IS NOT NULL
        GROUP BY items.lessonId
        """
    )
    fun observeConsolidation(): Flow<List<LessonConsolidation>>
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

    @Query("DELETE FROM lesson_progress")
    suspend fun clear()

    @Insert suspend fun insertAll(list: List<LessonProgressEntity>)
}

@Dao
interface ReviewDao {
    @Upsert suspend fun upsertCard(card: ReviewCardEntity)
    @Insert suspend fun insertLog(log: ReviewLogEntity)

    @Query("SELECT * FROM review_cards WHERE itemId = :itemId")
    suspend fun getCard(itemId: String): ReviewCardEntity?

    @Query("SELECT * FROM review_cards WHERE state != 0 AND due <= :now ORDER BY due LIMIT :limit")
    suspend fun dueReviews(now: Long, limit: Int): List<ReviewCardEntity>

    @Query("SELECT * FROM review_cards WHERE state = 0 ORDER BY due LIMIT :limit")
    suspend fun newCards(limit: Int): List<ReviewCardEntity>

    @Query("SELECT COUNT(*) FROM review_cards WHERE state != 0 AND due <= :now")
    fun observeDueReviewCount(now: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM review_cards WHERE state = 0")
    fun observeNewCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM review_logs WHERE stateBefore = 0 AND reviewedAt >= :since")
    fun observeIntroducedSince(since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM review_logs WHERE stateBefore = 0 AND reviewedAt >= :since")
    suspend fun introducedSince(since: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM review_cards
        JOIN items ON items.id = review_cards.itemId
        WHERE items.type = :type
        """
    )
    fun observeLearnedCount(type: String): Flow<Int>

    @Query("SELECT due FROM review_cards WHERE state != 0 AND due < :until")
    fun observeDueBefore(until: Long): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM review_logs")
    fun observeLogCount(): Flow<Int>

    @Query("SELECT * FROM review_cards") suspend fun allCards(): List<ReviewCardEntity>
    @Query("SELECT * FROM review_logs") suspend fun allLogs(): List<ReviewLogEntity>
    @Query("DELETE FROM review_cards") suspend fun clearCards()
    @Query("DELETE FROM review_logs") suspend fun clearLogs()
    @Insert suspend fun insertCards(list: List<ReviewCardEntity>)
    @Insert suspend fun insertLogs(list: List<ReviewLogEntity>)
}

@Dao
interface ActivityDao {
    @Upsert suspend fun upsert(day: DailyActivityEntity)

    @Query("SELECT * FROM daily_activity WHERE date = :date")
    suspend fun get(date: String): DailyActivityEntity?

    @Query("SELECT * FROM daily_activity ORDER BY date DESC")
    fun observeAll(): Flow<List<DailyActivityEntity>>

    @Query("SELECT COALESCE(SUM(xp), 0) FROM daily_activity")
    fun observeTotalXp(): Flow<Int>

    @Query("SELECT * FROM daily_activity") suspend fun getAll(): List<DailyActivityEntity>
    @Query("DELETE FROM daily_activity") suspend fun clear()
    @Insert suspend fun insertAll(list: List<DailyActivityEntity>)
}

@Dao
interface ExamDao {
    @Insert suspend fun insert(result: MockExamResultEntity)

    @Query("SELECT * FROM mock_exam_results ORDER BY takenAt DESC")
    fun observeAll(): Flow<List<MockExamResultEntity>>

    @Query("SELECT * FROM mock_exam_results") suspend fun getAll(): List<MockExamResultEntity>
    @Query("DELETE FROM mock_exam_results") suspend fun clear()
    @Insert suspend fun insertAll(list: List<MockExamResultEntity>)
}

@Dao
interface MetaDao {
    @Upsert suspend fun put(meta: ContentMetaEntity)

    @Query("SELECT value FROM content_meta WHERE `key` = :key")
    suspend fun get(key: String): String?
}
