package com.divakar.ritual

import java.time.DayOfWeek
import java.time.DayOfWeek.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun lines(s: String?) = s?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
data class SetLog(val ex: String, val kg: Float, val reps: Int) {
    fun line() = "$ex|$kg|$reps"
}

fun sets(s: String?) = lines(s).mapNotNull { l ->
    val a = l.split("|")
    val kg = a.getOrNull(1)?.toFloatOrNull()
    val r = a.getOrNull(2)?.toIntOrNull()
    if (kg != null && r != null) SetLog(a[0], kg, r) else null
}

/** Add 2.5 kg once every planned set of the last session reached the top of the range. */
fun suggestKg(last: List<SetLog>, planned: Int, top: Int): Float? {
    if (last.isEmpty()) return null
    val best = last.maxOf { it.kg }
    return if (best > 0 && last.size >= planned && last.all { it.reps >= top }) best + 2.5f else best
}

data class Option(val id: String, val needs: Set<String> = emptySet(), val note: String? = null)
data class Slot(val key: String, val sets: Int, val low: Int, val high: Int, val options: List<Option>, val unit: String = "reps") {
    /** With `machinesFirst`, machines and cables come before dumbbells and bars, and home versions last. */
    fun available(have: Set<String>, machinesFirst: Boolean = false) =
        options.filter { have.containsAll(it.needs) }.let { list -> if (machinesFirst) list.sortedBy { it.rank() } else list }
    fun pick(have: Set<String>, swap: String?, machinesFirst: Boolean = false, taken: Set<String> = emptySet()): Option =
        available(have, machinesFirst).let { a -> a.firstOrNull { it.id == swap } ?: a.firstOrNull { it.id !in taken } ?: a.first() }
}

/** One exercise per slot. A slot skips what an earlier slot took, so a thin gym doesn't repeat one in a session. */
fun pickDay(slots: List<Slot>, have: Set<String>, swap: (String) -> String?, machinesFirst: Boolean): List<Pair<Slot, Option>> {
    val used = mutableSetOf<String>()
    return slots.map { s -> s to s.pick(have, swap(s.key), machinesFirst, used).also { used += it.id } }
}

private val FREE_WEIGHTS = setOf("db", "bb", "ez")
private fun Option.rank() = when { needs.isEmpty() -> 2; needs.any { it in FREE_WEIGHTS } -> 1; else -> 0 }

private fun o(id: String, vararg needs: String) = Option(id, needs.toSet())
private fun home(id: String, note: String) = Option(id, note = note)
private const val BOTTLE = "No machine ticked for this: use filled water bottles"
private const val BAG = "No machine ticked for this: use a loaded backpack"

private val incline = listOf(o("Incline_Dumbbell_Press", "db", "incline"), o("Smith_Machine_Incline_Bench_Press", "smith", "incline"), o("Leverage_Incline_Chest_Press", "chestm"), o("Incline_Cable_Chest_Press", "cable"), o("Barbell_Incline_Bench_Press_-_Medium_Grip", "bb", "incline", "rack"), o("Dumbbell_Bench_Press", "db", "bench"), o("Incline_Push-Up"))
private val fly = listOf(o("Dumbbell_Flyes", "db", "bench"), o("Butterfly", "pecdeck"), o("Cable_Crossover", "cable"), o("Flat_Bench_Cable_Flyes", "cable", "bench"), o("Incline_Push-Up_Wide"))
private val ohp = listOf(o("Dumbbell_Shoulder_Press", "db"), o("Machine_Shoulder_Military_Press", "shoulderm"), o("Leverage_Shoulder_Press", "shoulderm"), o("Smith_Machine_Overhead_Shoulder_Press", "smith"), o("Cable_Shoulder_Press", "cable"), o("Standing_Military_Press", "bb"), home("Pushups", "Raise your hips high to load the shoulders"))
private val lateral = listOf(o("Side_Lateral_Raise", "db"), o("Cable_Seated_Lateral_Raise", "cable"), home("Side_Lateral_Raise", BOTTLE))
private val pushdown = listOf(o("Triceps_Pushdown", "cable"), o("Tricep_Dumbbell_Kickback", "db"), o("Bench_Dips", "bench"), o("Incline_Push-Up_Close-Grip"))
private val overhead = listOf(o("Cable_Rope_Overhead_Triceps_Extension", "cable"), o("Standing_Dumbbell_Triceps_Extension", "db"), o("Standing_Overhead_Barbell_Triceps_Extension", "bb"), o("Push-Ups_-_Close_Triceps_Position"))
private val pulldown = listOf(o("Wide-Grip_Lat_Pulldown", "latpd"), o("Close-Grip_Front_Lat_Pulldown", "latpd"), o("Underhand_Cable_Pulldowns", "latpd"), o("Pullups", "pullup"), o("Inverted_Row", "smith"), home("Inverted_Row", "No machine ticked for this: rows under a sturdy table"))
private val row = listOf(o("Seated_Cable_Rows", "row"), o("Bent_Over_Two-Dumbbell_Row", "db"), o("Bent_Over_Barbell_Row", "bb"), o("Inverted_Row", "smith"), home("Bent_Over_Two-Dumbbell_Row", BAG))
private val machineRow = listOf(o("Leverage_Iso_Row", "rowm"), o("Leverage_High_Row", "rowm"), o("Lying_T-Bar_Row", "rowm"), o("One-Arm_Dumbbell_Row", "db"), o("Straight-Arm_Pulldown", "cable"), o("Superman"))
private val rear = listOf(o("Face_Pull", "cable"), o("Reverse_Machine_Flyes", "pecdeck"), o("Reverse_Flyes", "db", "incline"), o("Seated_Bent-Over_Rear_Delt_Raise", "db"), home("Seated_Bent-Over_Rear_Delt_Raise", BOTTLE))
private val revfly = listOf(rear[1], rear[2], o("Cable_Rear_Delt_Fly", "cable"), rear[3], rear[4])
private val curl = listOf(o("Barbell_Curl", "bb"), o("EZ-Bar_Curl", "ez"), o("Dumbbell_Bicep_Curl", "db"), o("Machine_Bicep_Curl", "curlm"), o("Standing_Biceps_Cable_Curl", "cable"), home("Dumbbell_Bicep_Curl", BAG))
private val preacher = listOf(o("Machine_Preacher_Curls", "curlm"), o("Cable_Preacher_Curl", "cable"), o("Concentration_Curls", "db"), o("Preacher_Curl", "ez", "bench"), home("Concentration_Curls", BAG))
private val hammer = listOf(o("Hammer_Curls", "db"), o("Cable_Hammer_Curls_-_Rope_Attachment", "cable"), home("Hammer_Curls", BOTTLE))
private val inclcurl = listOf(o("Incline_Dumbbell_Curl", "db", "incline"), o("Dumbbell_Bicep_Curl", "db"), o("High_Cable_Curls", "cable"), o("EZ-Bar_Curl", "ez"), home("Seated_Dumbbell_Curl", BOTTLE))
private val tri = listOf(o("Triceps_Pushdown_-_Rope_Attachment", "cable"), o("Machine_Triceps_Extension", "tricm"), o("Lying_Triceps_Press", "ez", "bench"), o("Reverse_Grip_Triceps_Pushdown", "cable"), o("Push-Ups_-_Close_Triceps_Position"))
private val dip = listOf(o("Dips_-_Triceps_Version", "dips"), o("Triceps_Pushdown", "cable"), o("Bench_Dips", "bench"), o("Incline_Push-Up_Close-Grip"))
private val wrist = listOf(o("Palms-Up_Barbell_Wrist_Curl_Over_A_Bench", "bb", "bench"), o("Seated_Dumbbell_Palms-Up_Wrist_Curl", "db"), home("Seated_Dumbbell_Palms-Up_Wrist_Curl", BOTTLE))
private val bench = listOf(o("Barbell_Bench_Press_-_Medium_Grip", "bb", "bench", "rack"), o("Dumbbell_Bench_Press", "db", "bench"), o("Machine_Bench_Press", "chestm"), o("Leverage_Chest_Press", "chestm"), o("Smith_Machine_Bench_Press", "smith", "bench"), o("Standing_Cable_Chest_Press", "cable"), o("Incline_Push-Up_Wide"))
private val onearm = listOf(o("One-Arm_Dumbbell_Row", "db"), o("Seated_Cable_Rows", "row"), o("Seated_One-arm_Cable_Pulley_Rows", "cable"), home("One-Arm_Dumbbell_Row", BAG))
private val shrug = listOf(o("Dumbbell_Shrug", "db"), o("Cable_Shrugs", "cable"), o("Smith_Machine_Behind_the_Back_Shrug", "smith"), home("Dumbbell_Shrug", BAG))
private val squat = listOf(o("Barbell_Squat", "bb", "rack"), o("Hack_Squat", "hack"), o("Smith_Machine_Squat", "smith"), o("Goblet_Squat", "db"), o("Bodyweight_Squat"))
private val rdl = listOf(o("Romanian_Deadlift", "bb"), o("Stiff-Legged_Dumbbell_Deadlift", "db"), o("Smith_Machine_Stiff-Legged_Deadlift", "smith"), o("Single_Leg_Glute_Bridge"))
private val press = listOf(o("Leg_Press", "legpress"), o("Narrow_Stance_Leg_Press", "legpress"), o("Dumbbell_Lunges", "db"), o("Bodyweight_Walking_Lunge"))
private val legext = listOf(o("Leg_Extensions", "legext"), o("Single-Leg_Leg_Extension", "legext"), o("Chair_Squat"))
private val legcurl = listOf(o("Lying_Leg_Curls", "legcurl"), o("Seated_Leg_Curl", "legcurl"), o("Butt_Lift_Bridge"))
private val calf = listOf(o("Standing_Calf_Raises", "calfm"), o("Seated_Calf_Raise", "calfm"), o("Smith_Machine_Calf_Raise", "smith"), o("Standing_Dumbbell_Calf_Raise", "db"), home("Standing_Dumbbell_Calf_Raise", BAG))
private val knee = listOf(o("Hanging_Leg_Raise", "pullup"), o("Ab_Crunch_Machine", "abm"), o("Knee_Hip_Raise_On_Parallel_Bars", "dips"), o("Reverse_Crunch"))
private val crunch = listOf(o("Cable_Crunch", "cable"), o("Ab_Crunch_Machine", "abm"), o("Crunches"))
private val cardio = listOf(o("Bicycling_Stationary", "bike"), o("Jogging_Treadmill", "treadmill"), o("Rowing_Stationary", "rower"), o("Stairmaster", "stepper"), o("Mountain_Climbers"))
private val farmer = listOf(o("Farmers_Walk", "db"), home("Farmers_Walk", BAG))

/** V-taper: wide lats and side delts, upper chest, small waist. Two sets to failure each, about 35 minutes. No weighted ab or oblique work, it thickens the waist. */
val SESSIONS: List<Pair<String, List<Slot>>> = listOf(
    ("Back width" to listOf(Slot("pulldown", 2, 8, 12, pulldown), Slot("row", 2, 8, 12, row), Slot("onearm", 2, 8, 12, onearm), Slot("rear", 2, 12, 15, rear), Slot("lateral", 2, 12, 20, lateral), Slot("curl", 2, 8, 12, curl))),
    ("Chest and shoulders" to listOf(Slot("incline", 2, 8, 12, incline), Slot("fly", 2, 10, 15, fly), Slot("ohp", 2, 8, 12, ohp), Slot("lateral2", 2, 12, 20, lateral), Slot("pushdown", 2, 10, 15, pushdown))),
    ("Legs and waist" to listOf(Slot("squat", 2, 8, 12, squat), Slot("press", 2, 10, 15, press), Slot("legext", 2, 12, 15, legext), Slot("legcurl", 2, 10, 15, legcurl), Slot("calf", 2, 12, 20, calf), Slot("knee", 2, 10, 15, knee))),
    ("Lats and rear delts" to listOf(Slot("pulldown2", 2, 8, 12, pulldown), Slot("mrow", 2, 10, 12, machineRow), Slot("revfly", 2, 12, 15, revfly), Slot("lateral3", 2, 12, 20, lateral), Slot("hammer", 2, 10, 12, hammer))),
    ("Shoulders and arms" to listOf(Slot("ohp2", 2, 8, 12, ohp), Slot("lateral4", 2, 12, 20, lateral), Slot("preacher", 2, 10, 12, preacher), Slot("tri", 2, 10, 12, tri), Slot("inclcurl", 2, 10, 12, inclcurl))),
)

/** "2 sets to failure · 8–12 reps": the last rep is the one you can't finish with clean form. */
fun Slot.target(n: Int) = if (unit == "reps") "$n sets to failure · $low–$high reps" else "$n sets · $low–$high $unit"

/** The gym shuts on the 2nd and 4th Saturday of every month. */
fun gymClosed(d: LocalDate) = d.dayOfWeek == SATURDAY && (d.dayOfMonth - 1) / 7 in setOf(1, 3)

/** Which planned weekday's session `d` trains: its own, or Saturday's moved to Sunday when Saturday was closed. Null means rest. */
fun trainDay(plan: Set<DayOfWeek>, d: LocalDate): DayOfWeek? = when {
    gymClosed(d) -> null
    d.dayOfWeek in plan -> d.dayOfWeek
    d.dayOfWeek == SUNDAY && SATURDAY in plan && gymClosed(d.minusDays(1)) -> SATURDAY
    else -> null
}

/** The five sessions land on the chosen weekdays in order. Anything but five valid days means Monday to Friday. */
fun week(days: String?): Map<DayOfWeek, Pair<String, List<Slot>>> {
    val chosen = days?.split(",")?.mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 1..7 } }?.distinct()?.sorted()
    return (chosen?.takeIf { it.size == 5 } ?: (1..5).toList()).map { DayOfWeek.of(it) }.zip(SESSIONS).toMap()
}

/** Two sets per exercise for the first 14 days. */
fun plannedSets(slot: Slot, start: LocalDate, day: LocalDate) =
    if (ChronoUnit.DAYS.between(start, day) < 14) minOf(2, slot.sets) else slot.sets

val EQUIPMENT = listOf(
    Triple("db", "Dumbbells", "Dumbbell_Bicep_Curl"), Triple("bb", "Barbell and plates", "Barbell_Curl"),
    Triple("ez", "EZ curl bar", "EZ-Bar_Curl"), Triple("bench", "Flat bench", "Dumbbell_Bench_Press"),
    Triple("incline", "Incline bench", "Incline_Dumbbell_Press"), Triple("rack", "Squat rack", "Barbell_Squat"),
    Triple("smith", "Smith / barbell squat machine", "Smith_Machine_Squat"), Triple("cable", "Cable station", "Triceps_Pushdown"),
    Triple("latpd", "Lat pulldown", "Wide-Grip_Lat_Pulldown"), Triple("row", "Seated row", "Seated_Cable_Rows"),
    Triple("pullup", "Pull-up bar", "Pullups"), Triple("dips", "Dip bars", "Dips_-_Triceps_Version"),
    Triple("chestm", "Chest press machine", "Machine_Bench_Press"), Triple("shoulderm", "Shoulder press machine", "Machine_Shoulder_Military_Press"),
    Triple("pecdeck", "Pec fly / rear delt machine", "Reverse_Machine_Flyes"), Triple("legpress", "Leg press", "Leg_Press"),
    Triple("calfm", "Calf raise machine", "Standing_Calf_Raises"),
    Triple("legext", "Leg extension", "Leg_Extensions"), Triple("legcurl", "Leg curl", "Lying_Leg_Curls"),
    Triple("hack", "Hack squat", "Hack_Squat"), Triple("rowm", "Row machine", "Leverage_Iso_Row"),
    Triple("curlm", "Biceps curl machine", "Machine_Bicep_Curl"), Triple("tricm", "Triceps extension machine", "Machine_Triceps_Extension"),
    Triple("abm", "Ab crunch machine", "Ab_Crunch_Machine"),
    Triple("bike", "Exercise bike", "Bicycling_Stationary"), Triple("treadmill", "Treadmill", "Jogging_Treadmill"),
    Triple("rower", "Rowing machine", "Rowing_Stationary"), Triple("stepper", "Stair stepper", "Stairmaster"),
)
