package com.divakar.ritual

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter

@Composable
fun Today(s: Store, openGym: () -> Unit) {
    val d = s.today.value
    val context = LocalContext.current
    val eaten = foods(s["food:$d"])
    val t = s.targets
    val water = s.int("water:$d", 0)
    val done = s.list("done:$d")
    val day = PLAN[d.dayOfWeek]
    var dialog by remember { mutableStateOf("") }
    var permitted by remember { mutableStateOf(hasSteps(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = it
        if (it) readSteps(context) { n -> s["steps:$d"] = n.toString() } else dialog = "steps"
    }
    LaunchedEffect(d) { s.checkSlide() }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Small(d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")))
        Big(day?.first?.plus(" day") ?: "Rest day", 56, Blood)
    }
    if (day != null) {
        val planned = day.second.sumOf { plannedSets(it, s.start, d) }
        Pill("Train  ·  ${s.list("sets:$d").size} of $planned sets", Modifier.fillMaxWidth(), primary = true, onClick = openGym)
    }
    Panel {
        val left = t.kcal - eaten.sumOf { it.kcal }
        Row(verticalAlignment = Alignment.Bottom) {
            Big(kotlin.math.abs(left).toString(), 64)
            Small(if (left >= 0) "  kcal left to eat" else "  kcal over", modifier = Modifier.padding(bottom = 12.dp))
        }
        Bar("Protein", eaten.sumOf { it.p }, t.protein, "g")
        Bar("Carbs", eaten.sumOf { it.c }, t.carbs, "g")
        Bar("Fat", eaten.sumOf { it.f }, t.fat, "g")
    }
    Panel {
        Bar("Water", water, s.waterGoal, "ml")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("−250 ml", Modifier.weight(1f)) { s["water:$d"] = maxOf(0, water - 250).toString(); s.checkSlide() }
            Pill("+250 ml", Modifier.weight(1f), primary = true) { s["water:$d"] = (water + 250).toString(); s.checkSlide() }
        }
    }
    Panel(onClick = { dialog = "steps" }) {
        Bar("Steps", s.int("steps:$d", 0), s.stepGoal, "")
        if (!permitted) Pill("Count steps automatically") { ask.launch(READ_STEPS) } else Small("From Health Connect · tap to edit")
    }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Big("Daily tasks", 28); Pill("Add") { dialog = "task" }
        }
        s.tasks.forEach { task ->
            val on = task in done
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleableRow(on) { s["done:$d"] = (if (on) done - task else done + task).joinToString("\n"); s.checkSlide() },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) Blood else Surface2))
                Body(task, Modifier.weight(1f))
                TextButton({ s["tasks"] = (s.tasks - task).joinToString("\n"); s.checkSlide() }) { Small("Remove") }
            }
        }
    }
    Small(if (s["slide:$d"] != null) "Today's slide is in the box" else "Tasks, water${if (day != null) " and 70% of your sets" else ""} earn today's slide")

    if (dialog == "task") Ask("New task", listOf("Task" to ""), onClose = { dialog = "" }) {
        val name = clean(it[0])
        if (name.isNotEmpty() && name !in s.tasks) { s["tasks"] = (s.tasks + name).joinToString("\n"); s.checkSlide(); true } else false
    }
    if (dialog == "steps") Ask("Steps today", listOf("Steps" to s.int("steps:$d", 0).toString()), setOf(0), { dialog = "" }) {
        it[0].toIntOrNull()?.takeIf { n -> n >= 0 }?.let { n -> s["steps:$d"] = n.toString(); true } ?: false
    }
}

private fun Modifier.toggleableRow(on: Boolean, toggle: () -> Unit) =
    this.then(Modifier.clickable(role = Role.Checkbox, onClickLabel = if (on) "Mark not done" else "Mark done", onClick = toggle))
