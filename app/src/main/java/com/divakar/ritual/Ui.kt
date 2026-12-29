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

// One accent, one grey family. Cards 24dp, actions are pills.
val Blood = Color(0xFFE0362C)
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

/** A ring that fills as `value` approaches `goal`, with the count inside. */
@Composable
fun Ring(value: Int, goal: Int, modifier: Modifier = Modifier) {
    val sweep by animateFloatAsState((value / goal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) * 360f, tween(250), label = "ring")
    Box(modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val line = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Surface2, 0f, 360f, false, style = line)
            if (sweep > 0f) drawArc(Blood, -90f, sweep, false, style = line)
        }
        Text("$value/$goal", color = Bone, fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 13.sp)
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

/** A row of choices, one selected. */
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
