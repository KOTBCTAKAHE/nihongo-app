package com.nihongo.app.domain.game

import com.nihongo.app.domain.model.DayActivity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.random.Random

/** Сердечки: ошибки в уроке отнимают жизни. */
object Hearts {
    const val MAX = 5
}

// ---------------- Сундуки ----------------

enum class ChestKind(val emoji: String, val titleRu: String) {
    WOOD("🧰", "Деревянный сундук"),
    SILVER("🎁", "Серебряный сундук"),
    GOLD("👑", "Золотой сундук"),
}

data class Reward(val coins: Int, val xp: Int, val freezes: Int) {
    val isEmpty: Boolean get() = coins == 0 && xp == 0 && freezes == 0
}

object Chests {
    fun open(kind: ChestKind, random: Random): Reward {
        val (coinRange, xpRange, freezeChance) = when (kind) {
            ChestKind.WOOD -> Triple(5..20, 0..10, 0.03)
            ChestKind.SILVER -> Triple(20..45, 10..25, 0.10)
            ChestKind.GOLD -> Triple(50..100, 25..50, 0.30)
        }
        return Reward(
            coins = random.nextInt(coinRange.first, coinRange.last + 1),
            xp = random.nextInt(xpRange.first, xpRange.last + 1),
            freezes = if (random.nextDouble() < freezeChance) 1 else 0,
        )
    }

    /** Сундук за урок: чем лучше результат, тем ценнее. */
    fun forLesson(score: Int): ChestKind = when {
        score >= 100 -> ChestKind.GOLD
        score >= 80 -> ChestKind.SILVER
        else -> ChestKind.WOOD
    }
}

// ---------------- Заморозка серии ----------------

object StreakFreeze {
    const val PRICE = 200
    const val MAX_OWNED = 3

    /**
     * Если вчера цель не выполнена, но серия была и есть заморозка — «замораживаем» вчерашний день.
     * Возвращает новые замороженные дни и сколько заморозок осталось.
     */
    fun apply(metDays: Set<LocalDate>, frozen: Set<LocalDate>, today: LocalDate, owned: Int): Pair<Set<LocalDate>, Int> {
        if (owned <= 0) return frozen to owned
        val yesterday = today.minusDays(1)
        val counted = metDays + frozen
        if (yesterday in counted) return frozen to owned
        val dayBefore = today.minusDays(2)
        if (dayBefore !in counted) return frozen to owned // серии не было — нечего спасать
        return (frozen + yesterday) to owned - 1
    }
}

// ---------------- Ежедневные задания ----------------

enum class QuestMetric { LESSONS, XP, REVIEWS, PERFECT, MINUTES, LISTENING, CORRECT }

data class Quest(val id: String, val emoji: String, val title: String, val metric: QuestMetric, val target: Int) {
    fun progress(day: DayActivity): Int = when (metric) {
        QuestMetric.LESSONS -> day.lessons
        QuestMetric.XP -> day.xp
        QuestMetric.REVIEWS -> day.reviews
        QuestMetric.PERFECT -> day.perfect
        QuestMetric.MINUTES -> (day.studySeconds / 60).toInt()
        QuestMetric.LISTENING -> day.listening
        QuestMetric.CORRECT -> day.correct
    }.coerceAtMost(target)

    fun done(day: DayActivity) = progress(day) >= target
}

object Quests {
    private val pool = listOf(
        Quest("lessons2", "📘", "Пройдите 2 урока", QuestMetric.LESSONS, 2),
        Quest("lessons3", "📚", "Пройдите 3 урока", QuestMetric.LESSONS, 3),
        Quest("xp50", "⭐", "Наберите 50 XP", QuestMetric.XP, 50),
        Quest("xp100", "🌟", "Наберите 100 XP", QuestMetric.XP, 100),
        Quest("reviews15", "🧠", "Повторите 15 карточек", QuestMetric.REVIEWS, 15),
        Quest("reviews30", "🔁", "Повторите 30 карточек", QuestMetric.REVIEWS, 30),
        Quest("perfect1", "💯", "Пройдите урок без ошибок", QuestMetric.PERFECT, 1),
        Quest("minutes10", "⏱️", "Занимайтесь 10 минут", QuestMetric.MINUTES, 10),
        Quest("listen8", "🎧", "Выполните 8 заданий на слух", QuestMetric.LISTENING, 8),
        Quest("correct40", "✅", "Дайте 40 верных ответов", QuestMetric.CORRECT, 40),
    )

    /** Три задания на день — одинаковые весь день (зерно = дата). */
    fun forDay(date: LocalDate): List<Quest> {
        val r = Random(date.toEpochDay())
        val picked = mutableListOf<Quest>()
        val shuffled = pool.shuffled(r)
        for (q in shuffled) {
            if (picked.none { it.metric == q.metric }) picked += q
            if (picked.size == 3) break
        }
        return picked
    }

    fun claimKey(date: LocalDate, quest: Quest) = "$date:${quest.id}"
}

// ---------------- Лига ----------------

enum class League(val emoji: String, val titleRu: String) {
    BRONZE("🥉", "Бронзовая"),
    SILVER("🥈", "Серебряная"),
    GOLD("🥇", "Золотая"),
    SAPPHIRE("💎", "Сапфировая"),
    RUBY("❤️‍🔥", "Рубиновая"),
    EMERALD("💚", "Изумрудная"),
    AMETHYST("🔮", "Аметистовая"),
    PEARL("🦪", "Жемчужная"),
    OBSIDIAN("🖤", "Обсидиановая"),
    DIAMOND("👑", "Бриллиантовая");

    fun up() = entries.getOrElse(ordinal + 1) { this }
    fun down() = entries.getOrElse(ordinal - 1) { this }
}

data class LeagueEntry(val name: String, val avatar: String, val xp: Int, val isUser: Boolean)

object LeagueTable {
    const val SIZE = 15
    const val PROMOTE = 3
    const val DEMOTE = 3

    private val names = listOf(
        "Юки", "Хана", "Кэнта", "Саша", "Мария", "Тимур", "Аюми", "Рин", "Дима", "Сора", "Аня", "Рю", "Лена",
        "Харуто", "Миша", "Каэдэ", "Оля", "Рэн", "Иван", "Мэй", "Нико", "Таро", "Катя", "Ая", "Глеб",
    )
    private val avatars = listOf("🦊", "🐼", "🐱", "🐶", "🐸", "🐧", "🦉", "🐯", "🐰", "🐨", "🐵", "🦄", "🐙", "🐻")

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * Таблица недели: боты набирают XP пропорционально прошедшей части недели.
     * [elapsed] — доля недели 0..1.
     */
    fun table(weekStart: LocalDate, league: League, userXp: Int, elapsed: Double, userName: String = "Вы"): List<LeagueEntry> {
        val r = Random(weekStart.toEpochDay() * 31 + league.ordinal)
        val scale = 1.0 + league.ordinal * 0.35
        val bots = (0 until SIZE - 1).map { i ->
            val weekly = (r.nextInt(40, 600) * scale).toInt()
            val pace = 0.75 + r.nextDouble() * 0.5
            val xp = (weekly * (elapsed * pace).coerceIn(0.0, 1.0)).toInt()
            LeagueEntry(names[(abs(weekStart.toEpochDay().toInt()) + i * 7) % names.size], avatars[(i * 5 + league.ordinal) % avatars.size], xp, false)
        }
        return (bots + LeagueEntry(userName, "🍙", userXp, true)).sortedByDescending { it.xp }
    }

    /** Итог прошлой недели: место пользователя → новая лига. */
    fun resultLeague(league: League, place: Int): League = when {
        place <= PROMOTE -> league.up()
        place > SIZE - DEMOTE -> league.down()
        else -> league
    }
}

// ---------------- Наряды маскота ----------------

enum class Outfit(val emoji: String, val titleRu: String, val price: Int, val unlockLevel: Int) {
    NONE("🍙", "Без наряда", 0, 1),
    HACHIMAKI("🎌", "Повязка хатимаки", 0, 3),
    SAKURA("🌸", "Цветок сакуры", 150, 1),
    GLASSES("🤓", "Очки отличника", 200, 1),
    CAT_EARS("🐱", "Кошачьи ушки", 300, 1),
    STRAW_HAT("👒", "Соломенная шляпа", 400, 5),
    HEADPHONES("🎧", "Наушники", 450, 6),
    CROWN("👑", "Корона", 800, 10),
    KABUTO("⛩️", "Шлем самурая", 1200, 15),
}

// ---------------- Альбом кандзи ----------------

enum class Rarity(val titleRu: String) { LOCKED("Не изучен"), COMMON("Обычный"), RARE("Редкий"), GOLD("Золотой") }

object KanjiRarity {
    fun of(learned: Boolean, stabilityDays: Double): Rarity = when {
        !learned -> Rarity.LOCKED
        stabilityDays >= 30 -> Rarity.GOLD
        stabilityDays >= 7 -> Rarity.RARE
        else -> Rarity.COMMON
    }
}
