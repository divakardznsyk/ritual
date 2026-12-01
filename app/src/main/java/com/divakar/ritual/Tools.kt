package com.divakar.ritual

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private class Tool(val name: String, val blurb: String, val icon: Int)

private val TOOLS = listOf(
    Tool("Focus", "A timer for one thing", R.drawable.i_timer), Tool("Breathe", "One calm minute", R.drawable.i_wind),
    Tool("Sleep", "Bedtime to wake up", R.drawable.i_moon), Tool("Runs", "Distance and pace", R.drawable.i_footprints),
    Tool("Spending", "Where money went", R.drawable.i_wallet), Tool("Screen time", "Today on your phone", R.drawable.i_smartphone),
    Tool("Bucket list", "Things to do once", R.drawable.i_list_checks), Tool("Gratitude", "Three good things", R.drawable.i_heart),
)

@Composable
fun ToolGrid(open: (String) -> Unit) = TOOLS.chunked(2).forEach { row ->
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        row.forEach { t ->
            Panel(Modifier.weight(1f), onClick = { open("tool:${t.name}") }) {
                Glyph(t.icon, Blood, 28.dp)
                Column { Body(t.name); Small(t.blurb) }
            }
        }
    }
}

@Composable
fun ToolScreen(s: Store, name: String, close: () -> Unit) {
    Header(name, back = close)
    when (name) {
        "Focus" -> Focus(s)
        "Breathe" -> { Breathe(s); Small("In for 4, hold 4, out 4, hold 4. +30 XP, up to 3 a day") }
        "Sleep" -> Sleep(s)
        "Runs" -> Runs(s)
        "Spending" -> Spending(s)
        "Screen time" -> ScreenTime(s)
        "Bucket list" -> Bucket(s)
        else -> Gratitude(s)
    }
}

private fun clock(millis: Long) = DateTimeFormatter.ofPattern("h:mm a").format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
private fun Focus(s: Store) {
    val haptic = LocalHapticFeedback.current
    var length by remember { mutableStateOf("25 min") }
    val end = s["focusEnd"]?.toLongOrNull()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end) {
        while (end != null) {
            now = System.currentTimeMillis()
            if (now >= end) { s.finishFocus(); haptic.performHapticFeedback(HapticFeedbackType.LongPress); break }
            delay(500)
        }
    }
    if (end == null) {
        Segments(listOf("15 min", "25 min", "45 min", "60 min"), length) { length = it }
        Pill("Start focusing", Modifier.fillMaxWidth(), primary = true) {
            val minutes = length.substringBefore(' ').toInt()
            now = System.currentTimeMillis()
            s["focusLen"] = minutes.toString(); s["focusEnd"] = (now + minutes * 60_000L).toString()
        }
    } else {
        val left = maxOf(0L, (end - now + 999) / 1000)
        Panel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Big("%d:%02d".format(left / 60, left % 60), 72)
                Small("Put the phone face down. Ends at ${clock(end)}")
            }
        }
        Pill("Give up", Modifier.fillMaxWidth()) { s["focusEnd"] = null }
    }
    Small("${s.int("focus:${s.today.value}", 0)} minutes today · +2 XP a minute, up to 150 minutes")
}

private val PHASES = listOf("Breathe in", "Hold", "Breathe out", "Hold")

@Composable
fun Breathe(s: Store) {
    var running by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        if (running) {
            for (i in 0 until 16) { step = i; delay(4000) }
            val key = "breath:${s.today.value}"
            s[key] = (s.int(key, 0) + 1).toString()
            running = false; finished = true
        }
    }
    val full by animateFloatAsState(if (running && step % 4 < 2) 1f else 0.5f, tween(if (running) 4000 else 300), label = "breath")
    val accent = Blood
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(220.dp)) {
            drawCircle(accent.copy(alpha = 0.2f), size.minDimension / 2 * full)
            drawCircle(accent.copy(alpha = 0.35f), size.minDimension / 2 * full * 0.7f)
        }
        Big(if (running) PHASES[step % 4] else if (finished) "Done" else "Ready", 22)
    }
    Pill(if (running) "Stop" else "Start one minute", Modifier.fillMaxWidth(), primary = !running) { finished = false; running = !running }
}

private fun hours(minutes: Int) = "${minutes / 60}h ${minutes % 60}m"

@Composable
private fun Sleep(s: Store) {
    val today = s.today.value
    var typing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val since = s["sleepStart"]?.toLongOrNull()
    if (since == null) Pill("Going to sleep", Modifier.fillMaxWidth(), primary = true) { s["sleepStart"] = System.currentTimeMillis().toString(); message = "" }
    else {
        Panel { Big("Sleeping", 32); Small("Since ${clock(since)}. Put the phone away") }
        Pill("I'm awake", Modifier.fillMaxWidth(), primary = true) {
            val minutes = ((System.currentTimeMillis() - since) / 60_000).toInt()
            if (minutes in 30..960) { s["sleep:${s.today.value}"] = minutes.toString(); message = "Saved ${hours(minutes)}" }
            else message = "That wasn't between 30 minutes and 16 hours, so nothing was saved"
            s["sleepStart"] = null
        }
    }
    if (message.isNotEmpty()) Small(message, Bone)
    Pill("Enter last night's hours", Modifier.fillMaxWidth()) { typing = true }
    Section("Last 7 nights", "7h or more earns 100 XP")
    Panel {
        (0L..6L).forEach { back ->
            val day = today.minusDays(back)
            val minutes = s.int("sleep:$day", 0)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Small(day.format(SHORT_DAY)); Small(if (minutes == 0) "—" else hours(minutes), Bone) }
            Meter(minutes, 480)
        }
    }
    if (typing) Ask("Hours slept", listOf("Hours, like 7.5" to ""), setOf(0), { typing = false }) {
        val h = it[0].replace(',', '.').toFloatOrNull()
        if (h != null && h in 0.5f..16f) { s["sleep:$today"] = (h * 60).toInt().toString(); true } else false
    }
}

val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

@Composable
private fun Runs(s: Store) {
    val today = s.today.value
    var adding by remember { mutableStateOf(false) }
    Pill("Log a run", Modifier.fillMaxWidth(), primary = true) { adding = true }
    Small("+50 XP a kilometre, up to 10 km a day")
    val days = s.keys("runs:").reversed().take(30)
    if (days.isNotEmpty()) Panel {
        days.forEach { key ->
            s.list(key).forEachIndexed { i, line ->
                val km = line.substringBefore('|').toDoubleOrNull() ?: 0.0
                val minutes = line.substringAfter('|').toIntOrNull() ?: 0
                val pace = if (km > 0) (minutes * 60 / km).toInt() else 0
                Item("$km km in $minutes min", "${LocalDate.parse(key.substringAfter(':')).format(SHORT_DAY)} · ${pace / 60}:${"%02d".format(pace % 60)} per km", trailing = {
                    IconBtn(R.drawable.i_trash_2, "Delete run") { s[key] = s.list(key).filterIndexed { j, _ -> j != i }.joinToString("\n").ifEmpty { null } }
                })
            }
        }
    }
    if (adding) Ask("Log a run", listOf("Kilometres" to "", "Minutes" to ""), setOf(0, 1), { adding = false }) {
        val km = it[0].replace(',', '.').toDoubleOrNull()
        val minutes = it[1].toIntOrNull()
        if (km != null && km > 0 && km <= 100 && minutes != null && minutes in 1..1000) { s.add("runs:$today", "$km|$minutes"); true } else false
    }
}

@Composable
private fun Spending(s: Store) {
    val today = s.today.value
    var adding by remember { mutableStateOf(false) }
    val month = s.keys("spend:${today.toString().take(7)}").reversed()
    fun amount(line: String) = line.substringBefore('|').toIntOrNull() ?: 0
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Small("Today"); Big("₹${s.list("spend:$today").sumOf(::amount)}", 32) }
            Column(horizontalAlignment = Alignment.End) { Small("This month"); Big("₹${month.sumOf { k -> s.list(k).sumOf(::amount) }}", 32) }
        }
    }
    Pill("Add expense", Modifier.fillMaxWidth(), primary = true) { adding = true }
    if (month.isNotEmpty()) Panel {
        month.forEach { key ->
            s.list(key).forEachIndexed { i, line ->
                Item(line.substringAfter('|').ifEmpty { "Expense" }, LocalDate.parse(key.substringAfter(':')).format(SHORT_DAY), trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Big("₹${amount(line)}", 18)
                        IconBtn(R.drawable.i_trash_2, "Delete expense") { s[key] = s.list(key).filterIndexed { j, _ -> j != i }.joinToString("\n").ifEmpty { null } }
                    }
                })
            }
        }
    }
    if (adding) Ask("Add expense", listOf("Rupees" to "", "For" to ""), setOf(0), { adding = false }) {
        val rupees = it[0].toIntOrNull()
        if (rupees != null && rupees > 0) { s.add("spend:$today", "$rupees|${clean(it[1])}"); true } else false
    }
}

/** Foreground time per launchable app since midnight, longest first. */
private fun usage(context: Context): List<Pair<String, Long>> {
    val now = System.currentTimeMillis()
    val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(midnight, now) ?: return emptyList()
    val seen = mutableListOf<Triple<String, Boolean, Long>>()
    val e = UsageEvents.Event()
    while (events.getNextEvent(e)) {
        val resumed = e.eventType == UsageEvents.Event.ACTIVITY_RESUMED
        if (resumed || e.eventType == UsageEvents.Event.ACTIVITY_PAUSED || e.eventType == UsageEvents.Event.ACTIVITY_STOPPED)
            seen.add(Triple("${e.packageName}/${e.className}", resumed, e.timeStamp))
    }
    val apps = context.packageManager
    val home = apps.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
    return foreground(seen, now).filter { it.key != home && it.value >= 60_000 && apps.getLaunchIntentForPackage(it.key) != null }
        .map { apps.getApplicationLabel(apps.getApplicationInfo(it.key, 0)).toString() to it.value }
        .sortedByDescending { it.second }
}

@Composable
private fun ScreenTime(s: Store) {
    val context = LocalContext.current
    val seen = s.resumes.intValue
    val allowed = remember(seen) {
        context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }
    if (!allowed) {
        Panel {
            Body2("Android needs you to switch on usage access for Ritual. The numbers stay on this phone")
            Small("If the switch is greyed out: open Ritual's app info, tap the three dots, then Allow restricted settings")
        }
        Pill("Open usage access", Modifier.fillMaxWidth(), primary = true) {
            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }
        return
    }
    val apps by produceState<List<Pair<String, Long>>?>(null, seen) { value = withContext(Dispatchers.IO) { runCatching { usage(context) }.getOrDefault(emptyList()) } }
    var editing by remember { mutableStateOf(false) }
    val list = apps ?: return LinearProgressIndicator(Modifier.fillMaxWidth(), color = Blood, trackColor = Surface2)
    val total = (list.sumOf { it.second } / 60_000).toInt()
    val limit = s.int("screenLimit", 180)
    Panel(onClick = { editing = true }) {
        Big(hours(total), 40)
        Meter(total, limit)
        Small(if (total <= limit) "${hours(limit - total)} left of your limit. Tap to change it" else "${hours(total - limit)} over your limit. Tap to change it")
    }
    Panel {
        if (list.isEmpty()) Small("Nothing over a minute yet today")
        list.take(10).forEach { (name, millis) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(name, Modifier.weight(1f)); Small(hours((millis / 60_000).toInt()), Bone) }
            Meter((millis / 60_000).toInt(), maxOf(1, total))
        }
    }
    if (editing) Ask("Daily limit", listOf("Minutes" to limit.toString()), setOf(0), { editing = false }) {
        val n = it[0].toIntOrNull()
        if (n != null && n in 1..1440) { s["screenLimit"] = n.toString(); true } else false
    }
}

@Composable
private fun Bucket(s: Store) {
    var adding by remember { mutableStateOf(false) }
    val items = s.list("bucket").map { it.substringBefore('|') to it.substringAfter('|', "") }
    fun save(next: List<Pair<String, String>>) { s["bucket"] = next.joinToString("\n") { "${it.first}|${it.second}" } }
    Pill("Add to the list", Modifier.fillMaxWidth(), primary = true) { adding = true }
    Small("+300 XP when you tick one off")
    if (items.isNotEmpty()) Panel {
        items.forEach { (name, done) ->
            Check(name, done.isNotEmpty(), done.ifEmpty { null }?.let { "Done ${LocalDate.parse(it).format(SHORT_DAY)}" }, {
                val day = if (done.isEmpty()) s.today.value else LocalDate.parse(done)
                s.setDid("K", name, done.isEmpty(), day)
                save(items.map { if (it.first == name) name to (if (done.isEmpty()) day.toString() else "") else it })
            }) { IconBtn(R.drawable.i_trash_2, "Remove $name") { save(items.filter { it.first != name }) } }
        }
    }
    if (adding) Ask("Something to do once", listOf("What" to ""), onClose = { adding = false }) {
        val name = clean(it[0])
        if (name.isNotEmpty() && items.none { i -> i.first == name }) { save(items + (name to "")); true } else false
    }
}

@Composable
private fun Gratitude(s: Store) {
    val key = "thanks:${s.today.value}"
    val saved = s.list(key)
    val fields = remember(key) { mutableStateListOf(*Array(3) { saved.getOrElse(it) { "" } }) }
    var message by remember { mutableStateOf("") }
    fields.indices.forEach { i ->
        OutlinedTextField(fields[i], { fields[i] = it; message = "" }, Modifier.fillMaxWidth(), label = { Text("Good thing ${i + 1}") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
    }
    Pill("Save · +50 XP", Modifier.fillMaxWidth(), primary = true) {
        s[key] = fields.map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { null }
        message = "Saved"
    }
    if (message.isNotEmpty()) Small(message, Bone)
    val past = s.keys("thanks:").filter { it != key }.reversed().take(14)
    if (past.isNotEmpty()) {
        Section("Earlier")
        Panel { past.forEach { k -> Small(LocalDate.parse(k.substringAfter(':')).format(SHORT_DAY)); s.list(k).forEach { Body(it) } } }
    }
}
