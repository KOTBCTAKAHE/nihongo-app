package com.nihongo.app.data.repository

import androidx.room.withTransaction
import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.db.LessonProgressEntity
import com.nihongo.app.data.db.MockExamResultEntity
import com.nihongo.app.data.db.ReviewLogEntity
import com.nihongo.app.domain.exam.ExamResult
import com.nihongo.app.domain.exam.ExamSection
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.LessonState
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.ExamContent
import com.nihongo.app.domain.repository.ExamRecord
import com.nihongo.app.domain.repository.LessonContent
import com.nihongo.app.domain.repository.StudyRepository
import com.nihongo.app.domain.srs.Fsrs
import com.nihongo.app.domain.srs.Rating
import com.nihongo.app.domain.srs.SrsCard
import com.nihongo.app.util.TimeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StudyRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val curriculum: CurriculumRepository,
    private val activity: ActivityRepository,
    private val fsrs: Fsrs,
    private val time: TimeProvider,
    private val gameState: com.nihongo.app.domain.repository.GameStateRepository,
) : StudyRepository {

    private val poolCache = HashMap<Stage, List<StudyItem>>()

    private suspend fun pool(stage: Stage): List<StudyItem> =
        poolCache[stage] ?: db.itemDao().itemsOfStage(stage.name).map { it.toDomain() }.also { poolCache[stage] = it }

    override suspend fun loadLesson(lessonId: String): LessonContent? = withContext(Dispatchers.IO) {
        val lesson = curriculum.getLesson(lessonId) ?: return@withContext null
        val dao = db.itemDao()
        val entities = if (lesson.lesson.kind == LessonKind.REVIEW) {
            lesson.lesson.payload.reviewOf.chunked(500).flatMap { dao.itemsByIds(it) }
        } else {
            dao.itemsForLesson(lessonId)
        }
        val items = entities.map { e -> e.toDomain(examples = dao.examplesFor(e.id)) }
        LessonContent(lesson, items, pool(lesson.lesson.stage))
    }

    override suspend fun finishLesson(
        content: LessonContent,
        mistakes: Set<String>,
        score: Int,
        passed: Boolean,
        durationMs: Long,
        answered: Int,
        correct: Int,
        xp: Int,
        listening: Int,
    ) = withContext(Dispatchers.IO) {
        val now = time.now()
        val lessonId = content.lesson.lesson.id
        db.withTransaction {
            val reviewDao = db.reviewDao()
            if (passed) {
                val prev = db.progressDao().get(lessonId)
                db.progressDao().upsert(
                    LessonProgressEntity(
                        lessonId = lessonId,
                        completed = true,
                        bestScore = maxOf(score, prev?.bestScore ?: 0),
                        completedAt = prev?.completedAt ?: now,
                    )
                )
            }
            // Элементы урока становятся карточками SRS. Ошибки сразу получают «Не помню» → в повторение.
            for (item in content.items) {
                val existing = reviewDao.getCard(item.id)?.toDomain()
                val wrong = item.id in mistakes
                when {
                    existing == null && wrong -> {
                        val out = fsrs.review(SrsCard(item.id), Rating.AGAIN, now)
                        reviewDao.upsertCard(out.card.toEntity())
                        reviewDao.insertLog(ReviewLogEntity(0, item.id, Rating.AGAIN.value, 0, now, 0.0, 0, 0))
                    }
                    existing == null && passed && content.lesson.lesson.kind == LessonKind.LESSON ->
                        reviewDao.upsertCard(SrsCard(item.id, due = now).toEntity())
                    existing != null && wrong && existing.state != com.nihongo.app.domain.srs.CardState.NEW -> {
                        val out = fsrs.review(existing, Rating.AGAIN, now)
                        reviewDao.upsertCard(out.card.toEntity())
                        reviewDao.insertLog(
                            ReviewLogEntity(0, item.id, Rating.AGAIN.value, existing.state.value, now, out.elapsedDays, 0, 0)
                        )
                    }
                }
            }
        }
        activity.addStudy(
            seconds = durationMs / 1000, correct = correct, answered = answered, xp = xp,
            lessons = if (passed) 1 else 0, perfect = if (passed && score >= 100) 1 else 0, listening = listening,
        )
    }

    override suspend fun loadExam(stage: Stage): ExamContent = withContext(Dispatchers.IO) {
        val items = pool(stage)
        val passages = db.curriculumDao().lessonsOfKind(stage.name, LessonKind.READING.name)
            .mapNotNull { it.toDomain().payload.reading }
        ExamContent(items, passages)
    }

    override suspend fun saveExam(
        lessonId: String,
        stage: Stage,
        result: ExamResult,
        durationMs: Long,
        answered: Int,
        correct: Int,
    ) = withContext(Dispatchers.IO) {
        db.examDao().insert(
            MockExamResultEntity(
                level = stage.name,
                takenAt = time.now(),
                vocabulary = result.sectionScores[ExamSection.VOCABULARY] ?: 0,
                grammar = result.sectionScores[ExamSection.GRAMMAR] ?: 0,
                reading = result.sectionScores[ExamSection.READING] ?: 0,
                listening = result.sectionScores[ExamSection.LISTENING] ?: 0,
                total = result.total,
                passed = result.passed,
            )
        )
        if (result.passed) {
            val l = curriculum.getLesson(lessonId)
            if (l != null && l.state != LessonState.LOCKED) curriculum.markLessonCompleted(lessonId, result.total)
        }
        val xp = com.nihongo.app.domain.game.Xp.EXAM_ATTEMPT + if (result.passed) com.nihongo.app.domain.game.Xp.EXAM_PASSED else 0
        activity.addStudy(seconds = durationMs / 1000, correct = correct, answered = answered, xp = xp)
    }

    override fun observeExamResults(): Flow<List<ExamRecord>> = db.examDao().observeAll().map { list ->
        list.map { ExamRecord(it.level, it.takenAt, it.vocabulary, it.grammar, it.reading, it.listening, it.total, it.passed) }
    }

    override suspend fun practiceItems(): List<StudyItem> = withContext(Dispatchers.IO) {
        val ids = db.reviewDao().allCards().map { it.itemId }
        val learned = ids.chunked(500).flatMap { db.itemDao().itemsByIds(it) }.map { it.toDomain(learned = true) }
            .filter { it.type != com.nihongo.app.domain.model.ItemType.GRAMMAR && it.japanese.length <= 6 }
        if (learned.size >= 8) learned
        else learned + pool(Stage.HIRAGANA).filter { it.type == com.nihongo.app.domain.model.ItemType.KANA && it.japanese.length == 1 }
            .filter { k -> learned.none { it.id == k.id } }
    }

    override suspend fun kanjiAlbum(): List<Pair<StudyItem, Double?>> = withContext(Dispatchers.IO) {
        val cards = db.reviewDao().allCards().associateBy { it.itemId }
        (pool(Stage.N5) + pool(Stage.N4)).filter { it.type == com.nihongo.app.domain.model.ItemType.KANJI }
            .map { it to cards[it.id]?.takeIf { c -> c.state != 0 }?.stability }
    }

    override suspend fun rewardGame(xp: Int, coins: Int, seconds: Long, correct: Int, answered: Int) {
        activity.addStudy(seconds = seconds, correct = correct, answered = answered, xp = xp)
        gameState.addReward(com.nihongo.app.domain.game.Reward(coins, 0, 0))
    }

    override suspend fun itemDetails(id: String): StudyItem? = withContext(Dispatchers.IO) {
        val dao = db.itemDao()
        dao.item(id)?.let { it.toDomain(learned = db.reviewDao().getCard(id) != null, examples = dao.examplesFor(id)) }
    }
}
