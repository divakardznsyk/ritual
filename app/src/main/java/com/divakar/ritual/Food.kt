package com.divakar.ritual

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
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

private fun foodIcon(name: String): Int {
    val n = name.lowercase()
    fun has(vararg w: String) = w.any { it in n }
    return when {
        has("egg", "omelette") -> R.drawable.i_egg
        has("milk", "curd", "lassi", "paneer") -> R.drawable.i_milk
        has("tea", "coffee", "shake", "juice") -> R.drawable.i_cup_soda
        has("chicken", "fish", "mutton") -> R.drawable.i_drumstick
        has("banana", "apple", "orange", "date", "salad", "fruit") -> R.drawable.i_apple
        has("peanut", "almond", "chana, ") -> R.drawable.i_nut
        has("roti", "chapati", "paratha", "bhakri", "bread", "muesli", "oats") -> R.drawable.i_wheat
        has("dal", "rice", "sambar", "khichdi", "curry", "usal", "maggi", "sabzi") -> R.drawable.i_soup
        else -> R.drawable.i_utensils
    }
}

@Composable
private fun FoodRow(food: Food, count: Int, onClick: () -> Unit, trailing: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Surface2), contentAlignment = Alignment.Center) { Glyph(foodIcon(food.name), Bone, 22.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Body(food.name + if (count > 1) "  × $count" else "")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("P ${food.p * count}", "C ${food.c * count}", "F ${food.f * count}").forEach {
                Small(it, modifier = Modifier.clip(CircleShape).background(Surface2).padding(horizontal = 8.dp))
            }
        }
    }
    Column(horizontalAlignment = Alignment.End) { Big("${food.kcal * count}", 18); Small("kcal") }
    trailing()
}

private fun Food.mealOrDefault() = meal.ifEmpty { "Snacks" }
private fun Store.addFood(date: LocalDate, food: Food) = add("food:$date", food.line())
private fun Store.removeFood(date: LocalDate, food: Food) {
    val rows = list("food:$date").toMutableList()
    rows.remove(food.line())
    this["food:$date"] = rows.joinToString("\n")
}

@Composable
fun FoodScreen(s: Store, date: LocalDate, select: (LocalDate) -> Unit, open: (String) -> Unit) {
    val eaten = foods(s["food:$date"])
    val t = s.targets
    var editing by remember { mutableStateOf<Food?>(null) }
    var saving by remember { mutableStateOf<List<Food>?>(null) }

    Header("Food", date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")))
    DateStrip(s, date, select)
    val kcal = eaten.sumOf { it.kcal }
    Panel {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Small("Calories eaten"); Big("$kcal", 48); Small("of ${t.kcal}")
            }
            Gauge(kcal, t.kcal, 112.dp) { Big("${kotlin.math.abs(t.kcal - kcal)}", 24); Small(if (kcal <= t.kcal) "left" else "over") }
        }
    }
    Macros(eaten, t)

    MEALS.forEach { meal ->
        val list = eaten.filter { it.mealOrDefault() == meal }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Big(meal, 20); Small(if (list.isEmpty()) "Nothing yet" else "${list.sumOf { it.kcal }} kcal") }
            IconBtn(R.drawable.i_plus, "Add to $meal") { open("add:$meal") }
        }
        if (list.isNotEmpty()) Panel {
            list.groupBy { it }.forEach { (food, all) ->
                FoodRow(food, all.size, { editing = food }) {
                    IconBtn(R.drawable.i_x, "Delete ${food.name}", fill = Color.Transparent) { repeat(all.size) { s.removeFood(date, food) } }
                }
            }
            if (list.size > 1) TextButton({ saving = list }) { Text("Save as meal", color = Muted) }
        }
    }
    Small("Food values are estimates")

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
    var showAll by remember { mutableStateOf(false) }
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
    Scanners(s) { found -> found.forEach(::log) }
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

    val found = (foods(s["foods"]) + FOODS).filter { matches(it.name) }
    // composing every food at once makes this screen slow to open
    val all = if (showAll || query.isNotBlank()) found else found.take(12)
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
    if (all.size < found.size) Pill("Show all ${found.size} foods", Modifier.fillMaxWidth()) { showAll = true }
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
