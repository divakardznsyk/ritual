package com.divakar.ritual

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
    if (end != 0L && left > 0) Pill("Rest ${left}s · tap to skip", Modifier.fillMaxWidth().padding(horizontal = 16.dp), primary = true) { restEnd.longValue = 0 }
}

@Composable
fun Gym(s: Store, openMachines: () -> Unit) {
    val today = s.today.value
    val exercises = rememberExercises()
    var dow by remember(today) { mutableStateOf(if (today.dayOfWeek in PLAN) today.dayOfWeek else PLAN.keys.first()) }
    var open by remember { mutableStateOf<String?>(null) }
    val day = PLAN.getValue(dow)

    Big(day.first, 56, Blood)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PLAN.keys.forEach { k ->
            Pill(k.getDisplayName(TextStyle.SHORT, Locale.getDefault()), primary = k == dow) { dow = k; open = null }
        }
    }
    Pill("My gym's machines (${s.equipment.size} ticked)", Modifier.fillMaxWidth(), onClick = openMachines)
    if (dow != today.dayOfWeek) Small("Sets you log are saved to today")

    day.second.forEach { slot ->
        val option = slot.pick(s.equipment, s["swap:${slot.key}"])
        val ex = exercises.getValue(option.id)
        val planned = plannedSets(slot, s.start, today)
        val logged = sets(s["sets:$today"]).filter { it.ex == option.id }
        val last = s.keys("sets:").filter { it < "sets:$today" }.reversed()
            .map { k -> sets(s[k]).filter { it.ex == option.id } }.firstOrNull { it.isNotEmpty() } ?: emptyList()
        Panel(onClick = { open = if (open == slot.key) null else slot.key }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Photo(option.id, Modifier.size(72.dp))
                Column(Modifier.weight(1f)) {
                    Body(ex.name)
                    Small("$planned × ${slot.low}–${slot.high} ${slot.unit}")
                    Small("${logged.size} of $planned done", if (logged.size >= planned) Blood else Muted)
                }
            }
            option.note?.let { Small(it, Bone) }
            if (open == slot.key) {
                Photo(option.id, Modifier.fillMaxWidth().aspectRatio(1.5f))
                val suggestion = suggestKg(last, planned, slot.high)
                if (last.isNotEmpty()) Small("Last time: " + last.joinToString { "${it.kg} kg × ${it.reps}" })
                var kg by remember(option.id) { mutableFloatStateOf(logged.lastOrNull()?.kg ?: suggestion ?: 0f) }
                var reps by remember(option.id) { mutableFloatStateOf((logged.lastOrNull()?.reps ?: slot.low).toFloat()) }
                Ruler(kg, { kg = it }, 0f..300f, 0.5f, "kg")
                Ruler(reps, { reps = it }, 1f..100f, 1f, slot.unit)
                Pill("Log set", Modifier.fillMaxWidth(), primary = true) {
                    s.add("sets:$today", SetLog(option.id, kg, reps.toInt()).line())
                    s.checkSlide()
                    restEnd.longValue = System.currentTimeMillis() + 90_000
                }
                logged.forEachIndexed { i, set -> Small("Set ${i + 1}: ${set.kg} kg × ${set.reps}", Bone) }
                if (logged.isNotEmpty()) Pill("Undo last set") {
                    val rows = s.list("sets:$today").toMutableList()
                    val at = rows.indexOfLast { it.startsWith("${option.id}|") }
                    if (at >= 0) { rows.removeAt(at); s["sets:$today"] = rows.joinToString("\n"); s.checkSlide() }
                }
                val choices = slot.available(s.equipment).distinctBy { it.id }
                if (choices.size > 1) Pill("Swap exercise") {
                    val next = choices[(choices.indexOfFirst { it.id == option.id } + 1) % choices.size]
                    s["swap:${slot.key}"] = next.id
                }
                ex.how.forEach { Small(it) }
            }
        }
    }
}

@Composable
fun Machines(s: Store) {
    Big("What's in your gym", 40, Blood)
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
