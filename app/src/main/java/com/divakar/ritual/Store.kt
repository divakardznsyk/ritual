package com.divakar.ritual

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything is a string in SharedPreferences, mirrored into a map Compose can observe. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("ritual", Context.MODE_PRIVATE)
    private val map = mutableStateMapOf<String, String>().apply {
        prefs.all.forEach { (k, v) -> if (v is String) put(k, v) }
    }
    val today = mutableStateOf(LocalDate.now())
    /** Bumped on every resume, so screens re-read permissions and system data. */
    val resumes = mutableIntStateOf(0)
    val score = derivedStateOf { computeScore(baseStats(this["quiz"]), map.keys.toList(), waterGoal, stepGoal) { this[it] } }

    init { applyTheme() }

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

    fun applyTheme() { Blood = THEMES[int("theme", 0).coerceIn(THEMES.indices)].second }

    private fun setLines(k: String, v: List<String>) { this[k] = v.joinToString("\n") }

    fun addTask(name: String) { if (name !in tasks) setLines("tasks", tasks + name); checkSlide() }

    /** Removing a checklist line also drops the habit behind it. */
    fun removeTask(name: String) {
        setLines("tasks", tasks - name)
        setPledges(pledged.filterNot { it.kind == "H" && it.name == name && !it.paused })
        checkSlide()
    }

    val pledged get() = pledges(this["pledges"])
    private fun setPledges(v: List<Pledge>) = setLines("pledges", v.map { it.line() })

    fun pledge(kind: String, raw: String) {
        val name = clean(raw).replace(":", " ")
        if (name.isEmpty()) return
        val old = pledged.firstOrNull { it.kind == kind && it.name == name }
        if (old != null) { if (old.paused) setPaused(old, false); return }
        setPledges(pledged + Pledge(kind, name, today.value))
        if (kind == "H") addTask(name)
    }

    fun setPaused(p: Pledge, paused: Boolean) {
        // a resumed quit plan or challenge counts from today; a habit keeps the days already done
        val since = if (paused || p.kind == "H") p.since else today.value
        setPledges(pledged.map { if (it == p) p.copy(paused = paused, since = since) else it })
        if (p.kind == "H") { if (paused) { setLines("tasks", tasks - p.name); checkSlide() } else addTask(p.name) }
    }

    fun drop(p: Pledge) {
        setPledges(pledged - p)
        if (p.kind == "H" && !p.paused) { setLines("tasks", tasks - p.name); checkSlide() }
    }

    fun did(type: String, name: String, day: LocalDate = today.value) = "$type|$name" in list("did:$day")

    fun setDid(type: String, name: String, on: Boolean, day: LocalDate = today.value) {
        val line = "$type|$name"
        val now = list("did:$day")
        val next = if (!on) now - line else if (line in now) now else now + line
        this["did:$day"] = next.joinToString("\n").ifEmpty { null }
    }

    fun daysWith(type: String, name: String): Set<LocalDate> =
        keys("did:").filter { "$type|$name" in list(it) }.map { LocalDate.parse(it.substringAfter(':')) }.toSet()

    val penaltyPercent: Int get() = penaltyPercent(this["difficulty"], this["penalties"] != "0")

    private fun adjust(day: LocalDate, by: Int) { if (by != 0) this["adj:$day"] = (int("adj:$day", 0) + by).toString() }

    fun relapse(p: Pledge) {
        adjust(today.value, -RELAPSE_COST * penaltyPercent / 100)
        setPledges(pledged.map { if (it == p) p.copy(since = today.value) else it })
    }

    /** Pays and charges every day that has finished since the last visit, exactly once. */
    fun settle() {
        if (this["start"] == null) return
        finishFocus()
        val yesterday = today.value.minusDays(1)
        val last = this["settled"]?.let(LocalDate::parse)
        if (last != null) {
            var day = last.plusDays(1)
            while (!day.isAfter(yesterday)) { adjust(day, settleDay(day, pledged, penaltyPercent) { this[it] }); day = day.plusDays(1) }
        }
        if (last == null || yesterday.isAfter(last)) this["settled"] = yesterday.toString()
    }

    /** Credits a focus timer that ran out, even if the app was closed when it did. */
    fun finishFocus() {
        val end = this["focusEnd"]?.toLongOrNull() ?: return
        if (System.currentTimeMillis() < end) return
        val day = Instant.ofEpochMilli(end).atZone(ZoneId.systemDefault()).toLocalDate()
        this["focus:$day"] = (int("focus:$day", 0) + int("focusLen", 25)).toString()
        this["focusEnd"] = null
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
        applyTheme()
    }.isSuccess
}
