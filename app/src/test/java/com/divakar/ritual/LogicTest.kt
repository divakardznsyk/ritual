package com.divakar.ritual

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class LogicTest {
    @Test fun logic() = selfCheck(File("src/main/assets/ex"))
}

fun selfCheck(assets: File) {
    assertEquals(Targets(2550, 90, 70, 390), targets(50f, 168, 20))
    val all = SESSIONS.flatMap { it.second }
    assertEquals((1..5).map { java.time.DayOfWeek.of(it) }, week(null).keys.toList())
    assertEquals(week(null), week("1,1,9"))
    assertEquals("Upper and core", week("1,2,3,4,7")[java.time.DayOfWeek.SUNDAY]?.first)
    assertEquals(true, tryNextModel(504))
    assertEquals(false, tryNextModel(403))
    // every slot works with an empty gym, and every exercise has a photo
    all.forEach { it.pick(emptySet(), null) }
    (all.flatMap { s -> s.options.map { it.id } } + EQUIPMENT.map { it.third }).forEach {
        check(File(assets, "$it.jpg").exists()) { it }
    }
    val last = List(3) { SetLog("x", 10f, 10) }
    assertEquals(12.5f, suggestKg(last, 3, 10))
    assertEquals(10f, suggestKg(last.take(2), 3, 10))
    assertEquals(null, suggestKg(emptyList(), 3, 10))
    assertEquals(FOODS, foods(FOODS.joinToString("\n") { it.line() }))
    val lunch = FOODS[0].copy(meal = "Lunch")
    assertEquals(listOf(lunch), foods(lunch.line()))
    assertEquals(FOODS.size, FOODS.distinctBy { it.name }.size)
    assertEquals("Lunch", mealAt(13))
    assertEquals(Food("Muesli, 50 g", 190, 5, 33, 4), portion("Muesli", 50, 380.0, 10.0, 66.0, 8.0))
    assertEquals(null, portion("x", 0, 100.0, 1.0, 1.0, 1.0))
    assertEquals(null, portion("x", 50, Double.NaN, 1.0, 1.0, 1.0))
    assertEquals(false, slideEarned(listOf("a"), emptyList(), 3000, 3000, 0, 0))
    assertEquals(true, slideEarned(listOf("a"), listOf("a"), 3000, 3000, 7, 10))
    gameCheck()
}

fun gameCheck() {
    val day = java.time.LocalDate.of(2026, 12, 1)
    val logs = mutableMapOf(
        "sets:$day" to "x|10.0|10\nx|10.0|9", "water:$day" to "5000", "walked:$day" to "1", "runs:$day" to "2.0|15",
        "focus:$day" to "25", "did:$day" to "Q|a\nT|1\nT|2\nT|3\nT|4\nT|5\nT|6", "done:$day" to "Read 10 pages", "journal:$day" to " ",
    )
    // sets 40, water capped at the goal 120, steps 150, run 100; blank journal earns nothing; to-dos capped at 5
    assertEquals(listOf(410, 50, 200, 150), dayXp(day, 3000, 8000) { logs[it] }.toList())
    assertEquals(listOf(day), logDays(logs.keys + "bw:$day" + "swap:incline"))
    logs["adj:$day"] = "-100"
    val score = computeScore(listOf(60, 40, 40, 40), logs.keys, 3000, 8000) { logs[it] }
    assertEquals(1800 + 810 - 100, score.total)
    assertEquals(2, score.level)
    assertEquals(62, score.stat(0))
    assertEquals(0, computeScore(listOf(0, 0, 0, 0), listOf("adj:$day"), 3000, 8000) { if (it == "adj:$day") "-500" else null }.total)

    val run = (1L..3L).map { day.minusDays(it) }.toSet() + (10L..14L).map { day.minusDays(it) }
    assertEquals(3 to 5, streaks(run, day))
    assertEquals(0 to 0, streaks(emptySet(), day))

    val habit = Pledge("H", "Read", day.minusDays(9))
    val vice = Pledge("V", "Late nights", day.minusDays(9))
    assertEquals(listOf(habit, vice.copy(paused = true)), pledges(habit.line() + "\n" + vice.copy(paused = true).line() + "\njunk"))
    val past = mapOf("slide:${day.minusDays(1)}" to "1", "done:${day.minusDays(2)}" to "Read")
    assertEquals(40 - 330, settleDay(day, listOf(habit, vice), 100) { past[it] })
    assertEquals(40, settleDay(day, listOf(habit, vice), penaltyPercent("Hard", false)) { past[it] })
    assertEquals(0, settleDay(day, listOf(habit.copy(paused = true)), 100) { null })

    assertEquals(mapOf("a" to 30L, "b" to 5L), foreground(listOf(Triple("a/x", true, 0L), Triple("a/x", false, 30L), Triple("b/y", false, 40L), Triple("b/y", true, 45L)), 50L))

    assertEquals(listOf(95, 100, 100, 80), startStats { 0 })
    assertEquals(listOf(40, 45, 50, 45), startStats { 2 })
    val plan = recommend { mapOf("vice" to 1, "time" to 0, "sleep" to 2)[it] }
    assertEquals(listOf("H" to "Screen off 30 min before bed", "V" to "Doomscrolling"), plan)
    // everything the quiz can recommend exists in the catalogs
    for (goal in 0..3) for (level in 0..2) for (vice in 0..4) recommend { q -> when (q) { "goal" -> goal; "vice" -> vice; else -> level } }.forEach { (kind, name) ->
        check(name in when (kind) { "H" -> HABITS; "V" -> VICES; else -> HOBBIES }) { name }
    }
    listOf(QUESTS, HABITS, HOBBIES, VICES, LESSONS.map { it.title } + BOOKS.map { it.title }, CHALLENGES.map { it.name }).forEach {
        assertEquals(it.size, it.toSet().size)
        check(it.none { name -> '|' in name || ':' in name }) { it }
    }
    check(awards(logs.keys, 2, 1, day) { logs[it] }.first().done)
}
