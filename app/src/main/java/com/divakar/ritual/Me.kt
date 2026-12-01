package com.divakar.ritual

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.sin

private fun slideDays(s: Store) = s.keys("slide:").map { LocalDate.parse(it.substringAfter(':')) }.toSet()

@Composable
fun Me(s: Store, open: (String) -> Unit) {
    val context = LocalContext.current
    val today = s.today.value
    val score = s.score.value
    val (streak, best) = streaks(slideDays(s), today)
    val day = ChronoUnit.DAYS.between(s["committed"]?.let(LocalDate::parse) ?: s.start, today) + 1
    val accent = Blood.toArgb()
    var message by remember { mutableStateOf("") }

    Header("Me", if (day <= 90) "Day $day of 90" else "Day $day, past your first 90") {
        IconBtn(R.drawable.i_share_2, "Share my progress") {
            runCatching { share(context, score, streak, accent) }.onFailure { message = "Couldn't open sharing" }
        }
    }
    if (message.isNotEmpty()) Small(message, Bone)
    val points = s["levelMode"] == "points"
    Panel(onClick = { s["levelMode"] = if (points) "level" else "points" }) {
        Big(if (points) "%.1f points".format(score.total / POINT_XP.toFloat()) else "Level ${score.level}", 40)
        Meter(score.total % LEVEL_XP, LEVEL_XP)
        Small(if (points) "${score.total} XP · $POINT_XP XP is a point" else "${score.total % LEVEL_XP} of $LEVEL_XP XP to level ${score.level + 1}")
        Small("$streak day streak · best $best · tap to switch view", Bone)
    }
    Panel { Radar(List(4) { score.stat(it) }) }
    Panel {
        Small("Score over your last 30 logged days")
        if (score.history.size > 1) Line(score.history.takeLast(30).map { it.second.toFloat() })
        else Small("The graph appears after two days of logging", Bone)
    }
    listOf(
        listOf(Triple("Journal", R.drawable.i_book_open, "journal:$today"), Triple("Days", R.drawable.i_calendar_days, "days")),
        listOf(Triple("Achievements", R.drawable.i_trophy, "awards"), Triple("Wallpapers", R.drawable.i_image, "walls")),
    ).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { (name, icon, route) ->
                Panel(Modifier.weight(1f), onClick = { open(route) }) { Glyph(icon, Blood, 28.dp); Body(name) }
            }
        }
    }
    ProgressSections(s, open)
}

/** Four stats, one per corner: Body up, Mind right, Soul down, Grit left. */
@Composable
private fun Radar(stats: List<Int>) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val accent = Blood
    Body("${PILLARS[0]} ${stats[0]}")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Body("${PILLARS[3]} ${stats[3]}")
        Canvas(Modifier.size(168.dp)) {
            fun corner(i: Int, value: Float): Offset {
                val r = size.minDimension / 2 * value
                return center + listOf(Offset(0f, -r), Offset(r, 0f), Offset(0f, r), Offset(-r, 0f))[i]
            }
            fun shape(values: List<Float>) = Path().apply {
                values.forEachIndexed { i, v -> corner(i, v).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                close()
            }
            for (ring in 1..4) drawPath(shape(List(4) { ring / 4f }), Surface2, style = Stroke(1.dp.toPx()))
            for (i in 0..3) drawLine(Surface2, center, corner(i, 1f), 1.dp.toPx())
            val mine = shape(stats.map { (it / 100f).coerceAtLeast(0.04f) })
            drawPath(mine, accent.copy(alpha = 0.35f))
            drawPath(mine, accent, style = Stroke(2.dp.toPx()))
        }
        Body("${PILLARS[1]} ${stats[1]}")
    }
    Body("${PILLARS[2]} ${stats[2]}")
}

private fun share(context: Context, score: Score, streak: Int, accent: Int) {
    val image = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(image)
    canvas.drawColor(android.graphics.Color.BLACK)
    val font = context.resources.getFont(R.font.dm_sans)
    fun paint(size: Float, tone: Int, weight: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font; textSize = size; color = tone; setFontVariationSettings("'wght' $weight")
    }
    val white = 0xFFF2F0EE.toInt()
    val grey = 0xFF9A9796.toInt()
    canvas.drawText("Ritual", 90f, 170f, paint(64f, accent, 700))
    canvas.drawText("Level ${score.level}", 90f, 420f, paint(190f, white, 700))
    canvas.drawText("%.1f points · %d day streak".format(score.total / POINT_XP.toFloat(), streak), 90f, 520f, paint(52f, grey, 500))
    PILLARS.forEachIndexed { i, name ->
        val y = 700f + i * 150f
        canvas.drawText(name, 90f, y, paint(48f, white, 500))
        canvas.drawText("${score.stat(i)}", 900f, y, paint(48f, white, 700))
        canvas.drawRoundRect(RectF(90f, y + 28f, 990f, y + 52f), 12f, 12f, paint(1f, 0xFF252323.toInt(), 400))
        canvas.drawRoundRect(RectF(90f, y + 28f, 90f + 9f * score.stat(i), y + 52f), 12f, 12f, paint(1f, accent, 400))
    }
    val file = File(context.cacheDir, "share.png")
    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri("Ritual progress", uri)
    context.startActivity(Intent.createChooser(send, "Share progress"))
}

@Composable
fun AwardsScreen(s: Store, close: () -> Unit) {
    val today = s.today.value
    val list = awards(s.keys(""), s.score.value.level, streaks(slideDays(s), today).second, today) { s[it] }
    Header("Achievements", "${list.count { it.done }} of ${list.size}", close)
    list.sortedByDescending { it.done }.forEach { a ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Glyph(R.drawable.i_trophy, if (a.done) Blood else Muted, 28.dp, if (a.done) "Unlocked" else "Locked")
                Column(Modifier.weight(1f)) { Body(a.name); Small(a.how) }
                Small("${minOf(a.value, a.goal)}/${a.goal}", Bone)
            }
            Meter(a.value, a.goal)
        }
    }
}

/** Original artwork generated from the day's number. The top is left calm for the clock. */
private fun wallpaper(width: Int, height: Int, index: Int, accent: Int): Bitmap {
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(image)
    canvas.drawColor(android.graphics.Color.BLACK)
    val random = java.util.Random(index * 7919L + 17)
    val w = width.toFloat()
    val h = height.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun ink(opacity: Int, line: Float = 0f) = paint.apply {
        color = accent; alpha = opacity.coerceIn(0, 255)
        style = if (line > 0) Paint.Style.STROKE else Paint.Style.FILL
        strokeWidth = line; strokeCap = Paint.Cap.ROUND
    }
    when (index % 4) {
        0 -> {
            val x = w * (0.35f + random.nextFloat() * 0.3f)
            for (i in 1..9) {
                val r = i * w * 0.07f
                canvas.drawArc(RectF(x - r, h * 0.64f - r, x + r, h * 0.64f + r), random.nextFloat() * 360, 100 + random.nextFloat() * 220, false, ink(270 - i * 25, w * 0.014f))
            }
        }
        1 -> {
            val cell = w / 6
            for (row in 0..5) for (column in 0..4) {
                val left = cell * 0.55f + column * cell
                val top = h * 0.4f + row * cell * 1.35f
                canvas.drawRoundRect(RectF(left, top, left + cell * 0.8f, top + cell * 1.15f), cell * 0.1f, cell * 0.1f, ink(70, w * 0.004f))
                if (random.nextFloat() < 0.3f) canvas.drawCircle(left + cell * 0.4f, top + cell * 0.65f, cell * 0.22f, ink(120 + random.nextInt(135)))
            }
        }
        2 -> for (i in 0..11) {
            val path = android.graphics.Path()
            val turn = 1.5f + random.nextFloat()
            val phase = random.nextFloat() * 6.28f
            for (step in 0..60) {
                val x = w * step / 60
                val y = h * (0.42f + i * 0.045f) + sin(step / 60f * 3.14f * turn + phase) * h * 0.03f
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, ink(40 + i * 19, w * 0.008f))
        }
        else -> repeat(70) {
            val depth = random.nextFloat()
            canvas.drawCircle(random.nextFloat() * w, h * (0.35f + 0.65f * random.nextFloat()), w * (0.005f + depth * depth * 0.09f), ink(50 + random.nextInt(180)))
        }
    }
    return image
}

@Composable
fun Wallpapers(s: Store, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val unlocked = s.keys("slide:").size
    val accent = Blood.toArgb()
    var chosen by remember { mutableStateOf<Int?>(null) }
    var message by remember { mutableStateOf("") }
    Header("Wallpapers", "$unlocked unlocked · one for each completed day", close)
    if (message.isNotEmpty()) Small(message, Bone)
    // newest first, with the next three still locked
    (unlocked + 2 downTo 0).toList().chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { i ->
                val shape = Modifier.weight(1f).aspectRatio(0.5f).clip(RoundedCornerShape(16.dp))
                if (i < unlocked) {
                    val preview = remember(i, accent) { wallpaper(180, 360, i, accent).asImageBitmap() }
                    Image(preview, "Wallpaper ${i + 1}", shape.clickable { chosen = i }, contentScale = ContentScale.Crop)
                } else Box(shape.background(Surface1), contentAlignment = Alignment.Center) { Small("Day ${i + 1}") }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    chosen?.let { i ->
        Ask("Use wallpaper ${i + 1} on home and lock screen?", emptyList(), onClose = { chosen = null }) {
            scope.launch {
                message = withContext(Dispatchers.IO) {
                    runCatching {
                        val screen = context.resources.displayMetrics
                        val both = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                        WallpaperManager.getInstance(context).setBitmap(wallpaper(screen.widthPixels, screen.heightPixels, i, accent), null, true, both)
                        "Wallpaper set"
                    }.getOrDefault("Your phone didn't allow the change")
                }
            }
            true
        }
    }
}
