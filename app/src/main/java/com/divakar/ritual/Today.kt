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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun Today(s: Store, go: (String) -> Unit) {
    val d = s.today.value
    val context = LocalContext.current
    val eaten = foods(s["food:$d"])
    val t = s.targets
    val water = s.int("water:$d", 0)
    val steps = s.int("steps:$d", 0)
    val done = s.list("done:$d")
    val day = s.plan[d.dayOfWeek]
    var dialog by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var permitted by remember { mutableStateOf(hasSteps(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = it
        if (it) readSteps(context) { n -> s["steps:$d"] = n.toString() } else dialog = "steps"
    }
    LaunchedEffect(d) { s.checkSlide() }

    val streak = streaks(s.keys("slide:").map { LocalDate.parse(it.substringAfter(':')) }.toSet(), d).first
    val score = s.score.value
    Header("Today", d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))) {
        Row(
            Modifier.clip(CircleShape).background(Surface1).clickable { go("Me") }.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Big(if (s["levelMode"] == "points") "%.1f pts".format(score.total / POINT_XP.toFloat()) else "Lv ${score.level}", 18)
            Row(verticalAlignment = Alignment.CenterVertically) { Glyph(R.drawable.i_flame, Blood, 20.dp, "Streak"); Big("$streak", 18) }
        }
    }

    val kcal = eaten.sumOf { it.kcal }
    Panel(onClick = { go("Food") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Gauge(kcal, t.kcal, 112.dp) { Big("${abs(t.kcal - kcal)}", 28); Small(if (kcal <= t.kcal) "kcal left" else "kcal over") }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MacroLine("Protein", eaten.sumOf { it.p }, t.protein, Blood)
                MacroLine("Carbs", eaten.sumOf { it.c }, t.carbs, Amber)
                MacroLine("Fat", eaten.sumOf { it.f }, t.fat, Violet)
            }
        }
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(R.drawable.i_droplet, Blood)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Body("%.2f of %.1f L water".format(water / 1000f, s.waterGoal / 1000f))
                Meter(water, s.waterGoal)
            }
            IconBtn(R.drawable.i_minus, "Remove 250 ml") { s["water:$d"] = maxOf(0, water - 250).toString(); s.checkSlide() }
            IconBtn(R.drawable.i_plus, "Add 250 ml", fill = Blood) { s["water:$d"] = (water + 250).toString(); s.checkSlide() }
        }
    }

    val planned = day?.second?.sumOf { plannedSets(it, s.start, d) } ?: 0
    Panel(onClick = { go("Workout") }, color = Blood) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(R.drawable.i_dumbbell, Color.White, 32.dp)
            Column(Modifier.weight(1f)) {
                Big(day?.first ?: "Rest day", 20, Color.White)
                Small(if (day == null) "Walk, eat, sleep" else "${s.list("sets:$d").size} of $planned sets", Color.White)
            }
            Glyph(R.drawable.i_chevron_right, Color.White)
        }
    }

    // The checklist grows with new habits, so it sits below the things that never move
    Panel {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Big("Checklist", 18)
                TextButton({ editing = !editing }) { Text(if (editing) "Done" else "Edit", color = Muted) }
            }
            // Steps tick themselves at the goal, or by hand when the phone didn't count them
            val walked = s["walked:$d"] != null
            Check("Walk %,d steps".format(s.stepGoal), walked || steps >= s.stepGoal, "%,d counted · +%d XP".format(steps, Xp.STEPS), {
                s["walked:$d"] = if (walked) null else "1"
            }) {
                if (!permitted) TextButton({ ask.launch(READ_STEPS) }) { Text("Auto", color = Bone) }
                TextButton({ dialog = "steps" }) { Text("Enter", color = Bone) }
            }
            s.tasks.forEach { task ->
                val on = task in done
                Check(task, on, null, { s["done:$d"] = (if (on) done - task else done + task).joinToString("\n"); s.checkSlide() }) {
                    if (editing) IconBtn(R.drawable.i_trash_2, "Remove $task") { s.removeTask(task) }
                    else Small("+${Xp.HABIT}")
                }
            }
            val quest = questOf(d)
            Check(quest, s.did("Q", quest), "Side quest", { s.setDid("Q", quest, !s.did("Q", quest)) }) { Small("+200") }
            if (editing || s.tasks.isEmpty()) Pill("Add habit", Modifier.fillMaxWidth()) { dialog = "task" }
        }
    }

    // To-dos sit last: pinned ones first, finished ones leave the next day
    val todos = s.list("todos").map { val a = it.split("|"); Todo(a[0], a.getOrNull(1) == "1", a.getOrElse(2) { "" }) }
    val shown = todos.filter { it.done.isEmpty() || it.done == d.toString() }.sortedByDescending { it.pinned }
    if (shown.isEmpty()) Pill("Add to-do", Modifier.fillMaxWidth()) { dialog = "todo" }
    else Panel {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Big("To-do", 18)
                TextButton({ dialog = "todo" }) { Text("Add", color = Bone) }
            }
            shown.forEach { todo ->
                val on = todo.done.isNotEmpty()
                Check(todo.name, on, if (todo.pinned) "Important" else null, {
                    s.setDid("T", todo.name, !on)
                    saveTodos(s, todos.map { if (it == todo) it.copy(done = if (on) "" else d.toString()) else it })
                }) {
                    IconBtn(R.drawable.i_star, if (todo.pinned) "Unpin ${todo.name}" else "Pin ${todo.name}", fill = if (todo.pinned) Blood else Color.Transparent) {
                        saveTodos(s, todos.map { if (it == todo) it.copy(pinned = !todo.pinned) else it })
                    }
                    IconBtn(R.drawable.i_x, "Delete ${todo.name}", fill = Color.Transparent) { saveTodos(s, todos - todo) }
                }
            }
        }
    }

    if (dialog == "task") Ask("New habit", listOf("Habit" to ""), onClose = { dialog = "" }) {
        val name = clean(it[0])
        if (name.isNotEmpty() && name !in s.tasks) { s.addTask(name); true } else false
    }
    if (dialog == "todo") Ask("New to-do", listOf("To-do" to ""), onClose = { dialog = "" }) {
        val name = clean(it[0])
        if (name.isNotEmpty() && todos.none { t -> t.name == name }) { saveTodos(s, todos + Todo(name, false, "")); true } else false
    }
    if (dialog == "steps") Ask("Steps today", listOf("Steps" to steps.toString()), setOf(0), { dialog = "" }) {
        it[0].toIntOrNull()?.takeIf { n -> n >= 0 }?.let { n -> s["steps:$d"] = n.toString(); true } ?: false
    }
}

@Composable
private fun MacroLine(name: String, value: Int, goal: Int, color: Color) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Small(name); Small("$value/$goal g", Bone) }
    Meter(value, goal, color = color)
}

private data class Todo(val name: String, val pinned: Boolean, val done: String)

private fun saveTodos(s: Store, todos: List<Todo>) {
    s["todos"] = todos.joinToString("\n") { "${it.name}|${if (it.pinned) 1 else 0}|${it.done}" }
}
