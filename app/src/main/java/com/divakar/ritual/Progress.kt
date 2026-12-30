package com.divakar.ritual

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val WEEKS = 16

/** Body weight, how often you trained, and your strongest lifts, over all time. */
@Composable
fun ProgressScreen(s: Store, close: () -> Unit) {
    val exercises = rememberExercises()
    val context = LocalContext.current
    val today = s.today.value
    val log = s.log()
    val weights = s.weights().toSortedMap()
    val now = weights.values.lastOrNull()
    val goal = s["bwgoal"]?.toFloatOrNull()
    var logging by remember { mutableStateOf(false) }
    var aiming by remember { mutableStateOf(false) }

    Header("Progress", back = close)

    Panel {
        Small("Body weight")
        Big(now?.let { "${kgText(it)} kg" } ?: "Not logged", 40)
        val first = weights.entries.firstOrNull()
        if (first != null && weights.size > 1) {
            val change = now!! - first.value
            Small("${if (change >= 0) "+" else "−"}${kgText(round1(kotlin.math.abs(change)))} kg since ${first.key.format(DateTimeFormatter.ofPattern("d MMM"))}", Bone)
        }
        if (goal != null) Small("Goal ${kgText(goal)} kg", Bone)
        if (weights.size > 1) WeightChart(weights.values.toList().takeLast(16), goal)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Log weight", Modifier.weight(1f), primary = true) { logging = true }
            Pill(if (goal == null) "Set goal" else "Change goal", Modifier.weight(1f)) { aiming = true }
        }
    }
    if (logging) Ask("Body weight today", listOf("kg" to (now?.let(::kgText) ?: "")), setOf(0), { logging = false }) { v ->
        val w = v[0].replace(',', '.').toFloatOrNull()?.takeIf { it in 20f..300f } ?: return@Ask false
        s["bw:$today"] = w.toString(); true
    }
    if (aiming) Ask("Goal weight", listOf("kg" to (goal?.let(::kgText) ?: "")), setOf(0), { aiming = false }) { v ->
        val w = v[0].replace(',', '.').toFloatOrNull()?.takeIf { it in 20f..300f } ?: return@Ask false
        s["bwgoal"] = w.toString(); true
    }

    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks((WEEKS - 1).toLong())
    val trained = { d: LocalDate -> log[d]?.isNotEmpty() == true }
    Section("Consistency")
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Small("Last $WEEKS weeks"); Small("${(0 until WEEKS * 7).count { monday.plusDays(it.toLong()).let { d -> d <= today && trained(d) } }} days trained")
        }
        Canvas(Modifier.fillMaxWidth().aspectRatio(WEEKS / 7f)) {
            val gap = 4.dp.toPx()
            val cell = (size.width - (WEEKS - 1) * gap) / WEEKS
            for (w in 0 until WEEKS) for (d in 0..6) {
                val date = monday.plusDays((w * 7 + d).toLong())
                if (date > today) continue
                drawRoundRect(if (trained(date)) Blood else Surface2, Offset(w * (cell + gap), d * (cell + gap)), Size(cell, cell), CornerRadius(3.dp.toPx()))
            }
        }
    }

    val best = bests(log).take(8)
    if (best.isNotEmpty()) {
        Section("Strongest lifts")
        Panel {
            best.forEach { (ex, e1) ->
                Item(
                    exercises[ex]?.name ?: ex, "${kgText(round1(e1))} kg est. one-rep max" + (now?.let { " · ${"%.1f".format(e1 / it)}× body weight" } ?: ""),
                    leading = { Photo(ex, Modifier.size(48.dp)) },
                )
            }
        }
    }

    Section("Back up")
    Small("Every set and body weight you've logged, as a CSV you can send to yourself. Nothing leaves your phone otherwise")
    Pill("Export data", Modifier.fillMaxWidth()) {
        // shortcut: shared as text, which fits a few years of sets; a file share is needed beyond that
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Ritual data").putExtra(Intent.EXTRA_TEXT, csv(log, weights))
        context.startActivity(Intent.createChooser(send, "Export data"))
    }
}

@Composable
private fun WeightChart(values: List<Float>, goal: Float?) {
    val all = values + listOfNotNull(goal)
    val low = all.min() - 1f
    val high = all.max() + 1f
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val y = { v: Float -> size.height * (1 - (v - low) / (high - low)) }
        val x = { i: Int -> size.width * i / (values.size - 1).coerceAtLeast(1) }
        if (goal != null) drawLine(Muted, Offset(0f, y(goal)), Offset(size.width, y(goal)), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f)))
        val line = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
        drawPath(line, Blood, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(Blood, 5.dp.toPx(), Offset(x(values.size - 1), y(values.last())))
    }
}
