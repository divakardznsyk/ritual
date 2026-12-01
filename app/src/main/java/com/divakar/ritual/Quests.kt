package com.divakar.ritual

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun questOf(day: LocalDate) = QUESTS[Math.floorMod(day.toEpochDay(), QUESTS.size.toLong()).toInt()]
private fun hobbyOf(day: LocalDate) = HOBBIES[Math.floorMod(day.toEpochDay(), HOBBIES.size.toLong()).toInt()]
private fun daysSince(from: LocalDate, to: LocalDate) = ChronoUnit.DAYS.between(from, to).toInt()

@Composable
fun Quests(s: Store, section: String, pick: (String) -> Unit, open: (String) -> Unit) {
    Header("Quests")
    Segments(listOf("Mine", "Explore", "Growth", "Tools"), section, pick)
    when (section) {
        "Mine" -> Mine(s, open) { pick("Explore") }
        "Explore" -> Explore(s, open)
        "Growth" -> Growth(s, open)
        else -> ToolGrid(open)
    }
}

@Composable
private fun Mine(s: Store, open: (String) -> Unit, explore: () -> Unit) {
    val today = s.today.value
    val quest = questOf(today)
    Panel {
        Small("Today's side quest · +200 XP")
        Big(quest, 22)
        val done = s.did("Q", quest)
        Pill(if (done) "Done. Tap to undo" else "I did it", Modifier.fillMaxWidth(), primary = !done) { s.setDid("Q", quest, !done) }
    }

    val active = s.pledged.filter { !it.paused }
    if (active.isEmpty()) {
        Small("Nothing started yet. Habits take 22 days, quitting takes 90")
        Pill("Explore habits and hobbies", Modifier.fillMaxWidth(), onClick = explore)
    }
    listOf("H" to "Habits", "B" to "Hobbies", "V" to "Quitting", "C" to "Challenges").forEach { (kind, title) ->
        val mine = active.filter { it.kind == kind }
        if (mine.isNotEmpty()) {
            Section(title)
            mine.forEach { PledgeCard(s, it, open) }
        }
    }

    val paused = s.pledged.filter { it.paused }
    if (paused.isNotEmpty()) {
        Section("Paused")
        Panel {
            paused.forEach { p ->
                Item(p.name, trailing = {
                    Row {
                        TextButton({ s.setPaused(p, false) }) { Text("Resume", color = Bone) }
                        IconBtn(R.drawable.i_trash_2, "Remove ${p.name}") { s.drop(p) }
                    }
                })
            }
        }
    }
}

@Composable
private fun PledgeCard(s: Store, p: Pledge, open: (String) -> Unit) {
    val today = s.today.value
    var removing by remember(p) { mutableStateOf(false) }
    Panel(onClick = if (p.kind == "C") ({ open("challenge:${p.name}") }) else null) {
        Body(p.name)
        when (p.kind) {
            "H" -> {
                val n = daysDone(p.since, today) { p.name in s.list("done:$it") }
                Small(if (n >= 22) "Habit built. $n days done" else "Day $n of 22 · tick it on Today")
                Meter(n, 22)
            }
            "B" -> {
                Small("Done on ${s.daysWith("B", p.name).size} days")
                val done = s.did("B", p.name)
                Pill(if (done) "Done today. Tap to undo" else "Did it today · +100 XP", Modifier.fillMaxWidth(), primary = !done) { s.setDid("B", p.name, !done) }
            }
            "V" -> {
                val n = daysSince(p.since, today)
                Small(if (n >= 90) "$n days clean. Goal reached" else "$n of 90 days clean")
                Meter(n, 90)
                Pill("Panic button", Modifier.fillMaxWidth(), primary = true) { open("panic:${p.name}") }
            }
            else -> {
                val c = CHALLENGES.firstOrNull { it.name == p.name }
                if (c != null) {
                    val n = challengeDay(s, c, p)
                    Small("$n of ${c.days} days")
                    Meter(n, c.days)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton({ s.setPaused(p, true) }) { Text("Pause", color = Muted) }
            TextButton({ removing = true }) { Text("Remove", color = Muted) }
        }
    }
    if (removing) Ask("Remove ${p.name}?", emptyList(), onClose = { removing = false }) { s.drop(p); true }
}

private fun challengeDay(s: Store, c: Challenge, p: Pledge): Int {
    val done = s.daysWith("C", c.name).filter { !it.isBefore(p.since) }.toSet()
    return if (c.strict) streaks(done, s.today.value).first else done.size
}

@Composable
private fun Explore(s: Store, open: (String) -> Unit) {
    val today = s.today.value
    var all by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf("") }

    val hobby = hobbyOf(today)
    val started = s.pledged.map { it.kind to it.name }.toSet()
    Panel {
        Small("Hobby to discover today")
        Big(hobby, 22)
        if ("B" to hobby in started) Small("In your list") else Pill("Start", Modifier.fillMaxWidth(), primary = true) { s.pledge("B", hobby) }
    }

    Section("Side quests", "+200 XP each, 3 a day")
    Panel {
        val shown = if (all == "Q") QUESTS else List(5) { questOf(today.plusDays(it + 1L)) }
        shown.forEach { q -> Check(q, s.did("Q", q), toggle = { s.setDid("Q", q, !s.did("Q", q)) }) }
        if (all != "Q") TextButton({ all = "Q" }) { Text("All ${QUESTS.size} quests", color = Muted) }
    }

    listOf(
        Triple("H", "Habits", HABITS), Triple("B", "Hobbies", HOBBIES), Triple("V", "Quit something", VICES),
    ).forEach { (kind, title, catalog) ->
        Section(title)
        Panel {
            (if (all == kind) catalog else catalog.take(5)).forEach { name ->
                Item(name, trailing = {
                    if (kind to name in started) Glyph(R.drawable.i_check, Blood, 24.dp, "Started")
                    else IconBtn(R.drawable.i_plus, "Start $name", fill = Blood) { s.pledge(kind, name) }
                })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (all != kind) TextButton({ all = kind }) { Text("Show all", color = Muted) } else Spacer(Modifier)
                TextButton({ creating = kind }) { Text("Create your own", color = Bone) }
            }
        }
    }
    Pill("Challenges", Modifier.fillMaxWidth()) { open("challenges") }

    if (creating != "") Ask(
        when (creating) { "H" -> "New habit"; "B" -> "New hobby"; else -> "Quit what?" },
        listOf("Name" to ""), onClose = { creating = "" },
    ) { if (clean(it[0]).isEmpty()) false else { s.pledge(creating, it[0]); true } }
}

@Composable
fun ChallengeList(s: Store, open: (String) -> Unit) = Panel {
    CHALLENGES.forEach { c ->
        val joined = s.pledged.any { it.kind == "C" && it.name == c.name }
        Item(c.name, "${c.days} days" + if (joined) " · joined" else "", { open("challenge:${c.name}") }, trailing = { Glyph(R.drawable.i_chevron_right, Muted) })
    }
}

@Composable
private fun Growth(s: Store, open: (String) -> Unit) {
    Section("Challenges")
    ChallengeList(s, open)
    listOf("Lessons" to LESSONS, "Book ideas" to BOOKS).forEach { (title, reads) ->
        Section(title)
        Panel {
            val read = s.keys("did:").flatMap { s.list(it) }.toSet()
            reads.forEach { l ->
                Item(l.title, l.tag, { open("read:${l.title}") }, trailing = {
                    if ("L|${l.title}" in read) Glyph(R.drawable.i_check, Blood, 24.dp, "Read") else Glyph(R.drawable.i_chevron_right, Muted)
                })
            }
        }
    }
}

@Composable
fun ReadScreen(s: Store, title: String, close: () -> Unit) {
    val lesson = (LESSONS + BOOKS).firstOrNull { it.title == title } ?: return
    Header(lesson.title, lesson.tag, close)
    Panel { Body2(lesson.body) }
    Panel { Small("Try this"); Big(lesson.action, 20) }
    if (s.keys("did:").any { "L|$title" in s.list(it) }) Small("Read. Nice")
    else Pill("Mark as read · +100 XP", Modifier.fillMaxWidth(), primary = true) { s.setDid("L", title, true); close() }
}

/** Running text, never cut off. */
@Composable
fun Body2(text: String) = Text(text, color = Bone, fontFamily = Sans, style = MaterialTheme.typography.bodyLarge)

@Composable
fun ChallengeScreen(s: Store, name: String, close: () -> Unit) {
    val c = CHALLENGES.firstOrNull { it.name == name } ?: return
    val today = s.today.value
    val p = s.pledged.firstOrNull { it.kind == "C" && it.name == name }
    Header(c.name, "${c.days} days" + if (c.strict) " · a missed day restarts the count" else "", close)
    if (p == null || p.paused) {
        Panel { c.rules.forEach { Item(it) } }
        Pill(if (p == null) "Start challenge" else "Resume", Modifier.fillMaxWidth(), primary = true) { s.pledge("C", name) }
        return
    }
    val n = challengeDay(s, c, p)
    Panel {
        Big("$n of ${c.days}", 40)
        Meter(n, c.days)
        if (n >= c.days) Body("Challenge complete")
    }
    Section("Today", "+150 XP when all are ticked")
    Panel {
        val key = "ch:$name:$today"
        val done = s.list(key)
        c.rules.forEach { rule ->
            Check(rule, rule in done, toggle = {
                val next = if (rule in done) done - rule else done + rule
                s[key] = next.joinToString("\n")
                s.setDid("C", name, next.containsAll(c.rules))
            })
        }
    }
    Pill("Pause", Modifier.fillMaxWidth()) { s.setPaused(p, true); close() }
}

@Composable
fun PanicScreen(s: Store, name: String, close: () -> Unit) {
    val p = s.pledged.firstOrNull { it.kind == "V" && it.name == name } ?: return
    var confirming by remember { mutableStateOf(false) }
    val web = LocalUriHandler.current
    Header("Hold on", name, close)
    Panel { Big("An urge rises, peaks and passes. Breathe through this one", 20) }
    Breathe(s)
    Section("Do one of these instead")
    Panel { URGE_SWAPS.forEach { Item(it) } }
    Pill("I held on · +50 XP", Modifier.fillMaxWidth(), primary = true) { s.setDid("U", "$name ${System.currentTimeMillis()}", true); close() }
    Pill("I slipped", Modifier.fillMaxWidth()) { confirming = true }
    Panel(onClick = { runCatching { web.openUri("tel:14416") } }) {
        Small("If this feels bigger than you, talk to a doctor or counsellor. In India, Tele-MANAS is free: call 14416", Bone)
    }
    if (confirming) {
        val cost = RELAPSE_COST * s.penaltyPercent / 100
        AlertDialog(
            onDismissRequest = { confirming = false }, containerColor = Surface1, title = { Big("Start again today?", 22) },
            text = { Small("The day count goes back to 0" + (if (cost > 0) " and you lose $cost XP" else "") + ". The days you did still happened", Bone) },
            confirmButton = { TextButton({ s.relapse(p); confirming = false; close() }) { Text("Restart", color = Bone) } },
            dismissButton = { TextButton({ confirming = false }) { Text("Cancel", color = Muted) } },
        )
    }
}
