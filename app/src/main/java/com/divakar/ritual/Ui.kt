package com.divakar.ritual

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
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

// One accent, one grey family. Cards 20dp, actions are pills.
val Blood = Color(0xFFD7202D)
val Bone = Color(0xFFF2F0EE)
val Muted = Color(0xFF9A9796)
val Surface1 = Color(0xFF151414)
val Surface2 = Color(0xFF232121)
val CardShape = RoundedCornerShape(20.dp)

private val Display = FontFamily(Font(R.font.barlow_condensed))

@Composable
fun Big(text: String, size: Int = 44, color: Color = Bone, modifier: Modifier = Modifier) = Text(
    text, modifier, color = color,
    style = TextStyle(fontFamily = Display, fontSize = size.sp, lineHeight = (size * 0.98f).sp, fontFeatureSettings = "tnum"),
)

@Composable
fun Small(text: String, color: Color = Muted, modifier: Modifier = Modifier) =
    Text(text, modifier, color = color, fontSize = 14.sp, lineHeight = 20.sp)

@Composable
fun Body(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = Bone, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(CardShape).background(Surface1)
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
    ) { Text(label, color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center) }
}

@Composable
fun Meter(value: Int, goal: Int, modifier: Modifier = Modifier, color: Color = Blood) =
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Surface2)) {
        Box(Modifier.fillMaxWidth((value / goal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
    }

/** The one bright element: progress around a number. */
@Composable
fun Ring(value: Int, goal: Int, size: Dp, content: @Composable ColumnScope.() -> Unit) {
    val sweep by animateFloatAsState((value / goal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) * 360f, tween(300), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 12.dp.toPx()
            val box = Size(this.size.width - w, this.size.height - w)
            val at = Offset(w / 2, w / 2)
            drawArc(Surface2, 0f, 360f, false, at, box, style = Stroke(w))
            if (sweep > 0f) drawArc(Blood, -90f, sweep, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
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
            Big(title, 36)
        }
        trailing()
    }

@Composable
fun Section(title: String, trailing: String = "") =
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Big(title, 24); Small(trailing)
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

@Composable
fun Photo(id: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image = remember(id) { context.assets.open("ex/$id.jpg").use { BitmapFactory.decodeStream(it) }.asImageBitmap() }
    Image(image, null, modifier.clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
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
