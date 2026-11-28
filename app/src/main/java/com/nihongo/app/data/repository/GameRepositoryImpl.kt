package com.nihongo.app.data.repository

import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.domain.game.PlayerStats
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.GameRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val activity: ActivityRepository,
    private val curriculum: CurriculumRepository,
) : GameRepository {

    override fun observeStats(): Flow<PlayerStats> {
        val review = db.reviewDao()
        val learned = combine(
            review.observeLearnedCount(ItemType.KANA.name),
            db.itemDao().observeCount(ItemType.KANA.name),
            review.observeLearnedCount(ItemType.WORD.name),
            review.observeLearnedCount(ItemType.KANJI.name),
            review.observeLearnedCount(ItemType.GRAMMAR.name),
        ) { kana, kanaTotal, words, kanji, grammar -> listOf(kana, kanaTotal, words, kanji, grammar) }
        val streaks = combine(activity.observeStreak(), activity.observeLongestStreak(), activity.observeTotalXp(), review.observeLogCount()) { s, l, xp, r ->
            listOf(s, l, xp, r)
        }
        val lessons = combine(db.progressDao().observeAll(), curriculum.observeStageProgress(), db.examDao().observeAll()) { progress, stages, exams ->
            Triple(progress, stages, exams)
        }
        return combine(learned, streaks, lessons) { l, s, (progress, stages, exams) ->
            fun done(stage: Stage) = stages.firstOrNull { it.stage == stage }?.let { it.totalLessons > 0 && it.completedLessons == it.totalLessons } ?: false
            PlayerStats(
                lessonsCompleted = progress.count { it.completed },
                perfectLessons = progress.count { it.completed && it.bestScore >= 100 },
                kanaLearned = l[0],
                kanaTotal = l[1],
                wordsLearned = l[2],
                kanjiLearned = l[3],
                grammarLearned = l[4],
                streak = s[0],
                longestStreak = s[1],
                totalXp = s[2],
                reviews = s[3],
                examsPassed = exams.filter { it.passed }.mapTo(HashSet()) { Stage.fromId(it.level).shortRu },
                hiraganaDone = done(Stage.HIRAGANA),
                katakanaDone = done(Stage.KATAKANA),
            )
        }
    }
}
