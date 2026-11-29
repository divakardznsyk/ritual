package com.divakar.ritual

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

private class Packet(val name: String, val serving: Int, val per100: JSONObject) {
    fun food(grams: Int) = portion(
        name, grams, per100.optDouble("energy-kcal_100g"), per100.optDouble("proteins_100g"),
        per100.optDouble("carbohydrates_100g"), per100.optDouble("fat_100g"),
    )
}

/** Failures carry a sentence that can be shown as is. */
private class ScanError(message: String) : Exception(message)

private fun request(url: String, headers: Map<String, String>, body: String? = null): Pair<Int, String> {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 15_000; c.readTimeout = 60_000
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        val code = c.responseCode
        val stream = if (code < 400) c.inputStream else c.errorStream
        return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
    } finally { c.disconnect() }
}

/** Open Food Facts: a free, open database of packaged food. */
private fun lookUp(code: String): Packet {
    require(code.all(Char::isDigit))
    val (status, text) = request(
        "https://world.openfoodfacts.org/api/v2/product/$code.json?fields=product_name,serving_quantity,nutriments",
        mapOf("User-Agent" to "Ritual/1.0 (https://github.com/divakardznsyk/ritual)"),
    )
    if (status == 404) throw ScanError("This packet isn't in the database. Use Create food with its label")
    if (status != 200) throw ScanError("The food database is busy. Try again in a minute")
    val product = JSONObject(text).optJSONObject("product")
    val values = product?.optJSONObject("nutriments")
    if (values == null || values.optDouble("energy-kcal_100g").isNaN()) throw ScanError("No calories listed for this packet. Use Create food with its label")
    val serving = product.optDouble("serving_quantity").let { if (it.isNaN() || it < 1) 100 else it.roundToInt() }
    return Packet(product.optString("product_name").ifBlank { "Packet $code" }, serving, values)
}

private const val PROMPT = "List each food visible on this plate, likely from an Indian college mess. " +
    "Estimate the portion actually shown. Reply with only a JSON array of objects with keys " +
    "name (short, with portion, e.g. \"Dal, 1 katori\"), kcal, protein, carbs, fat (whole numbers for that portion). " +
    "Reply [] if there is no food."

private fun estimate(context: Context, file: File, key: String): List<Food> {
    // ImageDecoder applies the camera's rotation; 768 px is plenty to recognise a plate
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, info, _ ->
        val scale = 768f / maxOf(info.size.width, info.size.height)
        if (scale < 1) d.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val jpg = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    val parts = JSONArray()
        .put(JSONObject().put("text", PROMPT))
        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpg, Base64.NO_WRAP))))
    val body = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
    var status = 0
    var text = ""
    for (model in listOf("gemini-3.5-flash-lite", "gemini-flash-latest")) {
        val result = runCatching {
            request(
                "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
                mapOf("Content-Type" to "application/json", "x-goog-api-key" to key), body.toString(),
            )
        }
        status = result.getOrNull()?.first ?: 0
        text = result.getOrNull()?.second ?: ""
        if (!tryNextModel(status)) break
    }
    when (status) {
        200 -> {}
        0 -> throw ScanError("No reply from Google. Check your internet and try again")
        400, 401, 403 -> throw ScanError("Google rejected the request. Check the key in Progress, then Photo scan key")
        429 -> throw ScanError("Free limit reached. Try again later")
        else -> throw ScanError("Google is busy right now (error $status). Try again in a minute")
    }
    val reply = JSONObject(text).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
    val array = JSONArray((0 until reply.length()).joinToString("") { reply.getJSONObject(it).optString("text") }.trim())
    return (0 until minOf(array.length(), 12)).mapNotNull { i ->
        val o = array.getJSONObject(i)
        fun n(k: String) = o.optDouble(k, 0.0).let { if (it.isNaN()) 0 else it.roundToInt().coerceIn(0, 3000) }
        val name = clean(o.optString("name"))
        if (name.isEmpty()) null else Food(name, n("kcal"), n("protein"), n("carbs"), n("fat"))
    }
}

@Composable
fun KeyDialog(s: Store, close: () -> Unit) {
    val web = LocalUriHandler.current
    var key by remember { mutableStateOf(s["geminiKey"] ?: "") }
    AlertDialog(
        onDismissRequest = close, containerColor = Surface1, title = { Big("Photo scan key", 22) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Small("Photo scan uses Google's Gemini with your own free key. Get one, copy it, paste it here once. Your food photos are sent to Google, which may use free-tier data to improve its products", Bone)
                Pill("Get a free key", Modifier.fillMaxWidth()) { web.openUri("https://aistudio.google.com/apikey") }
                OutlinedTextField(key, { key = it }, label = { Text("API key") }, singleLine = true)
            }
        },
        confirmButton = { TextButton({ s["geminiKey"] = key.filterNot(Char::isWhitespace).ifEmpty { null }; close() }) { Text("Save", color = Bone) } },
        dismissButton = { TextButton(close) { Text("Cancel", color = Muted) } },
    )
}

/** Barcode and photo buttons. Nothing is logged until the result is confirmed. */
@Composable
fun Scanners(s: Store, add: (List<Food>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var packet by remember { mutableStateOf<Packet?>(null) }
    var plate by remember { mutableStateOf<List<Food>>(emptyList()) }
    var askKey by rememberSaveable { mutableStateOf(false) }
    val photo = remember { File(context.cacheDir, "meal.jpg") }

    fun <T> run(work: () -> T, done: (T) -> Unit) {
        busy = true; error = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching(work) }
            busy = false
            result.onSuccess(done).onFailure { error = if (it is ScanError) it.message!! else "Couldn't read that. Check your internet and try again" }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val key = s["geminiKey"]
        if (taken && key != null) run({ estimate(context, photo, key).also { photo.delete() } }) {
            if (it.isEmpty()) error = "No food found in that photo" else plate = it
        }
    }
    fun barcode() {
        error = ""
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            .enableAutoZoom().build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { b -> b.rawValue?.let { code -> run({ lookUp(code) }) { packet = it } } }
            .addOnFailureListener { error = "Scanner isn't ready. Connect to the internet and try again in a minute" }
    }
    fun snap() {
        if (s["geminiKey"] == null) askKey = true
        else runCatching { camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", photo)) }
            .onFailure { error = "No camera app found" }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple("Scan barcode", R.drawable.i_scan_barcode, ::barcode),
            Triple("Photo estimate", R.drawable.i_camera, ::snap),
        ).forEach { (label, icon, action) ->
            Panel(Modifier.weight(1f), onClick = { if (!busy) action() }) { Glyph(icon, Blood, 28.dp); Body(label) }
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Blood, trackColor = Surface2)
    if (error.isNotEmpty()) Small(error, Bone)
    if (askKey) KeyDialog(s) { askKey = false }

    packet?.let { p ->
        var grams by remember(p) { mutableStateOf(p.serving.toString()) }
        val food = grams.toIntOrNull()?.let(p::food)
        AlertDialog(
            onDismissRequest = { packet = null }, containerColor = Surface1, title = { Big(p.name, 22) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(grams, { grams = it.filter(Char::isDigit).take(4) }, label = { Text("Grams or ml eaten") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    if (food == null) Small("Enter an amount between 1 and 2000")
                    else { Big("${food.kcal} kcal", 32); Small("Protein ${food.p} g · Carbs ${food.c} g · Fat ${food.f} g. Check against the label") }
                }
            },
            confirmButton = { TextButton({ if (food != null) { add(listOf(food)); packet = null } }, enabled = food != null) { Text("Add", color = Bone) } },
            dismissButton = { TextButton({ packet = null }) { Text("Cancel", color = Muted) } },
        )
    }
    if (plate.isNotEmpty()) AlertDialog(
        onDismissRequest = { plate = emptyList() }, containerColor = Surface1, title = { Big("On your plate", 22) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Small("Estimates from a photo can be well off. Remove anything wrong")
                plate.forEachIndexed { i, f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Body(f.name); Small("${f.kcal} kcal · ${f.p} g protein") }
                        IconBtn(R.drawable.i_x, "Remove ${f.name}") { plate = plate.filterIndexed { j, _ -> j != i } }
                    }
                }
            }
        },
        confirmButton = { TextButton({ add(plate); plate = emptyList() }) { Text("Add ${plate.sumOf { it.kcal }} kcal", color = Bone) } },
        dismissButton = { TextButton({ plate = emptyList() }) { Text("Cancel", color = Muted) } },
    )
}
