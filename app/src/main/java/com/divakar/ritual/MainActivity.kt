package com.divakar.ritual

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import java.time.LocalDate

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
        val now = LocalDate.now()
        store.today.value = now
        readSteps(this) { store["steps:$now"] = it.toString() }
    }
}

@Composable
private fun Page(modifier: Modifier = Modifier, pageKey: Any, content: @Composable ColumnScope.() -> Unit) = key(pageKey) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), content = content,
    )
}

@Composable
private fun Home(s: Store) {
    var tab by rememberSaveable { mutableStateOf("Today") }
    var machines by rememberSaveable { mutableStateOf(false) }
    BackHandler(machines || tab != "Today") { if (machines) machines = false else tab = "Today" }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Page(Modifier.weight(1f), if (machines) "machines" else tab) {
            if (machines) {
                Machines(s)
                Pill("Done", Modifier.fillMaxWidth(), primary = true) { machines = false }
            } else when (tab) {
                "Today" -> Today(s) { tab = "Gym" }
                "Food" -> FoodTab(s)
                "Gym" -> Gym(s) { machines = true }
                else -> Progress(s)
            }
        }
        RestTimer()
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Today", "Food", "Gym", "Progress").forEach { name ->
                val on = name == tab
                Box(
                    Modifier.weight(1f).height(56.dp).clip(CircleShape).background(if (on) Surface2 else Color.Black)
                        .selectable(selected = on, role = Role.Tab) { tab = name; machines = false },
                    contentAlignment = Alignment.Center,
                ) { Text(name, color = if (on) Bone else Muted, fontSize = 14.sp) }
            }
        }
    }
}

@Composable
private fun Onboarding(s: Store) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var kg by rememberSaveable { mutableFloatStateOf(50f) }
    var cm by rememberSaveable { mutableFloatStateOf(168f) }
    var age by rememberSaveable { mutableFloatStateOf(20f) }
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Page(Modifier.weight(1f), step) {
            when (step) {
                0 -> { Big("What do you weigh?", 48); Ruler(kg, { kg = it }, 30f..150f, 0.5f, "kg") }
                1 -> { Big("How tall are you?", 48); Ruler(cm, { cm = it }, 130f..210f, 1f, "cm"); Small("5′6″ is 168 cm, 5′7″ is 170 cm") }
                2 -> { Big("How old are you?", 48); Ruler(age, { age = it }, 18f..70f, 1f, "yrs") }
                3 -> Machines(s)
                else -> {
                    val t = targets(kg, cm.toInt(), age.toInt())
                    Big("Your ritual", 48); Big("${t.kcal}", 96, Blood)
                    Body("kcal a day for a lean bulk")
                    Small("${t.protein} g protein · ${t.carbs} g carbs · ${t.fat} g fat\n5 training days: Mon, Tue, Wed, Fri, Sat\n2 sets per exercise for the first 2 weeks\nEstimates for a male, moderately active")
                    val bmi = kg / (cm / 100 * cm / 100)
                    if (bmi >= 23) Small("At your size a bulk may not suit you. Edit the calories in Progress", Bone)
                }
            }
        }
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
