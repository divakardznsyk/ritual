package com.divakar.ritual

import java.time.LocalDate

/* The game layer: XP, stats, streaks, penalties and the start quiz. Pure Kotlin, so tests cover it. */

val PILLARS = listOf("Body", "Mind", "Soul", "Grit")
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
    val DID = mapOf(
        "Q" to Triple(200, 2, 3), "B" to Triple(100, 2, 3), "K" to Triple(300, 2, 3),
        "L" to Triple(100, 1, 3), "M" to Triple(150, 1, 2),
        "T" to Triple(20, 3, 5), "C" to Triple(150, 3, 3), "U" to Triple(50, 3, 3),
    )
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

class Score(private val base: List<Int>, private val xp: List<Int>, private val adjusted: Int, val history: List<Pair<LocalDate, Int>>) {
    val total = history.lastOrNull()?.second ?: (base.sum() * 10)
    val level = total / LEVEL_XP + 1
    /** 0–100 for the radar: where the quiz put you, plus one point per 200 XP earned there. */
    fun stat(i: Int) = (base[i] + (xp[i] + if (i == 3) adjusted else 0) / 200).coerceIn(0, 100)
}

fun baseStats(saved: String?): List<Int> = saved?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 } ?: List(4) { 40 }

fun computeScore(base: List<Int>, keys: Iterable<String>, waterGoal: Int, stepGoal: Int, get: (String) -> String?): Score {
    val xp = IntArray(4)
    var adjusted = 0
    var total = base.sum() * 10
    val history = logDays(keys).map { day ->
        val earned = dayXp(day, waterGoal, stepGoal, get)
        val adj = get("adj:$day")?.toIntOrNull() ?: 0
        for (i in 0..3) xp[i] += earned[i]
        adjusted += adj
        total = maxOf(0, total + earned.sum() + adj)
        day to total
    }
    return Score(base, xp.toList(), adjusted, history)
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

fun daysDone(from: LocalDate, to: LocalDate, hit: (LocalDate) -> Boolean) =
    generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.count(hit)

/** Something started: H habit, B hobby, V vice being quit, C challenge. */
data class Pledge(val kind: String, val name: String, val since: LocalDate, val paused: Boolean = false) {
    fun line() = "$kind|$name|$since|${if (paused) 1 else 0}"
}

fun pledges(s: String?) = lines(s).mapNotNull { l ->
    val a = l.split("|")
    val since = a.getOrNull(2)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    if (a.size == 4 && since != null) Pledge(a[0], a[1], since, a[3] == "1") else null
}

fun penaltyPercent(difficulty: String?, enabled: Boolean) =
    if (!enabled) 0 else when (difficulty) { "Easy" -> 50; "Hard" -> 200; else -> 100 }

const val RELAPSE_COST = 200

/** What a finished day adds or costs: clean days on a quit plan pay, broken streaks charge. */
fun settleDay(day: LocalDate, pledged: List<Pledge>, percent: Int, get: (String) -> String?): Int {
    fun slide(d: LocalDate) = get("slide:$d") != null
    fun done(d: LocalDate) = lines(get("done:$d"))
    val active = pledged.filter { !it.paused && it.since < day }
    val clean = active.count { it.kind == "V" } * 40
    var lost = if (slide(day.minusDays(1)) && !slide(day)) 300 else 0
    // A habit keeps charging for up to a week of missed days, then stops piling on
    lost += active.count { h -> h.kind == "H" && h.name !in done(day) && (1L..7L).any { h.name in done(day.minusDays(it)) } } * 30
    return clean - lost * percent / 100
}

/** Foreground milliseconds per package, from (package/activity, resumed?, time) events in time order. */
fun foreground(events: List<Triple<String, Boolean, Long>>, now: Long): Map<String, Long> {
    val open = HashMap<String, Long>()
    val total = HashMap<String, Long>()
    fun close(key: String, at: Long) {
        val from = open.remove(key) ?: return
        val app = key.substringBefore('/')
        total[app] = (total[app] ?: 0L) + (at - from)
    }
    events.forEach { (key, resumed, at) -> if (resumed) open.putIfAbsent(key, at) else close(key, at) }
    open.keys.toList().forEach { close(it, now) }
    return total
}

class Question(val id: String, val ask: String, val options: List<String>, val pillar: Int = -1, val scores: List<Int> = emptyList())

// Every scored question offers a good, a middle and a low answer
val QUIZ = listOf(
    Question("goal", "What matters most right now?", listOf("Build muscle", "Get leaner", "Sleep better", "Feel better overall")),
    Question("active", "How active is a normal week?", listOf("Very active", "Somewhat active", "Mostly sitting"), 0, listOf(30, 15, 0)),
    Question("sleep", "How much do you sleep?", listOf("7 hours or more", "About 6 hours", "Less than 6 hours"), 0, listOf(25, 10, 0)),
    Question("focus", "How is your focus?", listOf("Sharp", "It comes and goes", "Easily pulled away"), 1, listOf(40, 20, 5)),
    Question("calm", "How do you handle stress?", listOf("Pretty well", "Depends on the day", "It builds up"), 1, listOf(20, 10, 0)),
    Question("outside", "How often do you try something new?", listOf("Often", "Now and then", "Rarely, but I'd like to"), 2, listOf(35, 20, 5)),
    Question("people", "How much time do you get with people?", listOf("Plenty", "Some", "Less than I'd like"), 2, listOf(25, 15, 5)),
    Question("follow", "When you start something, you…", listOf("Usually finish it", "Finish some things", "Often start over"), 3, listOf(40, 20, 5)),
    Question("vice", "Anything you want to cut back?", listOf("Nothing right now", "Doomscrolling", "Junk food", "Smoking or vaping", "Late nights")),
    Question("time", "Time you can give each day?", listOf("10 minutes", "20 minutes", "40 minutes or more")),
    Question("tone", "How should reminders sound?", listOf("Positive", "Stoic", "Harsh", "No reminders")),
    Question("level", "Pick a difficulty", listOf("Easy", "Medium", "Hard")),
)

/** Starting stats. A skipped question counts as its middle answer. */
fun startStats(answer: (String) -> Int?): List<Int> = List(4) { pillar ->
    (40 + QUIZ.filter { it.pillar == pillar }.sumOf { q -> q.scores.getOrElse(answer(q.id) ?: 1) { 0 } }).coerceIn(0, 100)
}

/** A short day-one plan: habits for the weak spots, plus a quit plan and a hobby where they fit. */
fun recommend(answer: (String) -> Int?): List<Pair<String, String>> {
    val habits = buildList {
        if ((answer("sleep") ?: 0) > 0) add("Screen off 30 min before bed")
        if (answer("active") == 2) add("Walk after dinner")
        when (answer("goal")) {
            0 -> add("Protein with every meal")
            1 -> add("Log every meal")
            2 -> add("Same bedtime every night")
        }
        if (answer("focus") == 2) add("25 minutes of focused work")
        if (answer("calm") == 2) add("5 minutes of slow breathing")
        add("Make your bed")
    }
    val time = (answer("time") ?: 1).coerceIn(0, 2)
    val plan = habits.distinct().take(time + 1).map { "H" to it }.toMutableList()
    val vice = answer("vice") ?: 0
    if (vice > 0) QUIZ.first { it.id == "vice" }.options.getOrNull(vice)?.let { plan += "V" to it }
    if (time > 0) plan += "B" to if (answer("outside") == 2) "Photography walk" else "Sketching"
    return plan
}

class Award(val name: String, val how: String, val value: Int, val goal: Int) {
    val done get() = value >= goal
}

fun awards(keys: Iterable<String>, level: Int, bestStreak: Int, today: LocalDate, get: (String) -> String?): List<Award> {
    fun all(prefix: String) = keys.filter { it.startsWith("$prefix:") }.flatMap { lines(get(it)) }
    val did = all("did").groupingBy { it.substringBefore('|') }.eachCount()
    fun count(type: String) = did[type] ?: 0
    val pledged = pledges(get("pledges"))
    val habit = pledged.filter { it.kind == "H" }.maxOfOrNull { h -> daysDone(h.since, today) { h.name in lines(get("done:$it")) } } ?: 0
    val clean = pledged.filter { it.kind == "V" && !it.paused }.maxOfOrNull { java.time.temporal.ChronoUnit.DAYS.between(it.since, today).toInt() } ?: 0
    val sets = all("sets").size
    return listOf(
        Award("First rep", "Log your first set", sets, 1),
        Award("Hundred sets", "Log 100 sets", sets, 100),
        Award("Seven slides", "Complete 7 days in a row", bestStreak, 7),
        Award("Thirty slides", "Complete 30 days in a row", bestStreak, 30),
        Award("Level 5", "Reach level 5", level, 5),
        Award("Level 20", "Reach level 20", level, 20),
        Award("Out the door", "Finish 10 side quests", count("Q"), 10),
        Award("Student", "Read 10 lessons or book ideas", count("L"), 10),
        Award("Habit built", "Do one habit on 22 days", habit, 22),
        Award("Ninety clean", "Stay 90 days off a vice", clean, 90),
        Award("Challenger", "Complete 30 challenge days", count("C"), 30),
        Award("On paper", "Write in the journal on 14 days", keys.count { it.startsWith("journal:") }, 14),
        Award("Deep work", "Focus for 600 minutes", keys.filter { it.startsWith("focus:") }.sumOf { get(it)?.toIntOrNull() ?: 0 }, 600),
        Award("Road runner", "Run 50 km", all("runs").sumOf { it.substringBefore('|').toDoubleOrNull() ?: 0.0 }.toInt(), 50),
        Award("Bucket tipped", "Tick off 5 bucket list items", count("K"), 5),
    )
}
