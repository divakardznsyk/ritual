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
    gymCheck()
}

fun gameCheck() {
    val day = java.time.LocalDate.of(2026, 12, 1)
    val logs = mutableMapOf(
        "sets:$day" to "x|10.0|10\nx|10.0|9", "water:$day" to "5000", "walked:$day" to "1", "runs:$day" to "2.0|15",
        "focus:$day" to "25", "did:$day" to "Q|a\nT|1\nT|2\nT|3\nT|4\nT|5\nT|6", "done:$day" to "Read 10 pages", "journal:$day" to " ",
    )
    // sets 40, water capped at the goal 120, steps 150, run 100; blank journal earns nothing; to-dos capped at 5; quests no longer pay
    assertEquals(listOf(410, 50, 0, 150), dayXp(day, 3000, 8000) { logs[it] }.toList())
    assertEquals(listOf(day), logDays(logs.keys + "bw:$day" + "swap:incline"))
    logs["adj:$day"] = "-100"
    val score = computeScore(listOf(60, 40, 40, 40), logs.keys, 3000, 8000) { logs[it] }
    assertEquals(1800 + 610 - 100, score.total)
    assertEquals(1, score.level)
    assertEquals(2, computeScore(listOf(70, 60, 60, 60), logs.keys, 3000, 8000) { logs[it] }.level)
    assertEquals(0, computeScore(listOf(0, 0, 0, 0), listOf("adj:$day"), 3000, 8000) { if (it == "adj:$day") "-500" else null }.total)

    val run = (1L..3L).map { day.minusDays(it) }.toSet() + (10L..14L).map { day.minusDays(it) }
    assertEquals(3 to 5, streaks(run, day))
    assertEquals(0 to 0, streaks(emptySet(), day))

    // a streak broken yesterday costs 300, scaled by difficulty, and only once the slide was earned the day before
    val past = mapOf("slide:${day.minusDays(1)}" to "1")
    assertEquals(-300, settleDay(day, 100) { past[it] })
    assertEquals(-600, settleDay(day, penaltyPercent("Hard", true)) { past[it] })
    assertEquals(0, settleDay(day, penaltyPercent("Hard", false)) { past[it] })
    assertEquals(0, settleDay(day, 100) { null })
    assertEquals(0, settleDay(day, 100) { past[it] ?: if (it == "slide:$day") "1" else null })

    check(awards(logs.keys, 2, 1) { logs[it] }.first().done)
    check(!awards(emptyList(), 1, 0) { null }.any { it.done })
}

fun gymCheck() {
    // December 2026: Saturdays are the 5th, 12th, 19th and 26th, so the 2nd and 4th are closed
    val sat = { d: Int -> java.time.LocalDate.of(2026, 12, d) }
    assertEquals(listOf(false, true, false, true), listOf(5, 12, 19, 26).map { gymClosed(sat(it)) })
    assertEquals(false, gymClosed(sat(12).plusDays(1)))
    val plan = week("1,2,3,4,6").keys
    assertEquals(java.time.DayOfWeek.SATURDAY, trainDay(plan, sat(5)))
    assertEquals(null, trainDay(plan, sat(12)))
    // the closed Saturday's workout moves to Sunday; an open Saturday's does not
    assertEquals(java.time.DayOfWeek.SATURDAY, trainDay(plan, sat(13)))
    assertEquals(null, trainDay(plan, sat(6)))
    assertEquals(java.time.DayOfWeek.SUNDAY, trainDay(week("1,2,3,4,7").keys, sat(13)))
    assertEquals(java.time.DayOfWeek.MONDAY, trainDay(plan, sat(14)))

    // machines first: machines, then dumbbells and bars, then home versions; never changes what is available
    val slot = SESSIONS.first { it.first == "Push" }.second.first { it.key == "incline" }
    val gym = setOf("db", "bb", "incline", "rack", "chestm", "smith", "cable")
    assertEquals("Incline_Dumbbell_Press", slot.pick(gym, null).id)
    assertEquals("Smith_Machine_Incline_Bench_Press", slot.pick(gym, null, true).id)
    assertEquals(slot.available(gym).map { it.id }.toSet(), slot.available(gym, true).map { it.id }.toSet())
    assertEquals("Incline_Dumbbell_Press", slot.pick(gym, "Incline_Dumbbell_Press", true).id)
    assertEquals("Incline_Push-Up", slot.pick(emptySet(), null, true).id)

    // with the whole gym ticked, no exercise appears twice in one session, in either order
    for (first in listOf(false, true)) SESSIONS.forEach { (name, slots) ->
        val ids = slots.map { it.pick(EQUIPMENT.map { e -> e.first }.toSet(), null, first).id }
        check(ids.size == ids.toSet().size) { "$name $ids" }
    }
    // this gym: no bench, cable or lat pulldown, so nothing in any session may need them, and no repeats
    val mine = MY_GYM.split(",").toSet()
    check(mine.all { k -> EQUIPMENT.any { it.first == k } })
    for (first in listOf(false, true)) SESSIONS.forEach { (name, slots) ->
        val picks = slots.map { it.pick(mine, null, first) }
        check(picks.map { it.id }.let { it.size == it.toSet().size }) { "$name ${picks.map { it.id }}" }
        check(picks.none { p -> p.needs.any { it in setOf("bench", "incline", "cable", "latpd", "row", "rack", "bb") } }) { "$name needs gear this gym lacks" }
    }
    // the sessions are long enough to be worth the trip
    check(SESSIONS.all { it.second.size >= 6 })
}
