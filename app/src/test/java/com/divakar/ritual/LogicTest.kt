package com.divakar.ritual

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class LogicTest {
    @Test fun logic() = selfCheck(File("src/main/assets/ex"))
}

fun selfCheck(assets: File) {
    val all = SESSIONS.flatMap { it.second }
    assertEquals((1..5).map { java.time.DayOfWeek.of(it) }, gymDays(null).toList())
    assertEquals(gymDays(null), gymDays("1,1,9"))
    // every slot works with an empty gym, and every exercise has a photo
    all.forEach { it.pick(emptySet(), null) }
    val names = File(assets.parentFile, "exercises.json").readText()
    (all.flatMap { s -> s.options.map { it.id } } + EQUIPMENT.map { it.third }).forEach {
        check(File(assets, "$it.jpg").exists()) { it }
        check(names.contains("\"$it\":{")) { "no name or steps for $it" }
    }
    val last = List(3) { SetLog("x", 10f, 10) }
    assertEquals(12.5f, suggestKg(last, 3, 10))
    assertEquals(10f, suggestKg(last.take(2), 3, 10))
    assertEquals(null, suggestKg(emptyList(), 3, 10))
    gymCheck()
}

fun gymCheck() {
    // December 2026: Saturdays are the 5th, 12th, 19th and 26th, so the 2nd and 4th are closed
    val sat = { d: Int -> java.time.LocalDate.of(2026, 12, d) }
    assertEquals(listOf(false, true, false, true), listOf(5, 12, 19, 26).map { gymClosed(sat(it)) })
    assertEquals(false, gymClosed(sat(12).plusDays(1)))
    val plan = gymDays("1,2,3,4,6")
    assertEquals(java.time.DayOfWeek.SATURDAY, trainDay(plan, sat(5)))
    assertEquals(null, trainDay(plan, sat(12)))
    // the closed Saturday's workout moves to Sunday; an open Saturday's does not
    assertEquals(java.time.DayOfWeek.SATURDAY, trainDay(plan, sat(13)))
    assertEquals(null, trainDay(plan, sat(6)))
    assertEquals(java.time.DayOfWeek.SUNDAY, trainDay(gymDays("1,2,3,4,7"), sat(13)))
    assertEquals(java.time.DayOfWeek.MONDAY, trainDay(plan, sat(14)))

    // machines first: machines, then dumbbells and bars, then home versions; never changes what is available
    val slot = SESSIONS.first { it.first == "Chest, triceps and abs" }.second.first { it.key == "incline" }
    val gym = setOf("db", "bb", "incline", "rack", "chestm", "smith", "cable")
    assertEquals("Incline_Dumbbell_Press", slot.pick(gym, null).id)
    assertEquals("Smith_Machine_Incline_Bench_Press", slot.pick(gym, null, true).id)
    assertEquals(slot.available(gym).map { it.id }.toSet(), slot.available(gym, true).map { it.id }.toSet())
    assertEquals("Incline_Dumbbell_Press", slot.pick(gym, "Incline_Dumbbell_Press", true).id)
    assertEquals("Incline_Push-Up", slot.pick(emptySet(), null, true).id)

    // with the whole gym ticked, no exercise appears twice in one session, in either order
    for (first in listOf(false, true)) SESSIONS.forEach { (name, slots) ->
        val ids = pickDay(slots, EQUIPMENT.map { e -> e.first }.toSet(), { null }, first).map { it.second.id }
        check(ids.size == ids.toSet().size) { "$name $ids" }
    }
    // this gym: no bench, cable or lat pulldown, so nothing in any session may need them, and no repeats
    val mine = "legext,legcurl,curlm,chestm,pullup,pecdeck,shoulderm,legpress,calfm,abm,smith,db,bike,treadmill,rower,stepper".split(",").toSet()
    check(mine.all { k -> EQUIPMENT.any { it.first == k } })
    for (first in listOf(false, true)) SESSIONS.forEach { (name, slots) ->
        val picks = pickDay(slots, mine, { null }, first).map { it.second }
        check(picks.map { it.id }.let { it.size == it.toSet().size }) { "$name ${picks.map { it.id }}" }
        check(picks.none { p -> p.needs.any { it in setOf("bench", "incline", "cable", "latpd", "row", "rack", "bb") } }) { "$name needs gear this gym lacks" }
    }
    // a thin gym must not repeat an exercise either: nothing ticked, dumbbells only, dumbbells and a leg press
    for (have in listOf(emptySet(), setOf("db"), setOf("db", "legpress"))) for (first in listOf(false, true)) SESSIONS.forEach { (name, slots) ->
        val ids = pickDay(slots, have, { null }, first).map { it.second.id }
        check(ids.size == ids.toSet().size) { "$have $name $ids" }
    }
    // 6 or 7 lifts of 2 sets each plus one cardio finisher, and every slot key is unique so a swap never leaks into another session
    check(SESSIONS.all { it.second.size in 7..8 && it.second.last().unit == "minutes" && it.second.dropLast(1).all { s -> s.sets == 2 && s.high <= 20 } })
    check(SESSIONS.flatMap { it.second }.map { it.key }.let { it.size == it.toSet().size })

    slideCheck()
    // cardio rotates through walk, sprints and bike on this gym, and always has something on an empty one
    val cardio = SESSIONS.first().second.last()
    check((0..2).map { cardio.pick(mine, null, false, emptySet(), it).id }.toSet().size == 3)
    check(cardio.pick(emptySet(), null, false, emptySet(), 5).needs.isEmpty())
}

fun slideCheck() {
    val d = { n: Int -> java.time.LocalDate.of(2026, 12, n) } // Mon 21, Wed 23, Fri 25; Sat 19 is open and not a gym day
    val days = gymDays(null)
    // Tuesday's session (1) was missed after Monday's (0): Wednesday does it, and the rest follows, wrapping after 5
    val done = mapOf(d(21) to 0)
    assertEquals(listOf(1, 2, 3, 4), listOf(23, 24, 25, 28).map { sessionIndex(done, d(23), d(it), days) })
    assertEquals(0, sessionIndex(done, d(23), d(29), days))
    // already trained today: today keeps its session, tomorrow moves on
    assertEquals(listOf(1, 2), listOf(23, 24).map { sessionIndex(done + (d(23) to 1), d(23), d(it), days) })
    // nothing logged yet starts at session 0
    assertEquals(0, sessionIndex(emptyMap(), d(21), d(21), days))
    // training on a day off (Saturday) still moves the next gym day on
    assertEquals(4, sessionIndex(mapOf(d(19) to 3), d(19), d(21), days))
    assertEquals(d(23), dateOf(java.time.DayOfWeek.WEDNESDAY, d(23), days))
    assertEquals(d(28), dateOf(java.time.DayOfWeek.MONDAY, d(23), days))
    // the closed Saturday's session runs on Sunday the 13th, which counts as today
    assertEquals(d(13), dateOf(java.time.DayOfWeek.SATURDAY, d(13), gymDays("1,2,3,4,6")))
}
