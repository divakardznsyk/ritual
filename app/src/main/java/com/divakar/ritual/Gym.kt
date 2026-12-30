package com.divakar.ritual

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.toggleable
import java.time.DayOfWeek
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.format.TextStyle
import java.util.Locale

class Exercise(val name: String, val how: List<String>)

@Composable
fun rememberExercises(): Map<String, Exercise> {
    val context = LocalContext.current
    return remember {
        val json = JSONObject(context.assets.open("exercises.json").bufferedReader().use { it.readText() })
        json.keys().asSequence().associateWith { id ->
            val o = json.getJSONObject(id)
            val how = o.getJSONArray("how")
            Exercise(o.getString("name"), List(how.length()) { how.getString(it) })
        }
    }
}

/** Wall-clock end of the rest timer, so it survives tab switches. */
val restEnd = mutableLongStateOf(0L)

@Composable
fun RestTimer() {
    val end = restEnd.longValue
    val haptic = LocalHapticFeedback.current
    var left by remember { mutableLongStateOf(0L) }
    LaunchedEffect(end) {
        while (true) {
            left = (end - System.currentTimeMillis() + 999) / 1000
            if (left <= 0) break
            delay(200)
        }
        if (end != 0L) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); restEnd.longValue = 0 }
    }
    if (end != 0L && left > 0) Pill("Rest ${left / 60}:${"%02d".format(left % 60)}  ·  Skip", Modifier.fillMaxWidth().padding(16.dp, 8.dp), primary = true) { restEnd.longValue = 0 }
}

@Composable
fun Workout(s: Store, open: (String) -> Unit) {
    val today = s.today.value
    val exercises = rememberExercises()
    val days = s.days
    var dow by rememberSaveable(today.toString()) { mutableStateOf(trainDay(days, today) ?: days.firstOrNull { it.value >= today.dayOfWeek.value } ?: days.first()) }
    val shown = if (dow in days) dow else days.first()
    val date = dateOf(shown, today, days)
    val idx = s.sessionAt(date)
    val day = SESSIONS[idx]
    var picking by remember { mutableStateOf(false) }

    Header("Workout", "${days.size} days a week · ${SESSIONS.size}-day split") {
        IconBtn(R.drawable.i_trophy, "Progress") { open("progress") }
        IconBtn(R.drawable.i_chart_line, "Week report") { open("week") }
        IconBtn(R.drawable.i_settings_2, "My gym's machines") { open("machines") }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.values().forEach { k ->
            val on = k == shown
            val trains = k in days
            // days already gone this week can't be opened: their tab would show next week's turn, a second copy of a workout
            val past = k.value < today.dayOfWeek.value && days.any { it.value >= today.dayOfWeek.value }
            Column(
                Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Blood else Surface1)
                    .selectable(selected = on, enabled = trains && !past, role = Role.Tab) { dow = k },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(k.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = if (on) Color.White else if (trains) Bone else Muted, fontSize = 13.sp)
                // the workout number that day runs: the one you did, else the one coming up
                val done = s["done:${today.plusDays((k.value - today.dayOfWeek.value).toLong())}"]
                val number = done?.toIntOrNull() ?: if (trains && !past) s.sessionAt(dateOf(k, today, days)) else null
                Text(number?.let { "#${it + 1}" } ?: if (trains && past) "–" else " ", color = if (on) Color.White.copy(alpha = 0.7f) else Muted, fontSize = 10.sp)
                // a red dot marks a day you trained this week, a white one is today
                val trained = done != null
                val dot = when { trained -> if (on) Color.White else Blood; k == today.dayOfWeek -> Bone; else -> Color.Transparent }
                Box(Modifier.padding(top = 4.dp).size(4.dp).clip(CircleShape).background(dot))
            }
        }
    }

    TextButton({ picking = true }) { Text("Change gym days", color = Muted) }
    if (gymClosed(today)) Small("The gym is closed today (2nd and 4th Saturday). Sets you log still count", Bone)
    if (picking) GymDays(s) { picking = false }

    val week = report(s.log(), today.minusDays((today.dayOfWeek.value - 1).toLong()))
    Panel(onClick = { open("week") }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Small("This week"); Row(verticalAlignment = Alignment.CenterVertically) { Small("Report"); Glyph(R.drawable.i_chevron_right, Muted, 20.dp) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${week.days}/${days.size}", "Sessions", Modifier.weight(1f))
            Stat("${week.sets}", "Sets", Modifier.weight(1f))
            Stat("%,d".format(week.kg.toInt()), "kg lifted", Modifier.weight(1.3f))
        }
    }

    // today's sets only count toward today's workout, not another day's that happens to share exercises
    val logs = if (date == today) sets(s["sets:$today"]) else emptyList()
    val picks = s.picks(day.second)
    val planned = day.second.sumOf { plannedSets(it, s.start, today) }
    val done = picks.sumOf { (slot, o) -> minOf(logs.count { it.ex == o.id }, plannedSets(slot, s.start, today)) }
    val skipped = s.skipped && date == today && done == 0
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Small("Workout ${idx + 1} of ${SESSIONS.size}", Blood)
                Big(day.first, 32)
            }
            if (!skipped) Ring(done, planned)
        }
        SESSION_NOTE[day.first]?.let { Small(it, Bone) }
        Small(picks.map { it.first.muscle }.distinct().joinToString(" · "), Bone)
        Small("${picks.size} exercises · $planned sets · about ${planned * 3} min")
        val next = picks.firstOrNull { (slot, o) -> logs.count { it.ex == o.id } < plannedSets(slot, s.start, today) }
        if (skipped) {
            Small("Skipped. ${day.first} moves to your next gym day", Bone)
            Pill("Undo skip", Modifier.fillMaxWidth()) { s["skip:$today"] = null }
        } else {
            if (next != null) Pill(if (done == 0) "Start workout" else "Continue workout", Modifier.fillMaxWidth(), primary = true) { open("ex:$idx:${next.first.key}") }
            else Small("All sets done", Bone)
            // a day you've started can't be skipped
            if (date == today && done == 0 && logs.isEmpty()) Pill("Didn't go today", Modifier.fillMaxWidth()) { s["skip:$today"] = "1" }
        }
    }
    val stretched = s["stretch:$today"] == "1"
    var stretching by remember { mutableStateOf(false) }
    Panel(onClick = { stretching = !stretching }) {
        Item("Stretch · 5 min", if (stretched) "Done" else "Before you lift", trailing = {
            IconBtn(R.drawable.i_check, "Stretch done", fill = if (stretched) Blood else Surface2) { s["stretch:$today"] = if (stretched) null else "1" }
        })
        if (stretching) STRETCH.forEach { Small(it, Bone) }
    }
    if (date != today) Small("Sets you log are saved to today")
    if (s.equipment.isEmpty()) Panel(onClick = { open("machines") }) {
        Item("Tick your gym's machines", "Exercises are home versions until you do", trailing = { Glyph(R.drawable.i_chevron_right, Muted) })
    }

    picks.forEach { (slot, option) ->
        val n = plannedSets(slot, s.start, today)
        val count = logs.count { it.ex == option.id }
        val last = s.last(option.id)?.second.orEmpty()
        val next = nextTime(last, slot, n)
        val detail = slot.target(n) + if (last.isEmpty()) "" else "\nLast ${lastText(slot, last)}" + (next?.let { " → ${it.text()}" } ?: "")
        Panel(onClick = { open("ex:$idx:${slot.key}") }) {
            Item(
                exercises.getValue(option.id).name, detail,
                leading = { Photo(option.id, Modifier.size(64.dp)) },
                trailing = {
                    if (count >= n) Glyph(R.drawable.i_check, Blood, 24.dp, "Done")
                    else if (count > 0) Small("$count/$n", Bone) else Glyph(R.drawable.i_chevron_right, Muted)
                },
            )
        }
    }
}

@Composable
private fun GymDays(s: Store, close: () -> Unit) {
    var days by remember { mutableStateOf(s.days) }
    AlertDialog(
        onDismissRequest = close, containerColor = Surface1, title = { Big("Gym days", 22) },
        text = {
            Column {
                Small("Pick every day you train. The ${SESSIONS.size} workouts repeat in order: ${SESSIONS.joinToString { it.first }}. Skip a day and the next gym day does that workout. The gym is shut on the 2nd and 4th Saturday, and Saturday's workout then moves to Sunday if Sunday isn't a gym day", Bone)
                DayOfWeek.values().forEach { k ->
                    val on = k in days
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).toggleable(on, role = Role.Checkbox) { days = if (on) days - k else days + k },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                    ) { Body(k.getDisplayName(TextStyle.FULL, Locale.getDefault())); if (on) Glyph(R.drawable.i_check, Blood, 20.dp) }
                }
            }
        },
        confirmButton = {
            TextButton({ s["gymDays"] = days.map { it.value }.sorted().joinToString(","); close() }, enabled = days.isNotEmpty()) {
                Text("Save", color = Bone)
            }
        },
        dismissButton = { TextButton(close) { Text("Cancel", color = Muted) } },
    )
}

@Composable
fun ExerciseScreen(s: Store, idx: Int, key: String, moveTo: (String) -> Unit, close: () -> Unit) {
    val today = s.today.value
    val exercises = rememberExercises()
    val (slot, option) = s.picks(SESSIONS[idx].second).first { it.first.key == key }
    val ex = exercises.getValue(option.id)
    val planned = plannedSets(slot, s.start, today)
    val logged = sets(s["sets:$today"]).filter { it.ex == option.id }
    val lastDay = s.last(option.id)
    val last = lastDay?.second.orEmpty()
    val next = nextTime(last, slot, planned)
    var swapping by remember { mutableStateOf(false) }
    var how by remember { mutableStateOf(false) }
    var extra by remember(option.id) { mutableIntStateOf(0) }
    val choices = slot.available(s.equipment, s.machinesFirst).distinctBy { it.id }
    val before = s.history(option.id)
    // keep the screen on between sets
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    Header(SESSIONS[idx].first, back = close) {
        if (choices.size > 1) IconBtn(R.drawable.i_repeat, "Swap exercise") { swapping = true }
    }
    Photo(option.id, Modifier.fillMaxWidth().aspectRatio(1.6f))
    Big(ex.name, 32)
    Small("${slot.target(planned)} · 90 s rest")
    option.note?.let { Small(it, Bone) }
    if (lastDay != null) Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Small("Last time · ${lastDay.first.dayOfMonth} ${lastDay.first.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}")
                Body(lastText(slot, last))
            }
            if (next != null) Column(Modifier.weight(1f)) { Small("Aim for", Blood); Body(next.text()) }
        }
        if (next != null) Small(next.why)
    } else if (slot.unit == "reps") Small("First time: pick a weight you can lift ${slot.low}–${slot.high} times, to failure")

    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Small("Set", modifier = Modifier.width(32.dp)); Small("Last", modifier = Modifier.weight(1f))
            Small("kg", modifier = Modifier.width(72.dp)); Small(slot.unit, modifier = Modifier.width(72.dp)); Spacer(Modifier.width(48.dp))
        }
        val rows = maxOf(planned + extra, logged.size)
        repeat(rows) { i ->
            val set = logged.getOrNull(i)
            val previous = last.getOrNull(i)
            // Typed values reset when the exercise or the number of logged sets changes
            var kg by remember(option.id, logged.size, i) { mutableStateOf(kgText(set?.kg ?: logged.lastOrNull()?.kg ?: next?.kg ?: 0f)) }
            var reps by remember(option.id, logged.size, i) { mutableStateOf((set?.reps ?: next?.reps ?: previous?.reps ?: slot.low).toString()) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Big("${i + 1}", 24, modifier = Modifier.width(32.dp))
                if (set != null && isPr(before, set)) Small("PR", Blood, Modifier.weight(1f))
                else Small(previous?.let { "${kgText(it.kg)} × ${it.reps}" } ?: "—", modifier = Modifier.weight(1f))
                Cell(kg, "Set ${i + 1} kg", set == null) { kg = it }
                Cell(reps, "Set ${i + 1} ${slot.unit}", set == null) { reps = it }
                IconBtn(R.drawable.i_check, if (set == null) "Log set ${i + 1}" else "Undo set ${i + 1}", fill = if (set != null) Blood else Surface2) {
                    val all = s.list("sets:$today").toMutableList()
                    if (set != null) {
                        val mine = all.indices.filter { all[it].startsWith("${option.id}|") }
                        all.removeAt(mine[i])
                    } else {
                        val w = kg.replace(',', '.').toFloatOrNull()?.takeIf { it in 0f..500f }
                        val r = reps.toIntOrNull()?.takeIf { it in 1..1000 }
                        if (w == null || r == null) return@IconBtn
                        all.add(SetLog(option.id, w, r).line())
                        restEnd.longValue = System.currentTimeMillis() + 90_000
                    }
                    s["sets:$today"] = all.joinToString("\n")
                    s["done:$today"] = if (all.isEmpty()) null else idx.toString()
                    if (all.isNotEmpty()) s["skip:$today"] = null
                }
            }
        }
        TextButton({ extra = rows - planned + 1 }) { Text("+ Add set", color = Muted) }
    }

    val keys = SESSIONS[idx].second.map { it.key }
    val nextKey = keys.getOrNull(keys.indexOf(key) + 1)
    Panel(onClick = { how = !how }) {
        Item("How to do it", trailing = { Glyph(if (how) R.drawable.i_minus else R.drawable.i_plus, Muted) })
        if (how) ex.how.forEach { Small(it, Bone) }
    }
    if (nextKey != null) {
        val o = s.picks(SESSIONS[idx].second).first { it.first.key == nextKey }.second
        Panel(onClick = { moveTo("ex:$idx:$nextKey") }) {
            Item(exercises.getValue(o.id).name, "Up next", leading = { Photo(o.id, Modifier.size(56.dp)) }, trailing = { Glyph(R.drawable.i_chevron_right, Muted) })
        }
    } else Pill("Finish", Modifier.fillMaxWidth(), primary = true, onClick = close)

    if (swapping) AlertDialog(
        onDismissRequest = { swapping = false }, containerColor = Surface1, title = { Big("Swap exercise", 28) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEach { c ->
                    Item(exercises.getValue(c.id).name, if (c.id == option.id) "Current" else null,
                        onClick = { s["swap:$key"] = c.id; swapping = false }, leading = { Photo(c.id, Modifier.size(56.dp)) })
                }
            }
        },
        confirmButton = { TextButton({ swapping = false }) { Text("Close", color = Bone) } },
    )
}

@Composable
private fun Cell(value: String, label: String, enabled: Boolean, onChange: (String) -> Unit) = BasicTextField(
    value, { if (it.length <= 5) onChange(it) }, enabled = enabled, singleLine = true,
    textStyle = androidx.compose.ui.text.TextStyle(color = if (enabled) Bone else Muted, fontSize = 18.sp, textAlign = TextAlign.Center),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    cursorBrush = SolidColor(Blood),
    modifier = Modifier.width(72.dp).semantics { contentDescription = label },
    decorationBox = { inner ->
        Box(Modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(Surface2), contentAlignment = Alignment.Center) { inner() }
    },
)

@Composable
fun Machines(s: Store) {
    Small("Tap what you can use. Your routine updates itself, and you can change this any time")
    EQUIPMENT.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { (key, name, photo) ->
                val on = key in s.equipment
                Panel(Modifier.weight(1f), onClick = { s["equip"] = (if (on) s.equipment - key else s.equipment + key).joinToString(",") }) {
                    Photo(photo, Modifier.fillMaxWidth().aspectRatio(1.3f))
                    Body(name)
                    Small(if (on) "● In my gym" else "○ Not ticked", if (on) Blood else Muted)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
