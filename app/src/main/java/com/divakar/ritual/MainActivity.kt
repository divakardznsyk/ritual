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
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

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
                    if (store["start"] == null) Onboarding(store)
                    else if (store["quiz"] == null) Quiz(store) {}
                    else Home(store)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val now = LocalDate.now()
        store.today.value = now
        store.resumes.intValue++
        store.settle()
        schedule(this)
        readSteps(this) { store["steps:$now"] = it.toString() }
    }
}

@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

/**
 * `over` is a full-screen layer above the tabs: a name, or "name:argument" such as "add:Lunch",
 * "ex:<day>:<slot>", "tool:Focus" or "journal:<date>".
 */
@Composable
private fun Home(s: Store) {
    var tab by rememberSaveable { mutableStateOf("Today") }
    var over by rememberSaveable { mutableStateOf("") }
    var daysBack by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableStateOf("Mine") }
    val date = s.today.value.minusDays(daysBack.toLong())
    val back = { over = if (over.startsWith("session:")) "journal:${s.today.value}" else "" }
    BackHandler(over != "" || tab != "Today") { if (over != "") back() else tab = "Today" }
    if (over == "quiz") return Quiz(s) { over = "" }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        AnimatedContent(
            over.ifEmpty { tab }, Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) }, label = "page",
        ) { page ->
            Page(Modifier.fillMaxSize()) {
                val open: (String) -> Unit = { over = it }
                val name = page.substringBefore(':')
                val argument = page.substringAfter(':', "")
                when (name) {
                    "machines" -> { Header("My gym", back = back); Machines(s) }
                    "add" -> AddFood(s, date, argument, back)
                    "ex" -> ExerciseScreen(s, DayOfWeek.valueOf(argument.substringBefore(':')), argument.substringAfter(':'), open, back)
                    "tool" -> ToolScreen(s, argument, back)
                    "panic" -> PanicScreen(s, argument, back)
                    "challenge" -> ChallengeScreen(s, argument, back)
                    "challenges" -> { Header("Challenges", back = back); ChallengeList(s, open) }
                    "read" -> ReadScreen(s, argument, back)
                    "journal" -> JournalScreen(s, LocalDate.parse(argument), open, back)
                    "session" -> SessionScreen(s, argument, back)
                    "days" -> Days(s, open, back)
                    "awards" -> AwardsScreen(s, back)
                    "walls" -> Wallpapers(s, back)
                    "Today" -> Today(s) { daysBack = 0; tab = it }
                    "Food" -> FoodScreen(s, date, { daysBack = ChronoUnit.DAYS.between(it, s.today.value).toInt() }, open)
                    "Workout" -> Workout(s, open)
                    "Quests" -> Quests(s, section, { section = it }, open)
                    "Me" -> Me(s, open)
                }
            }
        }
        RestTimer()
        if (over == "") Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f).clip(CircleShape).background(Surface2).padding(4.dp)) {
                NavItem("Today", R.drawable.i_house, tab) { tab = it }
                NavItem("Food", R.drawable.i_utensils, tab) { tab = it; daysBack = 0 }
                NavItem("Workout", R.drawable.i_dumbbell, tab) { tab = it }
                NavItem("Quests", R.drawable.i_compass, tab) { tab = it }
                NavItem("Me", R.drawable.i_user, tab) { tab = it }
            }
            IconBtn(R.drawable.i_plus, "Log food", Modifier.size(64.dp), Blood) {
                if (tab != "Food") daysBack = 0
                over = "add:" + mealAt(LocalTime.now().hour)
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(name: String, icon: Int, tab: String, select: (String) -> Unit) {
    val on = name == tab
    Box(
        Modifier.weight(1f).height(56.dp).clip(CircleShape).background(if (on) Bone else Surface2)
            .selectable(selected = on, role = Role.Tab) { select(name) },
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, if (on) Color.Black else Muted, label = name) }
}

@Composable
private fun Onboarding(s: Store) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var kg by rememberSaveable { mutableFloatStateOf(50f) }
    var cm by rememberSaveable { mutableFloatStateOf(168f) }
    var age by rememberSaveable { mutableFloatStateOf(20f) }
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        key(step) { Page(Modifier.weight(1f)) {
            when (step) {
                0 -> { Big("What do you weigh?", 48); Ruler(kg, { kg = it }, 30f..150f, 0.5f, "kg") }
                1 -> { Big("How tall are you?", 48); Ruler(cm, { cm = it }, 130f..210f, 1f, "cm"); Small("5′6″ is 168 cm, 5′7″ is 170 cm") }
                2 -> { Big("How old are you?", 48); Ruler(age, { age = it }, 18f..70f, 1f, "yrs") }
                3 -> { Big("What's in your gym", 40); Machines(s) }
                else -> {
                    val t = targets(kg, cm.toInt(), age.toInt())
                    Big("Your ritual", 48); Big("${t.kcal}", 96, Blood)
                    Body("kcal a day for a lean bulk")
                    Small("${t.protein} g protein · ${t.carbs} g carbs · ${t.fat} g fat\n5 training days, Monday to Friday. Change them in Workout\n2 sets per exercise for the first 2 weeks\nEstimates for a male, moderately active")
                    val bmi = kg / (cm / 100 * cm / 100)
                    if (bmi >= 23) Small("At your size a bulk may not suit you. Edit the calories in Me", Bone)
                }
            }
        } }
        Pill(if (step < 4) "Next" else "Start", Modifier.fillMaxWidth().padding(16.dp), primary = true) {
            if (step < 4) step++ else {
                val t = targets(kg, cm.toInt(), age.toInt())
                s["kcal"] = t.kcal.toString(); s["protein"] = t.protein.toString()
                s["carbs"] = t.carbs.toString(); s["fat"] = t.fat.toString()
                s["bw:${s.today.value}"] = kg.toString()
                s["start"] = s.today.value.toString()
            }
        }
    }
}
