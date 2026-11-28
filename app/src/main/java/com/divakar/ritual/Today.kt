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
fun Today(s: Store, go: (String) -> Unit, open: (String) -> Unit) {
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
            Modifier.clip(CircleShape).background(Surface1).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) { Glyph(R.drawable.i_flame, Blood, 20.dp, "Streak"); Big("$streak", 24) }
    }

    val kcal = eaten.sumOf { it.kcal }
    Panel(onClick = { go("Diary") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Ring(kcal, t.kcal, 152.dp) {
                Big("${abs(t.kcal - kcal)}", 44)
                Small(if (kcal <= t.kcal) "kcal left" else "kcal over")
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column { Small("Goal"); Big("${t.kcal}", 28) }
                Column { Small("Eaten"); Big("$kcal", 28) }
            }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Macro("Protein", eaten.sumOf { it.p }, t.protein)
            Macro("Carbs", eaten.sumOf { it.c }, t.carbs)
            Macro("Fat", eaten.sumOf { it.f }, t.fat)
        }
    }

    Panel(onClick = { go("Workout") }) {
        if (day == null) Item("Rest day", "Walk, eat well, sleep. Next session is waiting in Workout")
        else {
            val planned = day.second.sumOf { plannedSets(it, s.start, d) }
            val logged = s.list("sets:$d").size
            Item(
                day.first, "${day.second.size} exercises · $logged of $planned sets",
                leading = { Photo(day.second.first().pick(s.equipment, s["swap:${day.second.first().key}"]).id, Modifier.size(64.dp)) },
                trailing = { Glyph(R.drawable.i_chevron_right, Muted) },
            )
            Meter(logged, planned)
        }
    }

    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Glyph(R.drawable.i_droplet, Blood, 16.dp); Small("Water") }
            Column { Big("%.2f L".format(water / 1000f), 32); Small("of %.1f L".format(s.waterGoal / 1000f)) }
            Meter(water, s.waterGoal)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconBtn(R.drawable.i_minus, "Remove 250 ml") { s["water:$d"] = maxOf(0, water - 250).toString(); s.checkSlide() }
                IconBtn(R.drawable.i_plus, "Add 250 ml", fill = Blood) { s["water:$d"] = (water + 250).toString(); s.checkSlide() }
            }
        }
        Panel(Modifier.weight(1f).fillMaxHeight(), onClick = { dialog = "steps" }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Glyph(R.drawable.i_footprints, Blood, 16.dp); Small("Steps") }
            Column { Big("%,d".format(steps), 32); Small("of %,d".format(s.stepGoal)) }
            Meter(steps, s.stepGoal)
            if (!permitted) TextButton({ ask.launch(READ_STEPS) }) { Text("Auto count", color = Bone) } else Small("Tap to edit")
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Big("Habits", 24)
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

@Composable
private fun RowScope.Macro(name: String, value: Int, goal: Int) = Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Small(name)
    Row(verticalAlignment = Alignment.Bottom) { Big("$value", 24); Small(" / $goal g") }
    Meter(value, goal, color = Bone)
}
