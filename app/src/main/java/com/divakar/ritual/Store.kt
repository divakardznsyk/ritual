package com.divakar.ritual

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import java.time.LocalDate

/** Everything is a string in SharedPreferences, mirrored into a map Compose can observe. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("ritual", Context.MODE_PRIVATE)
    private val map = mutableStateMapOf<String, String>().apply {
        prefs.all.forEach { (k, v) -> if (v is String) put(k, v) }
    }
    val today = mutableStateOf(LocalDate.now())

    operator fun get(k: String): String? = map[k]
    operator fun set(k: String, v: String?) {
        if (v == null) { map.remove(k); prefs.edit().remove(k).apply() }
        else { map[k] = v; prefs.edit().putString(k, v).apply() }
    }

    fun int(k: String, default: Int) = this[k]?.toIntOrNull() ?: default
    fun list(k: String) = lines(this[k])
    fun add(k: String, line: String) { this[k] = (list(k) + line).joinToString("\n") }
    fun keys(prefix: String) = map.keys.filter { it.startsWith(prefix) }.sorted()

    val equipment: Set<String> get() = this["equip"]?.split(",")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    val tasks get() = if (this["tasks"] == null) listOf("Creatine, 3–5 g", "Stretch, 5 min", "Sleep 7 hours or more") else list("tasks")
    val start: LocalDate get() = this["start"]?.let(LocalDate::parse) ?: today.value
    val targets get() = Targets(int("kcal", 2550), int("protein", 90), int("fat", 70), int("carbs", 390))
    val plan get() = week(this["gymDays"])
    val waterGoal get() = int("waterGoal", 3000)
    val stepGoal get() = int("stepGoal", 8000)

    /** Re-evaluates today's slide only, so editing tasks later never rewrites history. */
    fun checkSlide() {
        val d = today.value
        val planned = plan[d.dayOfWeek]?.second?.sumOf { plannedSets(it, start, d) } ?: 0
        val ok = slideEarned(tasks, list("done:$d"), int("water:$d", 0), waterGoal, list("sets:$d").size, planned)
        if (ok != (this["slide:$d"] != null)) this["slide:$d"] = if (ok) "1" else null
    }

    fun export(): String = JSONObject(map.filterKeys { it != "geminiKey" } as Map<*, *>).toString(2)

    /** Replaces all data, only after the whole file has parsed as a Ritual backup. */
    fun import(text: String): Boolean = runCatching {
        val json = JSONObject(text)
        val data = json.keys().asSequence().associateWith { json.get(it) as String }
        require("start" in data)
        val all = data + listOfNotNull(this["geminiKey"]?.let { "geminiKey" to it })
        prefs.edit().clear().also { e -> all.forEach { (k, v) -> e.putString(k, v) } }.apply()
        map.clear(); map.putAll(all)
    }.isSuccess
}
