package com.divakar.ritual

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import java.time.LocalDate
import java.util.Locale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// One accent, one grey family. Cards 24dp, actions are pills. Amber and violet only tell macros apart.
val THEMES = listOf("Crimson" to Color(0xFFE0362C), "Forest" to Color(0xFF2E8B57), "Ocean" to Color(0xFF2F72E0), "Rose" to Color(0xFFD63F7A), "Violet" to Color(0xFF7C55DE))
/** The accent. It keeps its first name; the theme setting changes what it holds. */
var Blood: Color by mutableStateOf(THEMES[0].second)
val Amber = Color(0xFFF0A92E)
val Violet = Color(0xFF9B7BFF)
val Bone = Color(0xFFF2F0EE)
val Muted = Color(0xFF9A9796)
val Surface1 = Color(0xFF141313)
val Surface2 = Color(0xFF252323)
val CardShape = RoundedCornerShape(24.dp)

@OptIn(ExperimentalTextApi::class)
val Sans = FontFamily(listOf(300, 400, 500, 700).map { w ->
    Font(R.font.dm_sans, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
})

@Composable
fun Big(text: String, size: Int = 44, color: Color = Bone, modifier: Modifier = Modifier) = Text(
    text, modifier, color = color,
    style = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.15f).sp,
        letterSpacing = if (size >= 28) (-0.02f).em else 0.em, fontFeatureSettings = "tnum",
    ),
)

@Composable
fun Small(text: String, color: Color = Muted, modifier: Modifier = Modifier) =
    Text(text, modifier, color = color, fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp)

@Composable
fun Body(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = Bone, fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = Surface1, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(CardShape).background(color)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

@Composable
fun Pill(label: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (primary) Blood else Surface2)
            .clickable(role = Role.Button) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 15.sp, textAlign = TextAlign.Center) }
}

@Composable
fun Meter(value: Int, goal: Int, modifier: Modifier = Modifier, color: Color = Blood, track: Color = Surface2) {
    val fill by animateFloatAsState((value / goal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f), tween(250), label = "meter")
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxWidth(fill).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** Open-bottomed progress arc around a number. */
@Composable
fun Gauge(value: Int, goal: Int, size: Dp, content: @Composable ColumnScope.() -> Unit) {
    val sweep by animateFloatAsState((value / goal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) * 270f, tween(300), label = "gauge")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 10.dp.toPx()
            val box = Size(this.size.width - w, this.size.height - w)
            val at = Offset(w / 2, w / 2)
            val stroke = Stroke(w, cap = StrokeCap.Round)
            drawArc(Surface2, 135f, 270f, false, at, box, style = stroke)
            if (sweep > 0f) drawArc(Blood, 135f, sweep, false, at, box, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
fun Macros(eaten: List<Food>, t: Targets) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(
        Macro("Protein", R.drawable.i_drumstick, Blood, eaten.sumOf { it.p }, t.protein),
        Macro("Carbs", R.drawable.i_wheat, Amber, eaten.sumOf { it.c }, t.carbs),
        Macro("Fat", R.drawable.i_nut, Violet, eaten.sumOf { it.f }, t.fat),
    ).forEach { m ->
        Column(Modifier.weight(1f).clip(CardShape).background(Surface1).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Glyph(m.icon, m.color, 16.dp); Small(m.name) }
            Row(verticalAlignment = Alignment.Bottom) { Big("${m.value}", 24); Small("/${m.goal}g", modifier = Modifier.padding(bottom = 4.dp)) }
            Meter(m.value, m.goal, color = m.color)
            Small(if (m.value <= m.goal) "${m.goal - m.value} g left" else "${m.value - m.goal} g over")
        }
    }
}

private class Macro(val name: String, val icon: Int, val color: Color, val value: Int, val goal: Int)

/** Scrollable run of recent days, newest at the right; a red dot marks an earned slide. */
@Composable
fun DateStrip(s: Store, selected: LocalDate, select: (LocalDate) -> Unit) {
    val today = s.today.value
    LazyRow(Modifier.fillMaxWidth(), reverseLayout = true, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(60) { back ->
            val day = today.minusDays(back.toLong())
            val on = day == selected
            Column(
                Modifier.width(44.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Bone else Surface1)
                    .selectable(selected = on, role = Role.Tab) { select(day) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Small(day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()), if (on) Color.Black else Muted)
                Big("${day.dayOfMonth}", 18, if (on) Color.Black else Bone)
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (s["slide:$day"] != null) Blood else Color.Transparent))
            }
        }
    }
}

@Composable
fun Glyph(id: Int, color: Color = Bone, size: Dp = 24.dp, label: String? = null) =
    Icon(painterResource(id), label, Modifier.size(size), tint = color)

@Composable
fun IconBtn(id: Int, label: String, modifier: Modifier = Modifier, fill: Color = Surface2, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier.size(48.dp).clip(CircleShape)
            .clickable(role = Role.Button) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(4.dp).clip(CircleShape).background(fill),
        contentAlignment = Alignment.Center,
    ) { Glyph(id, Color.White, 20.dp, label) }
}

/** Screen title with an optional back arrow and trailing control. */
@Composable
fun Header(title: String, subtitle: String? = null, back: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (back != null) IconBtn(R.drawable.i_chevron_left, "Back", onClick = back)
        Column(Modifier.weight(1f)) {
            if (subtitle != null) Small(subtitle)
            Big(title, 32)
        }
        trailing()
    }

@Composable
fun Section(title: String, trailing: String = "") =
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Big(title, 20); Small(trailing)
    }

/** One line in a list: leading content, title, detail, trailing content. */
@Composable
fun Item(
    title: String, detail: String? = null, onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    leading?.invoke()
    Column(Modifier.weight(1f)) { Body(title); if (detail != null) Small(detail) }
    trailing?.invoke()
}

/** Big number over a draggable tick ruler, with − and + for precise or accessible input. */
@Composable
fun Ruler(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, step: Float, unit: String) {
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    fun snap(v: Float) = ((v / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)
    val shown = if (step >= 1f) value.roundToInt().toString() else "%.1f".format(value)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Pill("−", Modifier.semantics { contentDescription = "Decrease $unit" }) { onChange(snap(value - step)) }
            Row(verticalAlignment = Alignment.Bottom) {
                Big(shown, 96, Blood); Big(" $unit", 28, modifier = Modifier.padding(bottom = 12.dp))
            }
            Pill("+", Modifier.semantics { contentDescription = "Increase $unit" }) { onChange(snap(value + step)) }
        }
        Canvas(Modifier.fillMaxWidth().height(56.dp).pointerInput(range, step) {
            var raw = 0f
            detectHorizontalDragGestures(onDragStart = { raw = current }) { pointer, dx ->
                pointer.consume()
                raw = (raw - dx / 12.dp.toPx() * step).coerceIn(range.start, range.endInclusive)
                val next = snap(raw)
                if (next != current) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); change(next) }
            }
        }) {
            val gap = 12.dp.toPx()
            val centre = (value / step).roundToInt()
            val n = (size.width / gap / 2).toInt() + 1
            for (i in -n..n) {
                val v = (centre + i) * step
                if (v < range.start || v > range.endInclusive) continue
                val x = size.width / 2 + i * gap
                val h = if ((centre + i) % 5 == 0) 28.dp.toPx() else 16.dp.toPx()
                drawLine(Muted.copy(alpha = 0.5f), Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), 1.5.dp.toPx())
            }
            drawLine(Blood, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 3.dp.toPx())
        }
    }
}

val photos = object : LruCache<String, ImageBitmap>(24 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
}

@Composable
fun Photo(id: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val image by produceState(photos.get(id), id) {
        value = photos.get(id) ?: withContext(Dispatchers.IO) {
            context.assets.open("ex/$id.jpg").use { BitmapFactory.decodeStream(it) }.asImageBitmap()
        }.also { photos.put(id, it) }
    }
    val shape = modifier.defaultMinSize(minHeight = 64.dp).clip(RoundedCornerShape(12.dp))
    image?.let { Image(it, null, shape, contentScale = ContentScale.Crop) } ?: Box(shape.background(Surface2))
}

/** Asks for one or more values; Save is ignored until `onSave` accepts them. */
@Composable
fun Ask(title: String, fields: List<Pair<String, String>>, numeric: Set<Int> = emptySet(), onClose: () -> Unit, onSave: (List<String>) -> Boolean) {
    val values = remember { mutableStateListOf(*fields.map { it.second }.toTypedArray()) }
    AlertDialog(
        onDismissRequest = onClose, containerColor = Surface1, title = { Big(title, 28) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEachIndexed { i, f ->
                    OutlinedTextField(values[i], { values[i] = it }, label = { Text(f.first) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (i in numeric) KeyboardType.Decimal else KeyboardType.Text))
                }
            }
        },
        confirmButton = { TextButton({ if (onSave(values.toList())) onClose() }) { Text("Save", color = Bone) } },
        dismissButton = { TextButton(onClose) { Text("Cancel", color = Muted) } },
    )
}

/** The signature: a glass slide, with a drop once the day is complete. */
@Composable
fun Slide(filled: Boolean, today: Boolean, modifier: Modifier = Modifier) = Canvas(modifier.aspectRatio(0.72f)) {
    val r = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
    drawRoundRect(Surface1, cornerRadius = r)
    drawRoundRect(if (today) Bone else Surface2, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    drawLine(Surface2, Offset(0f, size.height * 0.22f), Offset(size.width, size.height * 0.22f), 1.dp.toPx())
    if (filled) {
        val c = Offset(size.width / 2, size.height * 0.6f)
        drawCircle(Blood, size.width * 0.28f, c)
        drawCircle(Color.White.copy(alpha = 0.25f), size.width * 0.07f, c + Offset(-size.width * 0.1f, -size.width * 0.1f))
    }
}

@Composable
fun Segments(options: List<String>, selected: String, select: (String) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Surface1)) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).background(if (on) Blood else Surface1)
                    .selectable(selected = on, role = Role.Tab) { select(option) },
                contentAlignment = Alignment.Center,
            ) { Text(option, color = if (on) Color.White else Muted, fontFamily = Sans, fontSize = 13.sp, maxLines = 1) }
        }
    }

/** A short list to pick one thing from. */
@Composable
fun Choose(title: String, options: List<String>, selected: String, onClose: () -> Unit, onPick: (String) -> Unit) = AlertDialog(
    onDismissRequest = onClose, containerColor = Surface1, title = { Big(title, 22) },
    text = {
        Column {
            options.forEach { option ->
                val on = option == selected
                Row(
                    Modifier.fillMaxWidth().height(48.dp).selectable(selected = on, role = Role.RadioButton) { onPick(option); onClose() },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) { Body(option); if (on) Glyph(R.drawable.i_check, Blood, 20.dp) }
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text("Close", color = Muted) } },
)

/** A ticked or open circle with a title: the one checklist row used everywhere. */
@Composable
fun Check(title: String, on: Boolean, detail: String? = null, toggle: () -> Unit, trailing: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox) { toggle() },
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) Blood else Surface2), contentAlignment = Alignment.Center) {
        if (on) Glyph(R.drawable.i_check, Color.White, 18.dp)
    }
    Column(Modifier.weight(1f)) { Body(title); if (detail != null) Small(detail) }
    trailing()
}
