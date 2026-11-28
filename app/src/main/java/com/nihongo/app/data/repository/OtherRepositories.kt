package com.nihongo.app.data.repository

import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.db.DailyActivityEntity
import com.nihongo.app.domain.model.DayActivity
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.DictionaryRepository
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.domain.usecase.StreakCalculator
import com.nihongo.app.util.TimeProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReviewRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val time: TimeProvider,
) : ReviewRepository {

    /** Тикер раз в минуту, чтобы счётчик «к повторению» обновлялся со временем. */
    private val minuteTicker: Flow<Long> = flow {
        while (true) {
            emit(time.now())
            delay(60_000)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeDueCount(): Flow<Int> =
        minuteTicker.flatMapLatest { now -> db.reviewDao().observeDueCount(now) }

    override fun observeLearnedCount(type: ItemType): Flow<Int> =
        db.reviewDao().observeLearnedCount(type.name)
}

@Singleton
class DictionaryRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
) : DictionaryRepository {

    override fun search(query: String, onlyLearned: Boolean): Flow<List<StudyItem>> =
        db.itemDao().search(query.trim().lowercase(), onlyLearned).map { rows ->
            rows.map { it.item.toDomain(it.learned) }
        }

    override fun observeTotalCount(type: ItemType): Flow<Int> = db.itemDao().observeCount(type.name)
}

@Singleton
class ActivityRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
) : ActivityRepository {

    override fun observeActivity(): Flow<List<DayActivity>> =
        db.activityDao().observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeStreak(): Flow<Int> =
        combine(db.activityDao().observeAll(), settings.settings) { days, s ->
            val met = days.filter { d ->
                when (s.goalType) {
                    GoalType.MINUTES -> d.studySeconds >= s.goalValue * 60L
                    GoalType.CARDS -> d.reviews + d.newItems >= s.goalValue
                }
            }.mapTo(HashSet()) { LocalDate.parse(it.date) }
            StreakCalculator.currentStreak(met, time.today())
        }

    override fun observeToday(): Flow<DayActivity> =
        db.activityDao().observeAll().map { list ->
            val today = time.today().toString()
            list.firstOrNull { it.date == today }?.toDomain() ?: DayActivity(today, 0, 0, 0, 0, 0)
        }

    private fun DailyActivityEntity.toDomain() =
        DayActivity(date, studySeconds, reviews, newItems, correct, answered)
}
