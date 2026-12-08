package com.divakar.ritual

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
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
fun ProgressSections(s: Store, open: (String) -> Unit) {
    val d = s.today.value
    val context = LocalContext.current
    val exercises = rememberExercises()
    var dialog by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) message = "Notifications are blocked. Allow them for Ritual in your phone's settings"
    }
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

    Section("Body and gym")
    val week = List(7) { d.minusDays(6L - it) }
    val kcals = week.map { day -> foods(s["food:$day"]).sumOf { it.kcal } }
    val logged = kcals.filter { it > 0 }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat("Workouts", "${week.count { s.list("sets:$it").isNotEmpty() }}", "last 7 days")
        Stat("Average", if (logged.isEmpty()) "—" else "${logged.average().toInt()}", "kcal a day")
        Stat("Slides", "${(0L..27L).count { s["slide:${d.minusDays(it)}"] != null }}", "last 28 days")
    }

    listOf(Triple("bw", "Body weight", "kg"), Triple("waist", "Waist", "cm")).forEach { (key, title, unit) ->
        val history = s.keys("$key:").mapNotNull { k -> s[k]?.toFloatOrNull()?.let { LocalDate.parse(k.substringAfter(':')) to it } }
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Small(title)
                    Big(history.lastOrNull()?.let { "${it.second} $unit" } ?: "No entry", 36)
                }
                IconBtn(R.drawable.i_plus, "Add $title", fill = Blood) { dialog = key }
            }
            if (history.size > 1) {
                val shown = history.takeLast(30)
                val format = DateTimeFormatter.ofPattern("d MMM")
                Line(shown.map { it.second })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Small(shown.first().first.format(format))
                    Small("%+.1f $unit".format(shown.last().second - shown.first().second), Bone)
                    Small(shown.last().first.format(format))
                }
            }
        }
        if (dialog == key) Ask(title, listOf(unit to (history.lastOrNull()?.second?.toString() ?: "")), setOf(0), { dialog = "" }) {
            val n = it[0].replace(',', '.').toFloatOrNull()
            if (n != null && n in 20f..250f) { s["$key:$d"] = n.toString(); true } else false
        }
    }

    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Small("Calories, last 7 days"); Small("Goal ${s.targets.kcal}") }
        val top = maxOf(s.targets.kcal, kcals.max()).toFloat()
        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            week.forEachIndexed { i, day ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Surface2).semantics { contentDescription = "$day ${kcals[i]} kcal" }, contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(kcals[i] / top).background(if (day == d) Blood else Muted))
                    }
                    Small(day.dayOfWeek.name.take(1))
                }
            }
        }
    }

    // Four full weeks ending with this one, Monday first
    val first = d.minusDays(d.dayOfWeek.value - 1L + 21)
    Section("Slide box")
    Panel {
        List(28) { first.plusDays(it.toLong()) }.chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { day ->
                    val filled = s["slide:$day"] != null
                    Slide(filled, day == d, Modifier.weight(1f).semantics { contentDescription = "$day ${if (filled) "complete" else "empty"}" })
                }
            }
        }
    }

    val best = s.keys("sets:").flatMap { sets(s[it]) }.filter { it.kg > 0 }.groupBy { it.ex }.mapValues { e -> e.value.maxOf { it.kg } }
    Section("Best lifts")
    Panel {
        if (best.isEmpty()) Small("Log a weighted set in Workout to see it here")
        best.forEach { (id, kg) -> Item(exercises[id]?.name ?: id, leading = { Photo(id, Modifier.size(48.dp)) }, trailing = { Big("$kg kg", 24) }) }
    }

    Section("Settings")
    Panel {
        val chevron: @Composable () -> Unit = { Glyph(R.drawable.i_chevron_right, Muted) }
        val level = s["difficulty"] ?: "Medium"
        val penalties = if (s["penalties"] != "0") "On" else "Off"
        val tone = s["tone"] ?: "Off"
        Item("Daily targets", "${s.targets.kcal} kcal · ${s.targets.protein} g protein · ${s.waterGoal} ml · ${s.stepGoal} steps", { dialog = "targets" }, trailing = chevron)
        Item("Difficulty", "$level · sets how much a missed day costs", { dialog = "difficulty" }, trailing = chevron)
        Item("XP penalties", "$penalties · broken streaks and slips take XP", { dialog = "penalties" }, trailing = chevron)
        Item("Reminders", if (tone == "Off") "Off" else "$tone · ${s.int("amHour", 8)}:00 and ${s.int("pmHour", 20)}:00", { dialog = "tone" }, trailing = chevron)
        if (tone != "Off") Item("Reminder times", "Morning and evening hour", { dialog = "hours" }, trailing = chevron)
        Item("Theme", THEMES[s.int("theme", 0).coerceIn(THEMES.indices)].first, { dialog = "theme" }, trailing = chevron)
        Item("Free weights", if (s.machinesFirst) "Machines and cables first" else "Dumbbells and bars first", { dialog = "weights" }, trailing = chevron)
        Item("Photo scan key", if (s["geminiKey"] == null) "Not set up" else "Saved on this phone", { dialog = "key" }, trailing = chevron)
        Item("Save backup", "Export your data to a file. Journal photos aren't included", { save.launch("ritual-$d.json") }, trailing = chevron)
        Item("Restore backup", "Replace all data from a file", { dialog = "restore" }, trailing = chevron)
    }
    Small("Aim to gain 0.15–0.25 kg a week. If weight is flat for 2–3 weeks, add 150–200 kcal")
    if (message.isNotEmpty()) Small(message, Bone)
    if (dialog == "weights") Choose("Free weights", listOf("Machines and cables first", "Dumbbells and bars first"), if (s.machinesFirst) "Machines and cables first" else "Dumbbells and bars first", { dialog = "" }) {
        s["freeWeights"] = if (it.startsWith("Dumbbells")) "1" else "0"
    }
    if (dialog == "difficulty") Choose("Difficulty", listOf("Easy", "Medium", "Hard"), s["difficulty"] ?: "Medium", { dialog = "" }) { s["difficulty"] = it }
    if (dialog == "penalties") Choose("XP penalties", listOf("On", "Off"), if (s["penalties"] != "0") "On" else "Off", { dialog = "" }) { s["penalties"] = if (it == "On") "1" else "0" }
    if (dialog == "theme") Choose("Theme", THEMES.map { it.first }, THEMES[s.int("theme", 0).coerceIn(THEMES.indices)].first, { dialog = "" }) { picked ->
        s["theme"] = THEMES.indexOfFirst { it.first == picked }.toString(); s.applyTheme()
    }
    if (dialog == "tone") Choose("Reminders", listOf("Positive", "Stoic", "Harsh", "Off"), s["tone"] ?: "Off", { if (dialog == "tone") dialog = "" }) {
        s["tone"] = it; schedule(context)
        if (it != "Off") allow.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (dialog == "hours") Ask("Reminder hours, 0 to 23", listOf("Morning" to "${s.int("amHour", 8)}", "Evening" to "${s.int("pmHour", 20)}"), setOf(0, 1), { dialog = "" }) {
        val n = it.map { v -> v.toIntOrNull() ?: -1 }
        if (n.all { h -> h in 0..23 }) { s["amHour"] = n[0].toString(); s["pmHour"] = n[1].toString(); schedule(context); true } else false
    }
    if (dialog == "key") KeyDialog(s) { dialog = "" }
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
private fun RowScope.Stat(label: String, value: String, detail: String) = Panel(Modifier.weight(1f)) {
    Column { Small(label); Big(value, 32); Small(detail) }
}

@Composable
fun Line(values: List<Float>) = Canvas(Modifier.fillMaxWidth().height(120.dp).padding(vertical = 8.dp)) {
    val min = values.min()
    val span = (values.max() - min).coerceAtLeast(1f)
    val points = values.mapIndexed { i, v -> Offset(i * size.width / (values.size - 1), size.height * (1 - (v - min) / span)) }
    for (i in 0..2) drawLine(Surface2, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx())
    points.zipWithNext { a, b -> drawLine(Blood, a, b, 3.dp.toPx(), StrokeCap.Round) }
    drawCircle(Blood, 5.dp.toPx(), points.last())
}
