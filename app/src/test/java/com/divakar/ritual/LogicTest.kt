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
}
