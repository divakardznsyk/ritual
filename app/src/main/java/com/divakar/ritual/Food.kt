package com.divakar.ritual

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun FoodTab(s: Store) {
    val d = s.today.value
    val eaten = foods(s["food:$d"])
    var dialog by remember { mutableStateOf("") }
    fun log(list: List<Food>) = list.forEach { s.add("food:$d", it.line()) }

    Big("${eaten.sumOf { it.kcal }} kcal", 56, Blood)
    Small("${eaten.sumOf { it.p }} g protein · ${eaten.sumOf { it.c }} g carbs · ${eaten.sumOf { it.f }} g fat. Mess values are estimates")

    if (eaten.isNotEmpty()) Panel {
        Big("Eaten today", 28)
        eaten.groupBy { it }.forEach { (food, all) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Body(food.name); Small("× ${all.size} · ${food.kcal * all.size} kcal") }
                Pill("−") {
                    val rows = s.list("food:$d").toMutableList()
                    rows.remove(food.line())
                    s["food:$d"] = rows.joinToString("\n")
                }
                Spacer(Modifier.width(8.dp))
                Pill("+") { log(listOf(food)) }
            }
        }
        Pill("Save these as a meal", Modifier.fillMaxWidth()) { dialog = "meal" }
    }

    Big("Meals", 28)
    COMBOS.forEach { (name, list) -> Meal(name, list) { log(list) } }
    s.keys("meal:").forEach { key ->
        val list = foods(s[key])
        Meal(key.removePrefix("meal:"), list, remove = { s[key] = null }) { log(list) }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Big("Foods", 28); Pill("New food") { dialog = "food" }
    }
    (foods(s["foods"]) + FOODS).forEach { food ->
        Panel(onClick = { log(listOf(food)) }) {
            Body(food.name)
            Small("${food.kcal} kcal · ${food.p} g protein · tap to add")
        }
    }

    if (dialog == "meal") Ask("Name this meal", listOf("Name" to ""), onClose = { dialog = "" }) {
        val name = clean(it[0])
        if (name.isNotEmpty()) { s["meal:$name"] = s["food:$d"]; true } else false
    }
    if (dialog == "food") Ask(
        "New food", listOf("Name and serving" to "", "Calories" to "", "Protein g" to "", "Carbs g" to "", "Fat g" to ""),
        setOf(1, 2, 3, 4), { dialog = "" },
    ) { v ->
        val name = clean(v[0])
        val n = v.drop(1).map { it.toFloatOrNull()?.toInt() ?: -1 }
        if (name.isNotEmpty() && n.all { it >= 0 }) { s.add("foods", Food(name, n[0], n[1], n[2], n[3]).line()); true } else false
    }
}

@Composable
private fun Meal(name: String, list: List<Food>, remove: (() -> Unit)? = null, add: () -> Unit) = Panel {
    Body(name)
    Small("${list.sumOf { it.kcal }} kcal · ${list.sumOf { it.p }} g protein")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Add meal", Modifier.weight(1f), onClick = add)
        if (remove != null) Pill("Delete", onClick = remove)
    }
}
