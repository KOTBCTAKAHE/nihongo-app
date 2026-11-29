package com.nihongo.app.data.repository

import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.db.LessonEntity
import com.nihongo.app.data.db.LessonProgressEntity
import com.nihongo.app.domain.model.CourseUnit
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CurriculumRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val time: TimeProvider,
    private val settings: com.nihongo.app.domain.repository.SettingsRepository,
) : CurriculumRepository {

    private val curriculumDao = db.curriculumDao()
    private val progressDao = db.progressDao()

    /** Тикер раз в 10 минут: чтобы после полуночи снова открылись уроки. */
    private val ticker = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(time.today())
            kotlinx.coroutines.delay(10 * 60_000L)
        }
    }.kotlinx_distinct()

    private val lessonsWithState: Flow<List<LessonWithState>> =
        combine(
            curriculumDao.observeLessons(),
            progressDao.observeAll(),
            db.itemDao().observeConsolidation(),
            settings.settings,
            ticker,
        ) { lessons, progress, consolidation, s, _ ->
            withStates(lessons, progress, consolidation, s)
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
        lessonsWithState.map { list ->
            list.firstOrNull { it.state == LessonState.AVAILABLE }
                ?: list.firstOrNull { it.state == LessonState.NEEDS_REVIEW || it.state == LessonState.TOMORROW }
        }

    override fun observeStageProgress(): Flow<List<StageProgress>> =
        lessonsWithState.map { list ->
            Stage.entries.map { stage ->
                val ofStage = list.filter { it.lesson.stage == stage }
                StageProgress(stage, ofStage.count { it.state == LessonState.COMPLETED }, ofStage.size)
            }
        }

    override suspend fun getLesson(id: String): LessonWithState? =
        lessonsWithState.first().firstOrNull { it.lesson.id == id }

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

    private fun withStates(
        lessons: List<LessonEntity>,
        progress: List<LessonProgressEntity>,
        consolidation: List<com.nihongo.app.data.db.LessonConsolidation>,
        s: com.nihongo.app.domain.model.UserSettings,
    ): List<LessonWithState> {
        val progressById = progress.associateBy { it.lessonId }
        val completed = progress.filter { it.completed }.mapTo(HashSet()) { it.lessonId }
        val consolidated = consolidation.associate { it.lessonId to (it.reviewed >= it.total) }
        val kindById = lessons.associate { it.id to it.kind }
        val startOfToday = time.startOfToday()
        val completedToday = progress.count {
            it.completed && (it.completedAt ?: 0) >= startOfToday && kindById[it.lessonId] == com.nihongo.app.domain.model.LessonKind.LESSON.name
        }
        val lastKatakana = lessons.filter { it.stage == com.nihongo.app.domain.model.Stage.KATAKANA.name }.maxByOrNull { it.globalOrder }?.id
        val states = LessonUnlockPolicy.compute(
            lessons.map {
                val isLesson = it.kind == com.nihongo.app.domain.model.LessonKind.LESSON.name
                LessonUnlockPolicy.Entry(
                    id = it.id,
                    globalOrder = it.globalOrder,
                    hasContent = it.itemCount > 0,
                    track = if (it.stage == com.nihongo.app.domain.model.Stage.TRAVEL.name) TRAVEL_TRACK else LessonUnlockPolicy.MAIN,
                    isNew = isLesson,
                    consolidated = !isLesson || (consolidated[it.id] ?: true),
                )
            },
            completed,
            LessonUnlockPolicy.Pacing(s.guidedPacing, s.lessonsPerDay, completedToday),
            prerequisites = lastKatakana?.let { mapOf(TRAVEL_TRACK to it) } ?: emptyMap(),
        )
        return lessons.map { e ->
            LessonWithState(
                lesson = e.toDomain(),
                state = states[e.id] ?: LessonState.LOCKED,
                bestScore = progressById[e.id]?.bestScore,
            )
        }
    }

    private companion object {
        const val TRAVEL_TRACK = "travel"
    }
}

private fun <T> Flow<T>.kotlinx_distinct(): Flow<T> = this.distinctUntilChanged()

