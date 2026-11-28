package com.divakar.ritual

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun Progress(s: Store) {
    val d = s.today.value
    val context = LocalContext.current
    val exercises = rememberExercises()
    var dialog by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) message = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(s.export().toByteArray()) }
            "Backup saved"
        }.getOrDefault("Could not save the backup")
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } }.getOrNull()
            message = if (text != null && s.import(text)) "Backup restored" else "That file is not a Ritual backup. Nothing changed"
        }
    }

    // Four full weeks ending with this one, Monday first
    val first = d.minusDays(d.dayOfWeek.value - 1L + 21)
    val days = List(28) { first.plusDays(it.toLong()) }
    Big("Slide box", 56, Blood)
    Small("${days.count { s["slide:$it"] != null }} slides in the last 4 weeks")
    days.chunked(7).forEach { week ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            week.forEach { day ->
                val filled = s["slide:$day"] != null
                Slide(filled, day == d, Modifier.weight(1f).semantics { contentDescription = "$day ${if (filled) "complete" else "empty"}" })
            }
        }
    }

    listOf(Triple("bw", "Body weight", "kg"), Triple("waist", "Waist", "cm")).forEach { (key, title, unit) ->
        val history = s.keys("$key:").mapNotNull { k -> s[k]?.toFloatOrNull()?.let { LocalDate.parse(k.substringAfter(':')) to it } }
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Small(title)
                    Big(history.lastOrNull()?.let { "${it.second} $unit" } ?: "No entry", 40)
                }
                Pill("Add") { dialog = key }
            }
            if (history.size > 1) {
                Line(history.takeLast(30).map { it.second })
                val format = DateTimeFormatter.ofPattern("d MMM")
                val change = history.last().second - history.first().second
                Small("${"%+.1f".format(change)} $unit since ${history.first().first.format(format)}")
            }
        }
        if (dialog == key) Ask(title, listOf(unit to (history.lastOrNull()?.second?.toString() ?: "")), setOf(0), { dialog = "" }) {
            val n = it[0].toFloatOrNull()
            if (n != null && n in 20f..250f) { s["$key:$d"] = n.toString(); true } else false
        }
    }

    val best = s.keys("sets:").flatMap { sets(s[it]) }.filter { it.kg > 0 }.groupBy { it.ex }.mapValues { e -> e.value.maxOf { it.kg } }
    Panel {
        Big("Best lifts", 28)
        if (best.isEmpty()) Small("Log a weighted set in Gym to see it here")
        best.forEach { (id, kg) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Body(exercises[id]?.name ?: id, Modifier.weight(1f)); Body("$kg kg")
            }
        }
    }

    Panel {
        Big("Targets", 28)
        Small("${s.targets.kcal} kcal · ${s.targets.protein} g protein · ${s.targets.carbs} g carbs · ${s.targets.fat} g fat\n${s.waterGoal} ml water · ${s.stepGoal} steps")
        Small("Aim to gain 0.15–0.25 kg a week. If weight is flat for 2–3 weeks, add 150–200 kcal")
        Pill("Edit targets", Modifier.fillMaxWidth()) { dialog = "targets" }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Save backup", Modifier.weight(1f)) { save.launch("ritual-$d.json") }
        Pill("Restore backup", Modifier.weight(1f)) { dialog = "restore" }
    }
    if (message.isNotEmpty()) Small(message, Bone)
    if (dialog == "restore") Ask("Replace all data?", emptyList(), onClose = { dialog = "" }) { load.launch(arrayOf("*/*")); true }

    if (dialog == "targets") {
        val keys = listOf("kcal", "protein", "carbs", "fat", "waterGoal", "stepGoal")
        val t = s.targets
        val now = listOf(t.kcal, t.protein, t.carbs, t.fat, s.waterGoal, s.stepGoal)
        val labels = listOf("Calories", "Protein g", "Carbs g", "Fat g", "Water ml", "Steps")
        Ask("Targets", labels.zip(now.map { it.toString() }), (0..5).toSet(), { dialog = "" }) { v ->
            val n = v.map { it.toIntOrNull() ?: 0 }
            if (n.all { it > 0 }) { keys.zip(n).forEach { (k, x) -> s[k] = x.toString() }; s.checkSlide(); true } else false
        }
    }
}

@Composable
private fun Line(values: List<Float>) = Canvas(Modifier.fillMaxWidth().height(80.dp).padding(vertical = 4.dp)) {
    val min = values.min()
    val span = (values.max() - min).coerceAtLeast(1f)
    val points = values.mapIndexed { i, v -> Offset(i * size.width / (values.size - 1), size.height * (1 - (v - min) / span)) }
    points.zipWithNext { a, b -> drawLine(Blood, a, b, 2.dp.toPx()) }
    drawCircle(Blood, 4.dp.toPx(), points.last())
}
