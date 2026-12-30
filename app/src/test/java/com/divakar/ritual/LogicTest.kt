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
    assertEquals(setOf(java.time.DayOfWeek.MONDAY), gymDays("1,1,9"))
    assertEquals(6, gymDays("1,2,3,4,5,6").size)
    assertEquals(gymDays(null), gymDays("x,0"))
    // the split's sets scale with how many days a week you train
    assertEquals(PLANNED.getValue("Chest"), weekPlan("Chest", SESSIONS.size))
    assertEquals(PLANNED.getValue("Chest") * 3 / 2, weekPlan("Chest", 6))
    // every slot works with an empty gym, and every exercise has a photo
    all.forEach { it.pick(emptySet(), null) }
    val names = File(assets.parentFile, "exercises.json").readText()
    (all.flatMap { s -> s.options.map { it.id } } + EQUIPMENT.map { it.third }).forEach {
        check(File(assets, "$it.jpg").exists()) { it }
        check(names.contains("\"$it\":{")) { "no name or steps for $it" }
    }
    nextCheck()
    recordCheck()
    gymCheck()
}

fun gymCheck() {
    // December 2026: Saturdays are the 5th, 12th, 19th and 26th, so the 2nd and 4th are closed
    val sat = { d: Int -> java.time.LocalDate.of(2026, 12, d) }
    assertEquals(listOf(false, true, false, true), listOf(5, 12, 19, 26).map { gymClosed(sat(it)) })
    assertEquals(false, gymClosed(sat(12).plusDays(1)))
    val plan = gymDays("1,2,3,6")
    assertEquals(java.time.DayOfWeek.SATURDAY, trainDay(plan, sat(5)))
    assertEquals(null, trainDay(plan, sat(12)))
    // the closed Saturday's workout moves to Sunday; an open Saturday's does not
    assertEquals(java.time.DayOfWeek.SATURDAY, trainDay(plan, sat(13)))
    assertEquals(null, trainDay(plan, sat(6)))
    assertEquals(java.time.DayOfWeek.SUNDAY, trainDay(gymDays("1,2,3,7"), sat(13)))
    assertEquals(java.time.DayOfWeek.MONDAY, trainDay(plan, sat(14)))

    // machines first: machines, then dumbbells and bars, then home versions; never changes what is available
    val slot = SESSIONS.first { it.first == "Upper body" }.second.first { it.key == "incline" }
    val gym = setOf("db", "bb", "incline", "rack", "chestm", "smith", "cable")
    assertEquals("Incline_Dumbbell_Press", slot.pick(gym, null).id)
    // the routine's own exercise stays first even with machines first; the setting only orders the stand-ins
    assertEquals("Incline_Dumbbell_Press", slot.pick(gym, null, true).id)
    val standIns = Slot("t", 2, 6, 12, listOf(Option("X", setOf("rack")), Option("A", setOf("bb")), Option("C", setOf("cable"))))
    assertEquals("A", standIns.pick(setOf("bb", "cable"), null).id)
    assertEquals("C", standIns.pick(setOf("bb", "cable"), null, true).id)
    assertEquals(slot.available(gym).map { it.id }.toSet(), slot.available(gym, true).map { it.id }.toSet())
    assertEquals("Smith_Machine_Incline_Bench_Press", slot.pick(gym - "db", null).id)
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
    // one session per gym day; every lift is 2 sets within a 20-rep cap; only the last day ends in cardio
    check(SESSIONS.size == 4 && SESSIONS.all { (_, l) -> l.filter { it.unit == "reps" }.all { s -> s.sets == 2 && s.high <= 20 && s.muscle in MUSCLES } })
    check(SESSIONS.map { it.second.last().unit == "minutes" } == listOf(false, false, false, true))
    check(SESSIONS.flatMap { it.second }.map { it.key }.let { it.size == it.toSet().size })

    slideCheck()
    // cardio rotates through walk, sprints and bike on this gym, and always has something on an empty one
    val cardio = SESSIONS.last().second.last()
    check((0..2).map { cardio.pick(mine, null, false, emptySet(), it).id }.toSet().size == 3)
    check(cardio.pick(emptySet(), null, false, emptySet(), 5).needs.isEmpty())
}

fun slideCheck() {
    val d = { n: Int -> java.time.LocalDate.of(2026, 12, n) } // Mon 21, Wed 23; Sat 19 is open and not a gym day
    val days = gymDays("1,2,3,4")
    // Tuesday's session (1) was missed after Monday's (0): Wednesday does it, and the rest follows, wrapping after 4
    val done = mapOf(d(21) to 0)
    assertEquals(listOf(1, 2, 3, 0), listOf(23, 24, 28, 29).map { sessionIndex(done, d(23), d(it), days) })
    // already trained today: today keeps its session, tomorrow moves on
    assertEquals(listOf(1, 2), listOf(23, 24).map { sessionIndex(done + (d(23) to 1), d(23), d(it), days) })
    // nothing logged yet starts at session 0
    assertEquals(0, sessionIndex(emptyMap(), d(21), d(21), days))
    // training on a day off (Saturday) still moves the next gym day on
    assertEquals(0, sessionIndex(mapOf(d(19) to 3), d(19), d(21), days))
    // 6 gym days a week: the 4 workouts repeat. Mon-Fri is 0 1 2 3 0, Saturday the 26th is closed so its workout moves to Sunday, and Monday does 2
    val six = gymDays("1,2,3,4,5,6")
    assertEquals(listOf(0, 1, 2, 3, 0, 2), listOf(21, 22, 23, 24, 25, 28).map { sessionIndex(emptyMap(), d(21), d(it), six) })
    // skipping Monday: Tuesday does Monday's workout, and everything after moves back one
    assertEquals(listOf(0, 0, 1, 2), listOf(21, 22, 23, 24).map { sessionIndex(emptyMap(), d(21), d(it), six, skipped = true) })
    // a skip is ignored once you've trained today
    assertEquals(listOf(0, 1), listOf(21, 22).map { sessionIndex(mapOf(d(21) to 0), d(21), d(it), six, skipped = true) })
    assertEquals(d(23), dateOf(java.time.DayOfWeek.WEDNESDAY, d(23), days))
    assertEquals(d(28), dateOf(java.time.DayOfWeek.MONDAY, d(23), days))
    // the closed Saturday's session runs on Sunday the 13th, which counts as today
    assertEquals(d(13), dateOf(java.time.DayOfWeek.SATURDAY, d(13), gymDays("1,2,3,6")))
}

fun recordCheck() {
    val d = { n: Int -> java.time.LocalDate.of(2026, 12, n) }
    assertEquals(null, est1rm(0f, 8))
    assertEquals(133, est1rm(100f, 10)!!.toInt())
    assertEquals("53.3", kgText(round1(53.333336f)))
    assertEquals("1.1", kgText(round1(47.6f - 46.5f)))
    val before = listOf(SetLog("x", 20f, 10), SetLog("x", 20f, 12), SetLog("x", 15f, 15))
    check(isPr(before, SetLog("x", 22.5f, 8)))      // more weight
    check(isPr(before, SetLog("x", 20f, 13)))       // more reps at the top weight
    check(!isPr(before, SetLog("x", 20f, 12)))      // a tie
    check(!isPr(before, SetLog("x", 15f, 20)))      // reps at a lighter weight
    check(!isPr(emptyList(), SetLog("x", 20f, 10))) // first time
    check(!isPr(before, SetLog("x", 0f, 30)))       // bodyweight
    val log = mapOf(d(2) to listOf(SetLog("a", 20f, 10), SetLog("b", 40f, 5)), d(3) to listOf(SetLog("a", 25f, 8), SetLog("c", 0f, 9)))
    assertEquals(listOf("b", "a"), bests(log).map { it.first })
    assertEquals("date,exercise,kg,reps\n2026-12-02,a,20,10\n2026-12-02,b,40,5\n2026-12-03,a,25,8\n2026-12-03,c,0,9\n2026-12-03,bodyweight,47.5,",
        csv(log, mapOf(d(3) to 47.5f)))
}

fun nextCheck() {
    val range = SESSIONS[0].second[0] // bench, 6-12 reps, 2.5 kg steps
    val sets = { kg: Float, reps: List<Int> -> reps.map { SetLog("x", kg, it) } }
    assertEquals(null, nextTime(emptyList(), range, 2))
    // reps still climbing: same weight, beat your best
    assertEquals(Next(10f, 11, ""), nextTime(sets(10f, listOf(10, 9)), range, 2)!!.copy(why = ""))
    // every set at the top: one step up, reps reset to the bottom
    assertEquals(Next(12.5f, 6, ""), nextTime(sets(10f, listOf(12, 12)), range, 2)!!.copy(why = ""))
    // 3 reps past the top: two steps
    assertEquals(Next(15f, 6, ""), nextTime(sets(10f, listOf(15, 16)), range, 2)!!.copy(why = ""))
    // under the range on every set: a step lighter
    assertEquals(Next(7.5f, 6, ""), nextTime(sets(10f, listOf(5, 4)), range, 2)!!.copy(why = ""))
    // one set under the range is just a bad set: hold the weight
    assertEquals(10f, nextTime(sets(10f, listOf(12, 5)), range, 2)!!.kg)
    // a skipped set never earns an increase
    assertEquals(10f, nextTime(sets(10f, listOf(12)), range, 2)!!.kg)
    // bodyweight lifts add the first weight only after the top reps
    assertEquals(0f, nextTime(sets(0f, listOf(8, 7)), SESSIONS[3].second[0], 2)!!.kg)
    assertEquals(2.5f, nextTime(sets(0f, listOf(12, 12)), SESSIONS[3].second[0], 2)!!.kg)
    // legs go up 5 kg
    assertEquals(65f, nextTime(sets(60f, listOf(12, 12)), SESSIONS[2].second[0], 2)!!.kg)
    // cardio has no weight target
    assertEquals(null, nextTime(sets(0f, listOf(20)), SESSIONS[3].second.last(), 1))
    assertEquals("20×15 · 22.5×12", setsText(listOf(SetLog("x", 20f, 15), SetLog("x", 22.5f, 12))))
    assertEquals("BW×8", setsText(listOf(SetLog("x", 0f, 8))))

    // the week report: Mon 21 to Sun 27 December; the week before sets the bests to beat
    val d = { n: Int -> java.time.LocalDate.of(2026, 12, n) }
    val log = mapOf(
        d(15) to listOf(SetLog("Machine_Bench_Press", 30f, 10)),
        d(21) to listOf(SetLog("Machine_Bench_Press", 35f, 10), SetLog("Machine_Bench_Press", 35f, 8), SetLog("Hammer_Curls", 10f, 12)),
        d(22) to listOf(SetLog("Walking_Treadmill", 0f, 25)),
        d(29) to listOf(SetLog("Machine_Bench_Press", 99f, 1)),
    )
    val r = report(log, d(21))
    assertEquals(2, r.days)
    assertEquals(3, r.sets)
    assertEquals(35f * 18 + 120f, r.kg)
    assertEquals(25, r.cardioMin)
    assertEquals(mapOf("Chest" to 2, "Biceps" to 1), r.setsBy)
    assertEquals(listOf(Lift("Machine_Bench_Press", 35f, 10, 30f), Lift("Hammer_Curls", 10f, 12, null)), r.lifts)
    check(PLANNED.values.sum() == SESSIONS.flatMap { it.second }.filter { it.unit == "reps" }.sumOf { it.sets } + 1)
}
