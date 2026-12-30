package com.divakar.ritual

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import java.io.File
import java.time.LocalDate

/** Everything is a string in SharedPreferences, mirrored into a map Compose can observe. */
class Store(context: Context) {
    // The workout-only rebuild starts from nothing, once. Builds before it left food, water and journal data behind.
    private val prefs = context.getSharedPreferences("ritual", Context.MODE_PRIVATE).also {
        if (it.getString("fresh", null) != "workout1") {
            it.edit().clear().putString("fresh", "workout1").commit()
            File(context.filesDir, "journal").deleteRecursively()
        }
        // Workout numbers saved before the 4-day split meant other workouts and would set where the order starts.
        // shortcut: today's number is kept as is, so a workout already begun today stays; no later reset is planned.
        if (it.getString("order", null) != "4day") {
            val e = it.edit().putString("order", "4day")
            it.all.keys.filter { k -> k.startsWith("done:") && k != "done:${LocalDate.now()}" }.forEach { k -> e.remove(k) }
            e.commit()
        }
    }
    private val map = mutableStateMapOf<String, String>().apply {
        prefs.all.forEach { (k, v) -> if (v is String) put(k, v) }
    }
    val today = mutableStateOf(LocalDate.now())

    operator fun get(k: String): String? = map[k]
    operator fun set(k: String, v: String?) {
        if (v == null) { map.remove(k); prefs.edit().remove(k).apply() }
        else { map[k] = v; prefs.edit().putString(k, v).apply() }
    }

    fun list(k: String) = lines(this[k])
    fun keys(prefix: String) = map.keys.filter { it.startsWith(prefix) }.sorted()

    val equipment: Set<String> get() = this["equip"]?.split(",")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    val start: LocalDate get() = this["start"]?.let(LocalDate::parse) ?: today.value
    val days get() = gymDays(this["gymDays"])
    /** You said you didn't go today. */
    val skipped get() = this["skip:${today.value}"] == "1"
    /** Session number for `d`, today or later: the next one in order after the last you trained. */
    fun sessionAt(d: LocalDate) = sessionIndex(
        keys("done:").associate { LocalDate.parse(it.removePrefix("done:")) to (this[it]?.toIntOrNull() ?: 0) }, today.value, d, days, skipped,
    )
    /** Every logged set, by day. */
    fun log() = keys("sets:").associate { LocalDate.parse(it.removePrefix("sets:")) to sets(this[it]) }
    /** Body weight by day. */
    fun weights() = keys("bw:").associate { LocalDate.parse(it.removePrefix("bw:")) to (this[it]?.toFloatOrNull() ?: 0f) }.filterValues { it > 0f }
    /** Every set of an exercise before today. */
    fun history(ex: String) = log().filterKeys { it < today.value }.values.flatten().filter { it.ex == ex }
    /** Your last session of an exercise before today: its day and sets. */
    fun last(ex: String) = log().filterKeys { it < today.value }.toSortedMap().entries
        .lastOrNull { e -> e.value.any { it.ex == ex } }?.let { it.key to it.value.filter { s -> s.ex == ex } }
    fun picks(slots: List<Slot>) = pickDay(slots, equipment, { this["swap:$it"] }, machinesFirst, today.value.toEpochDay().toInt())
    /** On by default: machines and cables before dumbbells and bars. */
    val machinesFirst get() = this["freeWeights"] != "1"
}
