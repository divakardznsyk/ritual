package com.divakar.ritual

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        store = Store(applicationContext)
        setContent {
            MaterialTheme(darkColorScheme(primary = Blood, onPrimary = Color.White, background = Color.Black, surface = Color.Black, onSurface = Bone)) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) {
                    if (store["start"] == null) Onboarding(store) else Home(store)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        store.today.value = LocalDate.now()
    }
}

@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

/** `over` is the screen above the workout: "machines", "week", "progress" or "ex:<session>:<slot>". */
@Composable
private fun Home(s: Store) {
    var over by rememberSaveable { mutableStateOf("") }
    val back = { over = "" }
    BackHandler(over != "") { back() }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        AnimatedContent(
            over, Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) }, label = "page",
        ) { page ->
            Page(Modifier.fillMaxSize()) {
                val argument = page.substringAfter(':', "")
                when (page.substringBefore(':')) {
                    "week" -> ReportScreen(s, back)
                    "progress" -> ProgressScreen(s, back)
                    "machines" -> { Header("My gym", back = back); FreeWeights(s); Machines(s); Small("Ritual " + LocalContext.current.let { it.packageManager.getPackageInfo(it.packageName, 0).versionName }) }
                    "ex" -> ExerciseScreen(s, argument.substringBefore(':').toInt(), argument.substringAfter(':'), { over = it }, back)
                    else -> Workout(s) { over = it }
                }
            }
        }
        RestTimer()
    }
}

@Composable
private fun FreeWeights(s: Store) {
    val machines = "Machines first"
    val dumbbells = "Dumbbells first"
    Section("Exercise choice")
    Segments(listOf(machines, dumbbells), if (s.machinesFirst) machines else dumbbells) { s["freeWeights"] = if (it == dumbbells) "1" else "0" }
}

/** Gym, then gym days, then free weights. Nothing is assumed about the gym. */
@Composable
private fun Onboarding(s: Store) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var days by rememberSaveable { mutableStateOf(s.days.map { it.value }) }
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        key(step) { Page(Modifier.weight(1f)) {
            when (step) {
                0 -> {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Surface1), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.logo), null, Modifier.requiredSize(120.dp))
                    }
                    Big("Your 4-day split", 40)
                    Body("Chest, delts and arms. Upper body. Legs and abs. Back and cardio.")
                    Small("2 sets to failure on every lift, after a 5 minute stretch. The app shows what you lifted last time and what to aim for now, and your week report shows which muscles you hit. It repeats on as many days a week as you train. Skip a day and the next gym day does that workout. Eat enough: muscle needs food. Next: your gym, your days, and your stand-ins")
                }
                1 -> { Big("What's in your gym", 40); Machines(s) }
                2 -> {
                    Big("Which days do you train?", 40)
                    Small("Pick as many as you like. The ${SESSIONS.size} workouts repeat across them")
                    Small("The gym is shut on the 2nd and 4th Saturday. Saturday's workout then moves to Sunday if Sunday isn't a gym day")
                    DayOfWeek.values().forEach { k ->
                        val on = k.value in days
                        Check(k.getDisplayName(TextStyle.FULL, Locale.getDefault()), on, toggle = { days = if (on) days - k.value else days + k.value })
                    }
                }
                else -> { Big("Stand-ins", 40); Small("The routine uses its own lifts when your gym has them. When it doesn't, this picks the stand-in. You can change it later in My gym"); FreeWeights(s) }
            }
        } }
        val ready = step != 2 || days.isNotEmpty()
        Pill(if (step < 3) (if (ready) "Next" else "Pick a day") else "Start", Modifier.fillMaxWidth().padding(16.dp), primary = ready) {
            if (!ready) return@Pill
            if (step < 3) step++ else {
                s["gymDays"] = days.sorted().joinToString(",")
                s["start"] = s.today.value.toString()
            }
        }
    }
}
