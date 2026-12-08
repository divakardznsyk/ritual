package com.divakar.ritual

import java.time.LocalDate

/* The game layer: XP, levels, streaks and penalties. Pure Kotlin, so tests cover it. */

const val LEVEL_XP = 2500
const val POINT_XP = 1000

/** What each logged thing is worth. Tune the economy here. */
object Xp {
    const val SET = 20
    const val GLASS = 10
    const val STEPS = 150
    const val FOOD = 50
    const val KM = 50
    const val SLEEP = 100
    const val FOCUS_MINUTE = 2
    const val BREATH = 30
    const val JOURNAL = 100
    const val THANKS = 50
    const val HABIT = 50

    /** Things ticked off are written to "did:<date>" as "type|name". Type to (XP, pillar, daily cap). */
    val DID = mapOf("T" to Triple(20, 3, 5))
}

/** XP one day's logs earned, per pillar. Derived every time, so unticking something takes its XP back. */
fun dayXp(day: LocalDate, waterGoal: Int, stepGoal: Int, get: (String) -> String?): IntArray {
    fun number(k: String) = get("$k:$day")?.toIntOrNull() ?: 0
    fun list(k: String) = lines(get("$k:$day"))
    val km = list("runs").sumOf { it.substringBefore('|').toDoubleOrNull() ?: 0.0 }
    val body = minOf(list("sets").size, 30) * Xp.SET +
        number("water").coerceIn(0, maxOf(0, waterGoal)) / 250 * Xp.GLASS +
        (if (get("walked:$day") != null || number("steps") >= stepGoal) Xp.STEPS else 0) +
        (if (list("food").size >= 3) Xp.FOOD else 0) +
        minOf((km * Xp.KM).toInt(), 500) +
        (if (number("sleep") >= 420) Xp.SLEEP else 0)
    val wrote = !get("journal:$day").isNullOrBlank() || list("photos").isNotEmpty()
    val mind = minOf(number("focus"), 150) * Xp.FOCUS_MINUTE + minOf(number("breath"), 3) * Xp.BREATH + if (wrote) Xp.JOURNAL else 0
    val xp = intArrayOf(body, mind, if (list("thanks").isEmpty()) 0 else Xp.THANKS, list("done").size * Xp.HABIT)
    list("did").groupingBy { it.substringBefore('|') }.eachCount().forEach { (type, count) ->
        Xp.DID[type]?.let { (value, pillar, cap) -> xp[pillar] += value * minOf(count, cap) }
    }
    return xp
}

private val LOGS = setOf("sets", "water", "walked", "steps", "food", "runs", "sleep", "focus", "breath", "journal", "photos", "thanks", "done", "did", "adj")

/** Every date that has something logged. */
fun logDays(keys: Iterable<String>): List<LocalDate> = keys.mapNotNull { k ->
    if (k.substringBefore(':') !in LOGS) null else runCatching { LocalDate.parse(k.substringAfterLast(':')) }.getOrNull()
}.distinct().sorted()

class Score(base: List<Int>, val history: List<Pair<LocalDate, Int>>) {
    val total = history.lastOrNull()?.second ?: (base.sum() * 10)
    val level = total / LEVEL_XP + 1
}

fun baseStats(saved: String?): List<Int> = saved?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 } ?: List(4) { 40 }

fun computeScore(base: List<Int>, keys: Iterable<String>, waterGoal: Int, stepGoal: Int, get: (String) -> String?): Score {
    var total = base.sum() * 10
    val history = logDays(keys).map { day ->
        total = maxOf(0, total + dayXp(day, waterGoal, stepGoal, get).sum() + (get("adj:$day")?.toIntOrNull() ?: 0))
        day to total
    }
    return Score(base, history)
}

/** The current run (today may still be open) and the longest ever. */
fun streaks(days: Set<LocalDate>, today: LocalDate): Pair<Int, Int> {
    var d = if (today in days) today else today.minusDays(1)
    var current = 0
    while (d in days) { current++; d = d.minusDays(1) }
    val best = days.filter { it.minusDays(1) !in days }.maxOfOrNull { first ->
        generateSequence(first) { it.plusDays(1) }.takeWhile { it in days }.count()
    } ?: 0
    return current to best
}

fun penaltyPercent(difficulty: String?, enabled: Boolean) =
    if (!enabled) 0 else when (difficulty) { "Easy" -> 50; "Hard" -> 200; else -> 100 }

/** What a finished day costs: a slide earned the day before and missed today breaks the streak. */
fun settleDay(day: LocalDate, percent: Int, get: (String) -> String?): Int =
    if (get("slide:${day.minusDays(1)}") != null && get("slide:$day") == null) -300 * percent / 100 else 0

class Award(val name: String, val how: String, val value: Int, val goal: Int) {
    val done get() = value >= goal
}

fun awards(keys: Iterable<String>, level: Int, bestStreak: Int, get: (String) -> String?): List<Award> {
    fun all(prefix: String) = keys.filter { it.startsWith("$prefix:") }.flatMap { lines(get(it)) }
    val sets = all("sets").size
    return listOf(
        Award("First rep", "Log your first set", sets, 1),
        Award("Hundred sets", "Log 100 sets", sets, 100),
        Award("Five hundred sets", "Log 500 sets", sets, 500),
        Award("Seven slides", "Complete 7 days in a row", bestStreak, 7),
        Award("Thirty slides", "Complete 30 days in a row", bestStreak, 30),
        Award("Level 5", "Reach level 5", level, 5),
        Award("Level 20", "Reach level 20", level, 20),
        Award("Fuelled", "Log food on 14 days", keys.count { it.startsWith("food:") && lines(get(it)).size >= 3 }, 14),
        Award("On paper", "Write in the journal on 14 days", keys.count { it.startsWith("journal:") }, 14),
    )
}
