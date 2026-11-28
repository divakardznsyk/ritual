package com.divakar.ritual

import android.graphics.BitmapFactory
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
    verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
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
fun Bar(label: String, value: Int, goal: Int, unit: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Small(label); Small("$value / $goal $unit", Bone)
    }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Surface2)) {
        Box(Modifier.fillMaxWidth((value / goal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)).fillMaxHeight().background(Blood))
    }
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
fun Slide(filled: Boolean, today: Boolean, modifier: Modifier = Modifier) = Canvas(modifier.aspectRatio(0.5f)) {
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
