package com.nihongo.app.data.repository

import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.db.ItemEntity
import com.nihongo.app.data.db.LessonEntity
import com.nihongo.app.data.db.LessonProgressEntity
import com.nihongo.app.domain.model.CourseUnit
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.Lesson
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.LessonState
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StageProgress
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.usecase.LessonUnlockPolicy
import com.nihongo.app.util.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CurriculumRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val time: TimeProvider,
) : CurriculumRepository {

    private val curriculumDao = db.curriculumDao()
    private val progressDao = db.progressDao()

    private val lessonsWithState: Flow<List<LessonWithState>> =
        combine(curriculumDao.observeLessons(), progressDao.observeAll()) { lessons, progress ->
            withStates(lessons, progress)
        }

    override fun observeUnits(): Flow<List<CourseUnit>> =
        combine(curriculumDao.observeUnits(), lessonsWithState) { units, lessons ->
            val byUnit = lessons.groupBy { it.lesson.unitId }
            units.map { u ->
                CourseUnit(
                    id = u.id,
                    stage = Stage.fromId(u.stage),
                    orderIndex = u.orderIndex,
                    title = u.title,
                    description = u.description,
                    lessons = byUnit[u.id].orEmpty().sortedBy { it.lesson.orderIndex },
                )
            }
        }

    override fun observeNextLesson(): Flow<LessonWithState?> =
        lessonsWithState.map { list -> list.firstOrNull { it.state == LessonState.AVAILABLE } }

    override fun observeStageProgress(): Flow<List<StageProgress>> =
        lessonsWithState.map { list ->
            Stage.entries.map { stage ->
                val ofStage = list.filter { it.lesson.stage == stage }
                StageProgress(stage, ofStage.count { it.state == LessonState.COMPLETED }, ofStage.size)
            }
        }

    override suspend fun getLesson(id: String): LessonWithState? {
        val all = withStates(curriculumDao.getLessons(), progressDao.getAll())
        return all.firstOrNull { it.lesson.id == id }
    }

    override suspend fun getLessonItems(lessonId: String): List<StudyItem> =
        db.itemDao().itemsForLesson(lessonId).map { it.toDomain(learned = false) }

    override suspend fun markLessonCompleted(lessonId: String, score: Int) {
        val previous = progressDao.get(lessonId)
        progressDao.upsert(
            LessonProgressEntity(
                lessonId = lessonId,
                completed = true,
                bestScore = maxOf(score, previous?.bestScore ?: 0),
                completedAt = previous?.completedAt ?: time.now(),
            )
        )
    }

    private fun withStates(lessons: List<LessonEntity>, progress: List<LessonProgressEntity>): List<LessonWithState> {
        val progressById = progress.associateBy { it.lessonId }
        val completed = progress.filter { it.completed }.mapTo(HashSet()) { it.lessonId }
        val states = LessonUnlockPolicy.compute(
            lessons.map { LessonUnlockPolicy.Entry(it.id, it.globalOrder, hasContent = it.itemCount > 0) },
            completed,
        )
        return lessons.map { e ->
            LessonWithState(
                lesson = e.toDomain(),
                state = states[e.id] ?: LessonState.LOCKED,
                bestScore = progressById[e.id]?.bestScore,
            )
        }
    }
}

internal fun LessonEntity.toDomain() = Lesson(
    id = id,
    unitId = unitId,
    stage = Stage.fromId(stage),
    orderIndex = orderIndex,
    globalOrder = globalOrder,
    kind = LessonKind.entries.firstOrNull { it.name == kind } ?: LessonKind.LESSON,
    title = title,
    explanation = explanation,
    itemCount = itemCount,
)

internal fun ItemEntity.toDomain(learned: Boolean) = StudyItem(
    id = id,
    type = ItemType.entries.firstOrNull { it.name == type } ?: ItemType.WORD,
    stage = Stage.fromId(stage),
    lessonId = lessonId,
    japanese = japanese,
    reading = reading,
    romaji = romaji,
    meaning = meaning,
    learned = learned,
)
