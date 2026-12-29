package com.divakar.ritual

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier) = Column(modifier) { Big(value, 28); Small(label) }

/** The week as you'd see it in a mirror: each muscle lit by how much of its planned sets you did. */
@Composable
fun ReportScreen(s: Store, close: () -> Unit) {
    val exercises = rememberExercises()
    val today = s.today.value
    var weeksBack by rememberSaveable { mutableIntStateOf(0) }
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks(weeksBack.toLong())
    val r = report(s.log(), monday)
    val day = DateTimeFormatter.ofPattern("d MMM")

    Header("Week report", "${monday.format(day)} – ${monday.plusDays(6).format(day)}", back = close) {
        IconBtn(R.drawable.i_chevron_left, "Earlier week") { weeksBack++ }
        if (weeksBack > 0) IconBtn(R.drawable.i_chevron_right, "Later week") { weeksBack-- }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat("${r.days}/${s.days.size}", "Sessions", Modifier.weight(1f))
        Stat("${r.sets}", "Sets", Modifier.weight(1f))
        Stat("%,d".format(r.kg.toInt()), "kg lifted", Modifier.weight(1.3f))
        Stat("${r.cardioMin}", "Cardio min", Modifier.weight(1f))
    }
    if (r.sets == 0 && r.cardioMin == 0) Small("Nothing logged this week yet")

    val done = MUSCLES.associateWith { m -> ((r.setsBy[m] ?: 0).toFloat() / weekPlan(m, s.days.size).coerceAtLeast(1)).coerceIn(0f, 1f) }
    Panel {
        BodyScan(done)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { Small("Front"); Small("Back") }
        Small("Brighter means more of this week's planned sets done")
    }

    Section("Muscles")
    Panel {
        MUSCLES.filter { it != "Cardio" }.forEach { m ->
            val n = r.setsBy[m] ?: 0
            val plan = weekPlan(m, s.days.size)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Body(m)
                    Small(if (n == 0) "Not trained" else "$n/$plan sets · ${"%,d".format((r.kgBy[m] ?: 0f).toInt())} kg", if (n == 0) Blood else Muted)
                }
                Meter(n, plan)
            }
        }
    }

    if (r.lifts.isNotEmpty()) {
        Section("Top set of each lift")
        Panel {
            r.lifts.forEach { l ->
                Item(
                    exercises[l.ex]?.name ?: l.ex, if (l.kg == 0f) "Bodyweight × ${l.reps}" else "${kgText(l.kg)} kg × ${l.reps}",
                    leading = { Photo(l.ex, Modifier.size(48.dp)) },
                    trailing = {
                        when {
                            l.before == null -> Small("New", Bone)
                            l.kg > l.before -> Small("+${kgText(l.kg - l.before)} kg", Blood)
                            else -> Small("—")
                        }
                    },
                )
            }
        }
    }
}

private class Part(val muscle: String, val x: Float, val y: Float, val w: Float, val h: Float)

// Each figure is drawn in a 100 x 200 box. Shapes are rough on purpose: this is a heat map, not an anatomy chart.
private val ABS = (0..2).flatMap { j -> (0..1).map { i -> Part("Abs", 40.5f + i * 10f, 62f + j * 12f, 9f, 10.5f) } }
private val FRONT = listOf(
    Part("Shoulders", 20f, 36f, 16f, 14f), Part("Shoulders", 64f, 36f, 16f, 14f),
    Part("Chest", 37f, 38f, 12.5f, 20f), Part("Chest", 50.5f, 38f, 12.5f, 20f),
    Part("Biceps", 13f, 52f, 10f, 26f), Part("Biceps", 77f, 52f, 10f, 26f),
    Part("Legs", 35f, 98f, 14f, 56f), Part("Legs", 51f, 98f, 14f, 56f),
    Part("Legs", 36f, 158f, 11f, 34f), Part("Legs", 53f, 158f, 11f, 34f),
) + ABS
private val BACK = listOf(
    Part("Shoulders", 20f, 36f, 16f, 14f), Part("Shoulders", 64f, 36f, 16f, 14f),
    Part("Back", 37f, 36f, 26f, 12f), Part("Back", 33f, 50f, 16f, 34f), Part("Back", 51f, 50f, 16f, 34f),
    Part("Triceps", 13f, 52f, 10f, 26f), Part("Triceps", 77f, 52f, 10f, 26f),
    Part("Legs", 36f, 90f, 28f, 14f), Part("Legs", 35f, 106f, 14f, 48f), Part("Legs", 51f, 106f, 14f, 48f),
    Part("Legs", 36f, 158f, 11f, 34f), Part("Legs", 53f, 158f, 11f, 34f),
)
private val BARE = listOf(Part("", 11f, 80f, 9f, 30f), Part("", 80f, 80f, 9f, 30f), Part("", 44f, 28f, 12f, 8f))

@Composable
private fun BodyScan(done: Map<String, Float>) = Canvas(Modifier.fillMaxWidth().aspectRatio(210f / 200f)) {
    val k = size.width / 210f
    listOf(0f to FRONT, 110f to BACK).forEach { (ox, parts) ->
        drawCircle(Surface2, 11f * k, Offset((ox + 50f) * k, 16f * k))
        (BARE + parts).forEach { p ->
            val level = done[p.muscle] ?: 0f
            drawRoundRect(
                if (level > 0f) lerp(Surface2, Blood, 0.3f + 0.7f * level) else Surface2,
                Offset((ox + p.x) * k, p.y * k), Size(p.w * k, p.h * k), CornerRadius(3f * k),
            )
        }
    }
}
