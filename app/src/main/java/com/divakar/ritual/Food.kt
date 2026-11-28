package com.divakar.ritual

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun Food.mealOrDefault() = meal.ifEmpty { "Snacks" }
private fun Store.addFood(date: LocalDate, food: Food) = add("food:$date", food.line())
private fun Store.removeFood(date: LocalDate, food: Food) {
    val rows = list("food:$date").toMutableList()
    rows.remove(food.line())
    this["food:$date"] = rows.joinToString("\n")
}

@Composable
fun Diary(s: Store, date: LocalDate, move: (Int) -> Unit, open: (String) -> Unit) {
    val eaten = foods(s["food:$date"])
    val t = s.targets
    var editing by remember { mutableStateOf<Food?>(null) }
    var saving by remember { mutableStateOf<List<Food>?>(null) }
    val title = when (date) { s.today.value -> "Today"; s.today.value.minusDays(1) -> "Yesterday"; else -> date.format(DateTimeFormatter.ofPattern("d MMM")) }

    Header("Diary", title) {
        IconBtn(R.drawable.i_chevron_left, "Previous day") { move(1) }
        if (date < s.today.value) IconBtn(R.drawable.i_chevron_right, "Next day") { move(-1) }
    }
    val kcal = eaten.sumOf { it.kcal }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Big("${t.kcal}", 28); Small("Goal") }
            Big("−", 28, Muted)
            Column { Big("$kcal", 28); Small("Food") }
            Big("=", 28, Muted)
            Column(horizontalAlignment = Alignment.End) { Big("${t.kcal - kcal}", 28, Blood); Small("Left") }
        }
        Meter(kcal, t.kcal)
        Small("Protein ${eaten.sumOf { it.p }} g · Carbs ${eaten.sumOf { it.c }} g · Fat ${eaten.sumOf { it.f }} g")
    }

    MEALS.forEach { meal ->
        val list = eaten.filter { it.mealOrDefault() == meal }
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Big(meal, 24); Big("${list.sumOf { it.kcal }}", 24, if (list.isEmpty()) Muted else Bone)
            }
            list.groupBy { it }.forEach { (food, all) ->
                Item(food.name, (if (all.size > 1) "× ${all.size} · " else "") + "${food.p * all.size} g protein", onClick = { editing = food }, trailing = { Body("${food.kcal * all.size}") })
                HorizontalDivider(color = Surface2)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ open("add:$meal") }) { Text("+ Add food", color = Blood) }
                if (list.size > 1) TextButton({ saving = list }) { Text("Save as meal", color = Muted) }
            }
        }
    }
    Small("Mess and home food values are estimates")

    editing?.let { food ->
        val count = foods(s["food:$date"]).count { it == food }
        AlertDialog(
            onDismissRequest = { editing = null }, containerColor = Surface1, title = { Big(food.name, 28) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(R.drawable.i_minus, "One less serving") { s.removeFood(date, food); if (count <= 1) editing = null }
                        Big("$count", 56)
                        IconBtn(R.drawable.i_plus, "One more serving", fill = Blood) { s.addFood(date, food) }
                    }
                    Small("${food.kcal * count} kcal · P ${food.p * count} g · C ${food.c * count} g · F ${food.f * count} g")
                }
            },
            confirmButton = { TextButton({ editing = null }) { Text("Done", color = Bone) } },
            dismissButton = { TextButton({ repeat(count) { s.removeFood(date, food) }; editing = null }) { Text("Delete", color = Muted) } },
        )
    }
    saving?.let { list ->
        Ask("Name this meal", listOf("Name" to ""), onClose = { saving = null }) {
            val name = clean(it[0])
            if (name.isNotEmpty()) { s["meal:$name"] = list.joinToString("\n") { f -> f.copy(meal = "").line() }; true } else false
        }
    }
}

@Composable
fun AddFood(s: Store, date: LocalDate, initial: String, close: () -> Unit) {
    var meal by rememberSaveable { mutableStateOf(initial) }
    var query by rememberSaveable { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val entries = foods(s["food:$date"]).filter { it.mealOrDefault() == meal }
    fun log(f: Food) = s.addFood(date, f.copy(meal = meal))

    Header("Add food", if (date == s.today.value) "${entries.sumOf { it.kcal }} kcal in $meal" else "$date", close) {
        Pill("Done", primary = true, onClick = close)
    }
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Surface1)) {
        MEALS.forEach { m ->
            val on = m == meal
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).background(if (on) Blood else Surface1)
                    .selectable(selected = on, role = Role.Tab) { meal = m },
                contentAlignment = Alignment.Center,
            ) { Text(m, color = if (on) Color.White else Muted, fontSize = 13.sp, maxLines = 1) }
        }
    }
    OutlinedTextField(
        query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
        placeholder = { Text("Search food", color = Muted) },
        leadingIcon = { Glyph(R.drawable.i_search, Muted, 20.dp) },
        trailingIcon = { if (query.isNotEmpty()) IconBtn(R.drawable.i_x, "Clear search", fill = Color.Transparent) { query = "" } },
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Surface1, unfocusedContainerColor = Surface1, unfocusedBorderColor = Surface2),
    )

    fun matches(name: String) = name.contains(query.trim(), ignoreCase = true)
    val saved = s.keys("meal:").map { it.removePrefix("meal:") to foods(s[it]) }
    val meals = (saved + COMBOS.toList()).filter { matches(it.first) }
    if (meals.isNotEmpty()) {
        Section("Meals")
        Panel {
            meals.forEach { (name, list) ->
                val own = s["meal:$name"] != null
                Item(name, "${list.sumOf { it.kcal }} kcal · ${list.sumOf { it.p }} g protein", trailing = {
                    Row {
                        if (own) IconBtn(R.drawable.i_trash_2, "Delete meal $name") { s["meal:$name"] = null }
                        IconBtn(R.drawable.i_plus, "Add $name", fill = Blood) { list.forEach(::log) }
                    }
                })
            }
        }
    }

    val all = (foods(s["foods"]) + FOODS).filter { matches(it.name) }
    // Recently eaten foods float to the top when not searching
    val recent = if (query.isBlank()) s.keys("food:").takeLast(7).reversed().flatMap { foods(s[it]) }.map { it.copy(meal = "") }.distinct().take(5) else emptyList()
    listOf("Recent" to recent, (if (query.isBlank()) "All foods" else "Results") to all).forEach { (title, list) ->
        if (list.isNotEmpty()) {
            Section(title)
            Panel {
                list.forEach { food ->
                    val n = entries.count { it.copy(meal = "") == food }
                    Item(food.name, "${food.kcal} kcal · ${food.p} g protein" + if (n > 0) " · added × $n" else "", trailing = {
                        IconBtn(R.drawable.i_plus, "Add ${food.name}", fill = if (n > 0) Blood else Surface2) { log(food) }
                    })
                }
            }
        }
    }
    if (all.isEmpty()) Small("Nothing called \"$query\". Create it once and it stays in your list")
    Pill("Create food", Modifier.fillMaxWidth()) { creating = true }

    if (creating) Ask(
        "New food", listOf("Name and serving" to query, "Calories" to "", "Protein g" to "", "Carbs g" to "", "Fat g" to ""),
        setOf(1, 2, 3, 4), { creating = false },
    ) { v ->
        val name = clean(v[0])
        val n = v.drop(1).map { it.toFloatOrNull()?.toInt() ?: -1 }
        if (name.isNotEmpty() && n.all { it >= 0 }) { s.add("foods", Food(name, n[0], n[1], n[2], n[3]).line()); query = name; true } else false
    }
}
