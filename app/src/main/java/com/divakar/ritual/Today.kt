package com.divakar.ritual

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun Today(s: Store, go: (String) -> Unit, openDay: (java.time.LocalDate) -> Unit) {
    val d = s.today.value
    val context = LocalContext.current
    val eaten = foods(s["food:$d"])
    val t = s.targets
    val water = s.int("water:$d", 0)
    val steps = s.int("steps:$d", 0)
    val done = s.list("done:$d")
    val day = PLAN[d.dayOfWeek]
    var dialog by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var permitted by remember { mutableStateOf(hasSteps(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = it
        if (it) readSteps(context) { n -> s["steps:$d"] = n.toString() } else dialog = "steps"
    }
    LaunchedEffect(d) { s.checkSlide() }

    var streak = 0
    var back = if (s["slide:$d"] != null) d else d.minusDays(1)
    while (s["slide:$back"] != null) { streak++; back = back.minusDays(1) }
    Header("Today", d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))) {
        Row(
            Modifier.clip(CircleShape).background(Surface1).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) { Glyph(R.drawable.i_flame, Blood, 20.dp, "Streak"); Big("$streak", 20) }
    }
    DateStrip(s, d) { if (it != d) openDay(it) }

    val kcal = eaten.sumOf { it.kcal }
    Panel(onClick = { go("Food") }) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Small(if (kcal <= t.kcal) "Calories left" else "Calories over")
                Dots(abs(t.kcal - kcal))
                Small("$kcal eaten of ${t.kcal}")
            }
            Gauge(kcal, t.kcal, 96.dp) { Big("${kcal * 100 / t.kcal}%", 20) }
        }
    }
    Macros(eaten, t)

    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val planned = day?.second?.sumOf { plannedSets(it, s.start, d) } ?: 0
        val logged = s.list("sets:$d").size
        Panel(Modifier.weight(1f).fillMaxHeight(), onClick = { go("Workout") }, color = Blood) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Small("Workout", Color.White); Glyph(R.drawable.i_dumbbell, Color.White)
            }
            Spacer(Modifier.weight(1f))
            Big(day?.first ?: "Rest day", 24, Color.White)
            Small(if (day == null) "Walk, eat, sleep" else "$logged of $planned sets", Color.White)
            if (day != null) Meter(logged, planned, color = Color.White, track = Color.Black.copy(alpha = 0.25f))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Glyph(R.drawable.i_droplet, Blood, 16.dp); Small("Water") }
                Row(verticalAlignment = Alignment.Bottom) { Big("%.2f".format(water / 1000f), 28); Small(" / %.1f L".format(s.waterGoal / 1000f), modifier = Modifier.padding(bottom = 6.dp)) }
                Meter(water, s.waterGoal)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconBtn(R.drawable.i_minus, "Remove 250 ml") { s["water:$d"] = maxOf(0, water - 250).toString(); s.checkSlide() }
                    IconBtn(R.drawable.i_plus, "Add 250 ml", fill = Blood) { s["water:$d"] = (water + 250).toString(); s.checkSlide() }
                }
            }
            Panel(onClick = { dialog = "steps" }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Glyph(R.drawable.i_footprints, Blood, 16.dp); Small("Steps") }
                Row(verticalAlignment = Alignment.Bottom) { Big("%,d".format(steps), 28) }
                Meter(steps, s.stepGoal)
                if (!permitted) TextButton({ ask.launch(READ_STEPS) }) { Text("Auto count", color = Bone) } else Small("Goal %,d".format(s.stepGoal))
            }
        }
    }

    val weights = s.keys("bw:").mapNotNull { s[it]?.toFloatOrNull() }
    if (weights.isNotEmpty()) Panel(onClick = { go("Progress") }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Small("Body weight")
                Row(verticalAlignment = Alignment.Bottom) { Big("${weights.last()}", 32); Small(" kg", modifier = Modifier.padding(bottom = 8.dp)) }
                Small(if (weights.size > 1) "%+.1f kg since last entry".format(weights.last() - weights[weights.size - 2]) else "First entry")
            }
            val shown = weights.takeLast(7)
            val low = shown.min() - 0.5f
            Row(Modifier.height(64.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                shown.forEachIndexed { i, w ->
                    Box(Modifier.width(8.dp).fillMaxHeight((w - low) / (shown.max() - low)).clip(CircleShape).background(if (i == shown.lastIndex) Blood else Surface2))
                }
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Big("Habits", 20)
        TextButton({ editing = !editing }) { Text(if (editing) "Done" else "Edit", color = Muted) }
    }
    Panel {
        s.tasks.forEach { task ->
            val on = task in done
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox) {
                    s["done:$d"] = (if (on) done - task else done + task).joinToString("\n"); s.checkSlide()
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) Blood else Surface2), contentAlignment = Alignment.Center) {
                    if (on) Glyph(R.drawable.i_check, Color.White, 18.dp)
                }
                Body(task, Modifier.weight(1f))
                if (editing) IconBtn(R.drawable.i_trash_2, "Remove $task") { s["tasks"] = (s.tasks - task).joinToString("\n"); s.checkSlide() }
            }
        }
        if (editing || s.tasks.isEmpty()) Pill("Add habit", Modifier.fillMaxWidth()) { dialog = "task" }
    }
    Small(if (s["slide:$d"] != null) "Today's slide is in the box" else "Habits, water${if (day != null) " and 70% of your sets" else ""} earn today's slide")

    if (dialog == "task") Ask("New habit", listOf("Habit" to ""), onClose = { dialog = "" }) {
        val name = clean(it[0])
        if (name.isNotEmpty() && name !in s.tasks) { s["tasks"] = (s.tasks + name).joinToString("\n"); s.checkSlide(); true } else false
    }
    if (dialog == "steps") Ask("Steps today", listOf("Steps" to steps.toString()), setOf(0), { dialog = "" }) {
        it[0].toIntOrNull()?.takeIf { n -> n >= 0 }?.let { n -> s["steps:$d"] = n.toString(); true } ?: false
    }
}

