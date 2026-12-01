package com.divakar.ritual

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val TONES = listOf("Positive", "Stoic", "Harsh", "Off")

/** The start quiz. Every answer is saved as it's tapped, so closing the app loses nothing. */
@Composable
fun Quiz(s: Store, close: () -> Unit) {
    val context = LocalContext.current
    fun answer(id: String) = s["q:$id"]?.toIntOrNull()
    var step by rememberSaveable {
        val unanswered = QUIZ.indexOfFirst { answer(it.id) == null }
        mutableIntStateOf(if (s["quiz"] != null) 0 else if (unanswered < 0) QUIZ.size else unanswered)
    }
    BackHandler(step > 0) { step-- }
    val dropped = remember { mutableStateListOf<String>() }
    val plan = recommend(::answer)

    fun finish(chosen: List<Pair<String, String>>, tone: String) {
        s["tone"] = tone
        s["difficulty"] = QUIZ.first { it.id == "level" }.options[answer("level") ?: 1]
        if (s["committed"] == null) s["committed"] = s.today.value.toString()
        chosen.forEach { (kind, name) -> s.pledge(kind, name) }
        s["quiz"] = startStats(::answer).joinToString(",")
        schedule(context)
        close()
    }
    val tone = answer("tone")?.let { TONES[it] } ?: "Off"
    val chosen = plan.filter { it.second !in dropped }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        finish(chosen, if (granted) tone else "Off")
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Meter(step, QUIZ.size, Modifier.weight(1f))
            TextButton({
                // Skipping keeps what was already set and adds nothing
                if (s["quiz"] == null) s["quiz"] = startStats(::answer).joinToString(",")
                close()
            }) { Text("Skip", color = Muted) }
        }
        key(step) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step < QUIZ.size) {
                    val q = QUIZ[step]
                    Big(q.ask, 32)
                    Spacer(Modifier.height(8.dp))
                    q.options.forEachIndexed { i, option ->
                        Pill(option, Modifier.fillMaxWidth(), primary = answer(q.id) == i) { s["q:${q.id}"] = i.toString(); step++ }
                    }
                } else {
                    val stats = startStats(::answer)
                    Big("Your starting point", 32)
                    Panel {
                        Big("%.1f points".format(stats.sum() * 10 / POINT_XP.toFloat()), 40)
                        PILLARS.forEachIndexed { i, name ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Small(name); Small("${stats[i]}", Bone) }
                            Meter(stats[i], 100)
                        }
                    }
                    Section("Your day one", "Untick what you don't want")
                    Panel {
                        plan.forEach { (kind, name) ->
                            val on = name !in dropped
                            Check(name, on, when (kind) { "H" -> "Habit, 22 days"; "V" -> "Quit, 90 days"; else -> "Hobby" }, { if (on) dropped.add(name) else dropped.remove(name) })
                        }
                    }
                }
            }
        }
        if (step >= QUIZ.size) Pill("Commit to 90 days", Modifier.fillMaxWidth(), primary = true) {
            if (tone == "Off") finish(chosen, tone) else allow.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
