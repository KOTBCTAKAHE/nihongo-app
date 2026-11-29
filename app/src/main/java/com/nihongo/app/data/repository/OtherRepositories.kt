package com.nihongo.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.nihongo.app.data.content.ContentJson
import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.db.DailyActivityEntity
import com.nihongo.app.data.db.ReviewLogEntity
import com.nihongo.app.domain.model.DayActivity
import com.nihongo.app.domain.model.GoalType
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.DictionaryRepository
import com.nihongo.app.domain.repository.ReviewEntry
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.domain.repository.StrokeRepository
import com.nihongo.app.domain.srs.CardState
import com.nihongo.app.domain.srs.Fsrs
import com.nihongo.app.domain.srs.Rating
import com.nihongo.app.domain.srs.ReviewQueue
import com.nihongo.app.domain.srs.SrsCard
import com.nihongo.app.domain.usecase.StreakCalculator
import com.nihongo.app.util.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReviewRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val fsrs: Fsrs,
    private val settings: SettingsRepository,
    private val activity: ActivityRepository,
    private val time: TimeProvider,
) : ReviewRepository {

    private val dao = db.reviewDao()

    /** Тикер раз в минуту, чтобы счётчики обновлялись со временем. */
    private val minuteTicker: Flow<Long> = flow {
        while (true) {
            emit(time.now())
            delay(60_000)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeDueCount(): Flow<Int> = minuteTicker.flatMapLatest { now ->
        combine(
            dao.observeDueReviewCount(now),
            dao.observeNewCount(),
            dao.observeIntroducedSince(time.startOfToday()),
            settings.settings,
        ) { due, fresh, introduced, s -> due + minOf(fresh, ReviewQueue.newLeft(s.newItemsPerDay, introduced)) }
    }

    override fun observeLearnedCount(type: ItemType): Flow<Int> = dao.observeLearnedCount(type.name)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeNewToday(): Flow<Int> =
        minuteTicker.flatMapLatest { dao.observeIntroducedSince(time.startOfToday()) }

    override fun observeForecast(): Flow<IntArray> {
        val until = time.today().plusDays(7).atStartOfDay(time.zone()).toInstant().toEpochMilli()
        return dao.observeDueBefore(until).map { ReviewQueue.forecast(it, time.today(), time.zone()) }
    }

    override suspend fun buildQueue(): List<ReviewEntry> = withContext(Dispatchers.IO) {
        val s = settings.settings.first()
        val due = dao.dueReviews(time.now(), 500).map { it.toDomain() }
        val fresh = dao.newCards(200).map { it.toDomain() }
        val introduced = dao.introducedSince(time.startOfToday())
        val cards = ReviewQueue.build(due, fresh, s.newItemsPerDay, introduced)
        val items = db.itemDao().itemsByIds(cards.map { it.itemId }).associateBy { it.id }
        cards.mapNotNull { c -> items[c.itemId]?.let { ReviewEntry(c, it.toDomain(learned = true)) } }
    }

    override suspend fun rate(entry: ReviewEntry, rating: Rating, durationMs: Long): SrsCard = withContext(Dispatchers.IO) {
        val now = time.now()
        val outcome = fsrs.review(entry.card, rating, now)
        db.withTransaction {
            dao.upsertCard(outcome.card.toEntity())
            dao.insertLog(
                ReviewLogEntity(
                    itemId = entry.card.itemId,
                    rating = rating.value,
                    stateBefore = entry.card.state.value,
                    reviewedAt = now,
                    elapsedDays = outcome.elapsedDays,
                    scheduledDays = outcome.card.scheduledDays,
                    durationMs = durationMs,
                )
            )
        }
        activity.addStudy(
            seconds = (durationMs / 1000).coerceAtMost(120),
            reviews = 1,
            newItems = if (entry.card.state == CardState.NEW) 1 else 0,
            correct = if (rating != Rating.AGAIN) 1 else 0,
            answered = 1,
            xp = if (rating == Rating.AGAIN) com.nihongo.app.domain.game.Xp.REVIEW_AGAIN else com.nihongo.app.domain.game.Xp.REVIEW_CARD,
        )
        outcome.card
    }

    override fun preview(card: SrsCard): Map<Rating, Long> = fsrs.preview(card, time.now())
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
    private val gameState: com.nihongo.app.domain.repository.GameStateRepository,
    private val time: TimeProvider,
) : ActivityRepository {

    private val mutex = Mutex()

    override fun observeActivity(): Flow<List<DayActivity>> =
        db.activityDao().observeAll().map { list -> list.map { it.toDomain() } }

    /** Дни с выполненной целью + замороженные дни (заморозка серии). */
    private fun goalDays(): Flow<Set<LocalDate>> =
        combine(db.activityDao().observeAll(), settings.settings, gameState.state) { days, s, g ->
            days.filter { d -> metGoal(d, s.goalType, s.goalValue) }.mapTo(HashSet()) { LocalDate.parse(it.date) } + g.frozenDays
        }

    override fun observeMetDays(): Flow<Set<LocalDate>> =
        combine(db.activityDao().observeAll(), settings.settings) { days, s ->
            days.filter { d -> metGoal(d, s.goalType, s.goalValue) }.mapTo(HashSet()) { LocalDate.parse(it.date) }
        }

    override fun observeStreak(): Flow<Int> = goalDays().map { StreakCalculator.currentStreak(it, time.today()) }

    override fun observeLongestStreak(): Flow<Int> = goalDays().map { StreakCalculator.longestStreak(it) }

    override fun observeToday(): Flow<DayActivity> =
        db.activityDao().observeAll().map { list ->
            val today = time.today().toString()
            list.firstOrNull { it.date == today }?.toDomain() ?: DayActivity(today, 0, 0, 0, 0, 0)
        }

    override fun observeTotalXp(): Flow<Int> = db.activityDao().observeTotalXp()

    override fun observeWeekXp(): Flow<IntArray> = db.activityDao().observeAll().map { days ->
        val today = time.today()
        IntArray(7) { i -> days.firstOrNull { it.date == today.minusDays((6 - i).toLong()).toString() }?.xp ?: 0 }
    }

    override suspend fun addStudy(
        seconds: Long, reviews: Int, newItems: Int, correct: Int, answered: Int, xp: Int,
        lessons: Int, perfect: Int, listening: Int,
    ) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val date = time.today().toString()
                val cur = db.activityDao().get(date) ?: DailyActivityEntity(date, 0, 0, 0, 0, 0)
                db.activityDao().upsert(
                    cur.copy(
                        studySeconds = cur.studySeconds + seconds.coerceAtLeast(0),
                        reviews = cur.reviews + reviews,
                        newItems = cur.newItems + newItems,
                        correct = cur.correct + correct,
                        answered = cur.answered + answered,
                        xp = cur.xp + xp,
                        lessons = cur.lessons + lessons,
                        perfect = cur.perfect + perfect,
                        listening = cur.listening + listening,
                    )
                )
            }
        }
    }

    override suspend fun isGoalMetToday(): Boolean {
        val s = settings.settings.first()
        val d = db.activityDao().get(time.today().toString()) ?: return false
        return metGoal(d, s.goalType, s.goalValue)
    }

    private fun metGoal(d: DailyActivityEntity, type: GoalType, value: Int) = when (type) {
        GoalType.MINUTES -> d.studySeconds >= value * 60L
        GoalType.CARDS -> d.reviews + d.newItems >= value
    }

    private fun DailyActivityEntity.toDomain() =
        DayActivity(date, studySeconds, reviews, newItems, correct, answered, xp, lessons, perfect, listening)
}

/** Порядок черт из assets/content/strokes.json (KanjiVG), загружается лениво один раз. */
@Singleton
class AssetStrokeRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : StrokeRepository {

    private val mutex = Mutex()
    private var cache: Map<String, List<String>>? = null

    override suspend fun strokes(character: String): List<String>? = load()[character]

    private suspend fun load(): Map<String, List<String>> = mutex.withLock {
        cache ?: withContext(Dispatchers.IO) {
            val text = context.assets.open("content/strokes.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            ContentJson.decodeFromString(MapSerializer(String.serializer(), ListSerializer(String.serializer())), text)
        }.also { cache = it }
    }
}
