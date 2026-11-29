package com.nihongo.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nihongo.app.domain.game.League
import com.nihongo.app.domain.game.Outfit
import com.nihongo.app.domain.game.Reward
import com.nihongo.app.domain.game.StreakFreeze
import com.nihongo.app.domain.repository.GameState
import com.nihongo.app.domain.repository.GameStateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Игровое состояние (монеты, заморозки, наряды, задания, лига, рекорды) в DataStore. */
@Singleton
class DataStoreGameStateRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : GameStateRepository {

    private object K {
        val COINS = intPreferencesKey("g_coins")
        val FREEZES = intPreferencesKey("g_freezes")
        val FROZEN = stringSetPreferencesKey("g_frozen_days")
        val OWNED = stringSetPreferencesKey("g_outfits")
        val EQUIPPED = stringPreferencesKey("g_equipped")
        val CLAIMED = stringSetPreferencesKey("g_claimed")
        val LEAGUE = stringPreferencesKey("g_league")
        val LEAGUE_WEEK = stringPreferencesKey("g_league_week")
        val LEAGUE_MSG = stringPreferencesKey("g_league_msg")
        val BEST = stringSetPreferencesKey("g_best") // "game=score"
    }

    override val state: Flow<GameState> = dataStore.data.map { p ->
        GameState(
            coins = p[K.COINS] ?: 0,
            freezes = p[K.FREEZES] ?: 0,
            frozenDays = p[K.FROZEN].orEmpty().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet(),
            owned = p[K.OWNED].orEmpty().mapNotNull { n -> Outfit.entries.firstOrNull { it.name == n } }.toSet() + Outfit.NONE,
            equipped = Outfit.entries.firstOrNull { it.name == p[K.EQUIPPED] } ?: Outfit.NONE,
            claimed = p[K.CLAIMED].orEmpty(),
            league = League.entries.firstOrNull { it.name == p[K.LEAGUE] } ?: League.BRONZE,
            leagueWeek = p[K.LEAGUE_WEEK]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            lastLeagueMessage = p[K.LEAGUE_MSG],
            best = p[K.BEST].orEmpty().mapNotNull { e ->
                val (g, v) = e.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
                v.toIntOrNull()?.let { g to it }
            }.toMap(),
        )
    }

    override suspend fun addReward(reward: Reward) {
        dataStore.edit {
            it[K.COINS] = (it[K.COINS] ?: 0) + reward.coins
            it[K.FREEZES] = ((it[K.FREEZES] ?: 0) + reward.freezes).coerceAtMost(StreakFreeze.MAX_OWNED)
        }
    }

    override suspend fun buyFreeze(): Boolean {
        var ok = false
        dataStore.edit {
            val coins = it[K.COINS] ?: 0
            val f = it[K.FREEZES] ?: 0
            if (coins >= StreakFreeze.PRICE && f < StreakFreeze.MAX_OWNED) {
                it[K.COINS] = coins - StreakFreeze.PRICE
                it[K.FREEZES] = f + 1
                ok = true
            }
        }
        return ok
    }

    override suspend fun buyOutfit(outfit: Outfit): Boolean {
        var ok = false
        dataStore.edit {
            val owned = it[K.OWNED].orEmpty()
            val coins = it[K.COINS] ?: 0
            if (outfit.name in owned) {
                ok = true
            } else if (coins >= outfit.price) {
                it[K.COINS] = coins - outfit.price
                it[K.OWNED] = owned + outfit.name
                it[K.EQUIPPED] = outfit.name
                ok = true
            }
        }
        return ok
    }

    override suspend fun equip(outfit: Outfit) {
        dataStore.edit {
            if (outfit.price == 0) it[K.OWNED] = it[K.OWNED].orEmpty() + outfit.name
            it[K.EQUIPPED] = outfit.name
        }
    }

    override suspend fun claimQuest(key: String): Boolean {
        var ok = false
        dataStore.edit {
            val c = it[K.CLAIMED].orEmpty()
            if (key !in c) {
                // храним только последние ~30 ключей
                it[K.CLAIMED] = (c + key).sorted().takeLast(30).toSet()
                ok = true
            }
        }
        return ok
    }

    override suspend fun setFreezeState(frozen: Set<LocalDate>, freezes: Int) {
        dataStore.edit {
            it[K.FROZEN] = frozen.map { d -> d.toString() }.toSet()
            it[K.FREEZES] = freezes
        }
    }

    override suspend fun setLeague(league: League, week: LocalDate, message: String?) {
        dataStore.edit {
            it[K.LEAGUE] = league.name
            it[K.LEAGUE_WEEK] = week.toString()
            if (message != null) it[K.LEAGUE_MSG] = message
        }
    }

    override suspend fun clearLeagueMessage() {
        dataStore.edit { it.remove(K.LEAGUE_MSG) }
    }

    override suspend fun recordBest(game: String, score: Int): Boolean {
        var record = false
        dataStore.edit {
            val map = it[K.BEST].orEmpty().associate { e -> e.substringBefore("=") to (e.substringAfter("=").toIntOrNull() ?: 0) }
            if (score > (map[game] ?: 0)) {
                record = true
                it[K.BEST] = (map + (game to score)).map { (g, v) -> "$g=$v" }.toSet()
            }
        }
        return record
    }
}
