package com.divakar.ritual

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

private fun photoFile(context: Context, name: String) = File(File(context.filesDir, "journal").apply { mkdirs() }, name)

/** Copies a picked photo into the app, scaled down, so it stays even if the original is deleted. */
private fun keep(context: Context, uri: Uri): String {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        val scale = 1280f / maxOf(info.size.width, info.size.height)
        if (scale < 1) d.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val name = "${UUID.randomUUID()}.jpg"
    photoFile(context, name).outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
    return name
}

@Composable
private fun FilePhoto(name: String, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val image by produceState<ImageBitmap?>(photos.get("file:$name"), name) {
        value = photos.get("file:$name") ?: withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(photoFile(context, name).path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
        }?.also { photos.put("file:$name", it) }
    }
    val shape = modifier.clip(RoundedCornerShape(16.dp))
    image?.let { Image(it, "Journal photo", shape, contentScale = ContentScale.Crop) } ?: Box(shape.background(Surface2))
}

@Composable
fun JournalScreen(s: Store, date: LocalDate, open: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val key = "photos:$date"
    val pictures = s.list(key)
    var message by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val chosen = uris.take(5 - s.list(key).size)
            val saved = withContext(Dispatchers.IO) { chosen.mapNotNull { runCatching { keep(context.applicationContext, it) }.getOrNull() } }
            saved.forEach { s.add(key, it) }
            message = if (saved.size < uris.size) "Saved ${saved.size} of ${uris.size}. A day holds 5 photos" else ""
        }
    }

    Header("Journal", date.format(SHORT_DAY), close) { Pill("All days") { open("days") } }
    if (pictures.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pictures.forEach { name ->
            Box {
                FilePhoto(name, Modifier.size(160.dp))
                IconBtn(R.drawable.i_x, "Remove photo", Modifier.align(Alignment.TopEnd)) {
                    s[key] = (s.list(key) - name).joinToString("\n").ifEmpty { null }
                    photoFile(context, name).delete()
                }
            }
        }
    }
    if (pictures.size < 5) Pill("Add photos (${pictures.size} of 5)", Modifier.fillMaxWidth()) {
        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    if (message.isNotEmpty()) Small(message, Bone)
    OutlinedTextField(
        s["journal:$date"] ?: "", { s["journal:$date"] = it.ifEmpty { null } }, Modifier.fillMaxWidth(), minLines = 8,
        placeholder = { Text("What happened? How did it feel?", color = Muted) },
    )
    Small("Saved as you type · +100 XP for the day")
    if (date == s.today.value) {
        Section("Self-awareness sessions", "+150 XP")
        Panel {
            SESSIONS_AWARE.forEach { p ->
                Item(p.name, "${p.questions.size} questions" + if (s.did("M", p.name)) " · done today" else "", { open("session:${p.name}") },
                    trailing = { Glyph(R.drawable.i_chevron_right, Muted) })
            }
        }
    }
}

@Composable
fun SessionScreen(s: Store, name: String, close: () -> Unit) {
    val session = SESSIONS_AWARE.firstOrNull { it.name == name } ?: return
    val answers = session.questions.map { rememberSaveable { mutableStateOf("") } }
    Header(session.name, "Answer for yourself only", close)
    session.questions.forEachIndexed { i, q ->
        Body(q)
        OutlinedTextField(answers[i].value, { answers[i].value = it }, Modifier.fillMaxWidth(), minLines = 3)
    }
    Pill("Save to journal", Modifier.fillMaxWidth(), primary = true) {
        val written = session.questions.indices.filter { answers[it].value.isNotBlank() }
        if (written.isNotEmpty()) {
            val key = "journal:${s.today.value}"
            val entry = session.name + written.joinToString("") { "\n\n${session.questions[it]}\n${answers[it].value.trim()}" }
            s[key] = listOfNotNull(s[key], entry).joinToString("\n\n")
            s.setDid("M", session.name, true)
            close()
        }
    }
}

@Composable
fun Days(s: Store, open: (String) -> Unit, close: () -> Unit) {
    val today = s.today.value
    var shown by rememberSaveable { mutableIntStateOf(30) }
    val first = logDays(s.keys("")).firstOrNull()?.takeIf { it.isBefore(s.start) } ?: s.start
    val total = ChronoUnit.DAYS.between(first, today).toInt() + 1
    Header("Days", "$total so far", close)
    repeat(minOf(shown, total)) { back ->
        val day = today.minusDays(back.toLong())
        val picture = s.list("photos:$day").firstOrNull()
        val words = s["journal:$day"]?.lineSequence()?.firstOrNull { it.isNotBlank() }
        val earned = dayXp(day, s.waterGoal, s.stepGoal) { s[it] }.sum() + s.int("adj:$day", 0)
        Panel(onClick = { open("journal:$day") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (picture != null) FilePhoto(picture, Modifier.size(64.dp))
                else Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) { Slide(s["slide:$day"] != null, day == today, Modifier.width(40.dp)) }
                Column(Modifier.weight(1f)) {
                    Body("${day.format(SHORT_DAY)} · Day ${total - back}")
                    Small("%+d XP".format(earned) + if (s["slide:$day"] != null) " · complete" else "")
                    if (words != null) Small(words.take(60), Bone)
                }
            }
        }
    }
    if (shown < total) Pill("Show older days", Modifier.fillMaxWidth()) { shown += 30 }
}
