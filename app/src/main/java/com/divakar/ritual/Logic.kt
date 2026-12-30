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

fun kgText(v: Float) = if (v % 1f == 0f) v.toInt().toString() else v.toString()

/** "20×15 · 20×14": kg × reps for each set. */
fun setsText(l: List<SetLog>) = l.joinToString(" · ") { (if (it.kg == 0f) "BW" else kgText(it.kg)) + "×${it.reps}" }

/** "22.5 kg × 8+" for a weighted lift, "Bodyweight × 8+" for a bodyweight one. */
fun Next.text() = (if (kg == 0f) "Bodyweight" else "${kgText(kg)} kg") + " × $reps+"

/** What you did last time: sets for a lift, minutes for cardio. */
fun lastText(slot: Slot, last: List<SetLog>) = if (slot.unit == "reps") setsText(last) else "${last.sumOf { it.reps }} ${slot.unit}"

/** What to aim for in the next session of a lift: this much weight for at least this many reps. */
data class Next(val kg: Float, val reps: Int, val why: String)

/**
 * Double progression on the last session's top weight. Every planned set at the top of the rep range adds one step,
 * and 3 reps past the top adds two. Reps climb while the weight holds. Every set under the range drops back a step.
 * shortcut: one flat step per lift (5 kg legs, 2.5 kg the rest), not each gym's real plate and pin sizes; add a per-exercise step if a jump doesn't fit.
 */
fun nextTime(last: List<SetLog>, slot: Slot, planned: Int): Next? {
    if (last.isEmpty() || slot.unit != "reps") return null
    val w = last.maxOf { it.kg }
    val at = last.filter { it.kg == w }
    val best = at.maxOf { it.reps }
    val worst = at.minOf { it.reps }
    val full = at.size >= planned
    return when {
        full && worst >= slot.high + 3 && w > 0 -> Next(w + 2 * slot.step, slot.low, "Every set was ${slot.high}+3 reps or more: a bigger jump")
        full && worst >= slot.high -> Next(w + slot.step, slot.low, "Every set reached ${slot.high} reps: add weight")
        w >= slot.step && at.all { it.reps < slot.low } -> Next(w - slot.step, slot.low, "Reps fell under ${slot.low}: go a step lighter")
        else -> Next(w, minOf(best + 1, slot.high), "Same weight: beat $best reps, then add weight at ${slot.high}")
    }
}

data class Option(val id: String, val needs: Set<String> = emptySet(), val note: String? = null)
data class Slot(val key: String, val sets: Int, val low: Int, val high: Int, val options: List<Option>, val unit: String = "reps", val rotate: Boolean = false, val muscle: String = "", val step: Float = 2.5f) {
    /** With `machinesFirst`, stand-ins are ordered machines and cables, then dumbbells and bars, then home versions. */
    fun available(have: Set<String>, machinesFirst: Boolean = false) = options.filter { have.containsAll(it.needs) }.let { list ->
        // the routine's own exercise (the first option) stays first when the gym has it; the setting only orders the stand-ins
        val main = list.firstOrNull()?.takeIf { it === options.first() }
        if (!machinesFirst) list else listOfNotNull(main) + list.filter { it !== main }.sortedBy { it.rank() }
    }
    /** A rotating slot (cardio) takes a different option each day, from `rot`. */
    fun pick(have: Set<String>, swap: String?, machinesFirst: Boolean = false, taken: Set<String> = emptySet(), rot: Int = 0): Option =
        available(have, machinesFirst).let { a ->
            val free = a.filter { it.id !in taken }.ifEmpty { a }
            a.firstOrNull { it.id == swap } ?: if (rotate) free[rot.mod(free.size)] else free.first()
        }
}

/** One exercise per slot. A slot skips what an earlier slot took, so a thin gym doesn't repeat one in a session. */
fun pickDay(slots: List<Slot>, have: Set<String>, swap: (String) -> String?, machinesFirst: Boolean, rot: Int = 0): List<Pair<Slot, Option>> {
    val used = mutableSetOf<String>()
    return slots.map { s -> s to s.pick(have, swap(s.key), machinesFirst, used, rot).also { used += it.id } }
}

private val FREE_WEIGHTS = setOf("db", "bb", "ez")
private fun Option.rank() = when { needs.isEmpty() -> 2; needs.any { it in FREE_WEIGHTS } -> 1; else -> 0 }

private fun o(id: String, vararg needs: String) = Option(id, needs.toSet())
private fun home(id: String, note: String) = Option(id, note = note)
private const val BOTTLE = "No machine ticked for this: use filled water bottles"
private const val BAG = "No machine ticked for this: use a loaded backpack"

private val incline = listOf(o("Incline_Dumbbell_Press", "db", "incline"), o("Smith_Machine_Incline_Bench_Press", "smith", "incline"), o("Leverage_Incline_Chest_Press", "chestm"), o("Incline_Cable_Chest_Press", "cable"), o("Barbell_Incline_Bench_Press_-_Medium_Grip", "bb", "incline", "rack"), o("Dumbbell_Bench_Press", "db", "bench"), o("Incline_Push-Up"))
private val ohp = listOf(o("Dumbbell_Shoulder_Press", "db"), o("Machine_Shoulder_Military_Press", "shoulderm"), o("Leverage_Shoulder_Press", "shoulderm"), o("Smith_Machine_Overhead_Shoulder_Press", "smith"), o("Cable_Shoulder_Press", "cable"), o("Standing_Military_Press", "bb"), home("Dumbbell_Shoulder_Press", BOTTLE))
private val lateral = listOf(o("Side_Lateral_Raise", "db"), o("Cable_Seated_Lateral_Raise", "cable"), home("Side_Lateral_Raise", BOTTLE))
private val pushdown = listOf(o("Triceps_Pushdown", "cable"), o("Tricep_Dumbbell_Kickback", "db"), o("Bench_Dips", "bench"), o("Incline_Push-Up_Close-Grip"))
private val overhead = listOf(o("Cable_Rope_Overhead_Triceps_Extension", "cable"), o("Standing_Dumbbell_Triceps_Extension", "db"), o("Standing_Overhead_Barbell_Triceps_Extension", "bb"), o("Push-Ups_-_Close_Triceps_Position"))
private val pulldown = listOf(o("Wide-Grip_Lat_Pulldown", "latpd"), o("Close-Grip_Front_Lat_Pulldown", "latpd"), o("Underhand_Cable_Pulldowns", "latpd"), o("Pullups", "pullup"), o("Inverted_Row", "smith"), home("Inverted_Row", "No machine ticked for this: rows under a sturdy table"))
private val row = listOf(o("Seated_Cable_Rows", "row"), o("Bent_Over_Two-Dumbbell_Row", "db"), o("Bent_Over_Barbell_Row", "bb"), o("Inverted_Row", "smith"), home("Bent_Over_Two-Dumbbell_Row", BAG))
private val machineRow = listOf(o("Leverage_Iso_Row", "rowm"), o("Leverage_High_Row", "rowm"), o("Lying_T-Bar_Row", "rowm"), o("One-Arm_Dumbbell_Row", "db"), o("Straight-Arm_Pulldown", "cable"), o("Superman"))
private val hammer = listOf(o("Hammer_Curls", "db"), o("Cable_Hammer_Curls_-_Rope_Attachment", "cable"), home("Hammer_Curls", BOTTLE))
private val bench = listOf(o("Barbell_Bench_Press_-_Medium_Grip", "bb", "bench", "rack"), o("Dumbbell_Bench_Press", "db", "bench"), o("Machine_Bench_Press", "chestm"), o("Leverage_Chest_Press", "chestm"), o("Smith_Machine_Bench_Press", "smith", "bench"), o("Standing_Cable_Chest_Press", "cable"), o("Pushups"))
private val onearm = listOf(o("One-Arm_Dumbbell_Row", "db"), o("Seated_Cable_Rows", "row"), o("Seated_One-arm_Cable_Pulley_Rows", "cable"), home("One-Arm_Dumbbell_Row", BAG))
private val shrug = listOf(o("Dumbbell_Shrug", "db"), o("Cable_Shrugs", "cable"), o("Smith_Machine_Behind_the_Back_Shrug", "smith"), home("Dumbbell_Shrug", BAG))
private val squat = listOf(o("Barbell_Squat", "bb", "rack"), o("Hack_Squat", "hack"), o("Smith_Machine_Squat", "smith"), o("Goblet_Squat", "db"), o("Bodyweight_Squat"))
private val rdl = listOf(o("Romanian_Deadlift", "bb"), o("Stiff-Legged_Dumbbell_Deadlift", "db"), o("Smith_Machine_Stiff-Legged_Deadlift", "smith"), o("Single_Leg_Glute_Bridge"))
private val legcurl = listOf(o("Lying_Leg_Curls", "legcurl"), o("Seated_Leg_Curl", "legcurl"), o("Butt_Lift_Bridge"))
private val knee = listOf(o("Hanging_Leg_Raise", "pullup"), o("Ab_Crunch_Machine", "abm"), o("Knee_Hip_Raise_On_Parallel_Bars", "dips"), o("Reverse_Crunch"))
private val crunch = listOf(o("Cable_Crunch", "cable"), o("Ab_Crunch_Machine", "abm"), o("Crunches"))
private val cableFly = listOf(o("Cable_Crossover", "cable"), o("Flat_Bench_Cable_Flyes", "cable", "bench"), o("Butterfly", "pecdeck"), o("Dumbbell_Flyes", "db", "bench"), o("Incline_Push-Up_Wide"))
private val dbCurl = listOf(o("Dumbbell_Bicep_Curl", "db"), o("Machine_Bicep_Curl", "curlm"), o("Barbell_Curl", "bb"), o("EZ-Bar_Curl", "ez"), o("Standing_Biceps_Cable_Curl", "cable"), home("Dumbbell_Bicep_Curl", BAG))
private val chestRow = listOf(o("Dumbbell_Incline_Row", "db", "incline"), o("Leverage_Iso_Row", "rowm"), o("Seated_Cable_Rows", "row"), o("Bent_Over_Two-Dumbbell_Row", "db"), o("Superman"))
private val rearFly = listOf(o("Reverse_Flyes", "db", "incline"), o("Seated_Bent-Over_Rear_Delt_Raise", "db"), o("Reverse_Machine_Flyes", "pecdeck"), o("Cable_Rear_Delt_Fly", "cable"), o("Face_Pull", "cable"), home("Seated_Bent-Over_Rear_Delt_Raise", BOTTLE))
private val lunges = listOf(o("Barbell_Walking_Lunge", "bb"), o("Dumbbell_Lunges", "db"), o("Bodyweight_Walking_Lunge"))
private val cardio = listOf(o("Walking_Treadmill", "treadmill"), o("Running_Treadmill", "treadmill"), o("Bicycling_Stationary", "bike"), home("Walking_Treadmill", "No treadmill or bike ticked: walk briskly outside"))

private fun lift(key: String, muscle: String, low: Int, high: Int, options: List<Option>, step: Float = 2.5f) =
    Slot(key, 2, low, high, options, muscle = muscle, step = step)
private fun cardioSlot(key: String, low: Int, high: Int) = Slot(key, 1, low, high, cardio, "minutes", rotate = true, muscle = "Cardio")

/** The routine: 2 sets to failure per lift. If the gym lacks a lift's equipment, the next option in its list stands in. */
val SESSIONS: List<Pair<String, List<Slot>>> = listOf(
    "Chest, delts and arms" to listOf(
        lift("bench", "Chest", 6, 12, bench), lift("ohp", "Shoulders", 8, 12, ohp), lift("fly", "Chest", 10, 15, cableFly),
        lift("curl", "Biceps", 8, 15, dbCurl), lift("lateral", "Shoulders", 12, 20, lateral), lift("pushdown", "Triceps", 10, 20, pushdown),
    ),
    "Upper body" to listOf(
        lift("onearm", "Back", 8, 12, onearm), lift("incline", "Chest", 8, 12, incline), lift("csrow", "Back", 8, 12, chestRow),
        lift("hammer", "Biceps", 10, 15, hammer), lift("rear", "Shoulders", 12, 20, rearFly), lift("overhead", "Triceps", 10, 15, overhead),
    ),
    "Legs and abs" to listOf(
        lift("squat", "Legs", 8, 12, squat, 5f), lift("rdl", "Legs", 8, 12, rdl, 5f), lift("lunge", "Legs", 10, 15, lunges),
        lift("legcurl", "Legs", 10, 15, legcurl, 5f), lift("knee", "Abs", 10, 20, knee), lift("crunch", "Abs", 10, 20, crunch),
    ),
    "Back and cardio" to listOf(
        lift("pulldown", "Back", 6, 12, pulldown), lift("row", "Back", 8, 12, row), lift("mrow", "Back", 8, 12, machineRow),
        lift("shrug", "Back", 10, 15, shrug), cardioSlot("cardio", 20, 30),
    ),
)

val SESSION_NOTE = mapOf("Upper body" to "Travelling? This one works in a hotel gym")

val MUSCLES = listOf("Chest", "Shoulders", "Back", "Biceps", "Triceps", "Legs", "Abs", "Cardio")

/** Which muscle an exercise trains, from the slot that offers it. */
val MUSCLE_OF: Map<String, String> = SESSIONS.flatMap { it.second }.flatMap { s -> s.options.map { it.id to s.muscle } }.reversed().toMap()

/** Sets per muscle in one full week of the routine. */
val PLANNED: Map<String, Int> = SESSIONS.flatMap { it.second }.groupingBy { it.muscle }.fold(0) { n, s -> n + s.sets }

/** Five minutes before lifting. */
val STRETCH = listOf("Arm circles, 30 s each way", "Cross-body shoulder stretch, 30 s each side", "Doorway chest stretch, 30 s each side", "Overhead triceps stretch, 30 s each side", "Standing quad stretch, 30 s each side", "Hip circles, 30 s each way")

/** "2 sets to failure · 8–12 reps": the last rep is the one you can't finish with clean form. */
fun Slot.target(n: Int) = if (unit == "reps") "$n sets to failure · $low–$high reps" else "$low–$high $unit"

/** The gym shuts on the 2nd and 4th Saturday of every month. */
fun gymClosed(d: LocalDate) = d.dayOfWeek == SATURDAY && (d.dayOfMonth - 1) / 7 in setOf(1, 3)

/** Which planned weekday's session `d` trains: its own, or Saturday's moved to Sunday when Saturday was closed. Null means rest. */
fun trainDay(plan: Set<DayOfWeek>, d: LocalDate): DayOfWeek? = when {
    gymClosed(d) -> null
    d.dayOfWeek in plan -> d.dayOfWeek
    d.dayOfWeek == SUNDAY && SATURDAY in plan && gymClosed(d.minusDays(1)) -> SATURDAY
    else -> null
}

/** The chosen gym days, any number from 1 to 7: the workouts repeat across them. None valid means Monday to Friday. */
fun gymDays(days: String?): Set<DayOfWeek> {
    val chosen = days?.split(",")?.mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 1..7 } }?.distinct()?.sorted()
    return (chosen?.takeIf { it.isNotEmpty() } ?: (1..5).toList()).map { DayOfWeek.of(it) }.toSet()
}

/** Sets of a muscle planned in a week of `gymDays` days: the split's total scaled by how often it comes round. */
fun weekPlan(muscle: String, gymDays: Int) = ((PLANNED[muscle] ?: 0) * gymDays + SESSIONS.size - 1) / SESSIONS.size

/** The date a weekday tab means: today for today's session, else its next turn. */
fun dateOf(k: DayOfWeek, today: LocalDate, days: Set<DayOfWeek>): LocalDate =
    if (k == trainDay(days, today)) today else today.plusDays(((k.value - today.dayOfWeek.value + 7) % 7).toLong())

/**
 * Which session `d` (today or later) trains. Sessions run in order, so a missed day pushes the order along:
 * Monday's session missed means Tuesday does it. `done` maps each date you logged sets on to the session you did.
 * `skipped` means you said you didn't go today, so today's session waits for the next gym day.
 */
fun sessionIndex(done: Map<LocalDate, Int>, today: LocalDate, d: LocalDate, days: Set<DayOfWeek>, skipped: Boolean = false, n: Int = SESSIONS.size): Int {
    val base = done[today] ?: done.filterKeys { it < today }.maxByOrNull { it.key }?.let { it.value + 1 } ?: 0
    // a day you trained on counts even if it wasn't a gym day, so the next gym day moves on
    val skipToday = skipped && today !in done
    val trained = generateSequence(today) { it.plusDays(1) }.takeWhile { it < d }
        .count { (trainDay(days, it) != null && !(it == today && skipToday)) || (it == today && today in done) }
    return (base + trained).mod(n)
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

data class Lift(val ex: String, val kg: Float, val reps: Int, val before: Float?)
data class Report(val days: Int, val sets: Int, val kg: Float, val cardioMin: Int, val setsBy: Map<String, Int>, val kgBy: Map<String, Float>, val lifts: List<Lift>)

/** The week starting `monday`: what you lifted, which muscles it hit, and each lift's top set against your best before that week. */
fun report(log: Map<LocalDate, List<SetLog>>, monday: LocalDate): Report {
    val week = log.filterKeys { it >= monday && it < monday.plusDays(7) }
    val all = week.values.flatten()
    val lifting = all.filter { MUSCLE_OF[it.ex] != "Cardio" }
    val before = log.filterKeys { it < monday }.values.flatten().groupBy { it.ex }.mapValues { (_, v) -> v.maxOf { it.kg } }
    return Report(
        days = week.count { it.value.isNotEmpty() },
        sets = lifting.size,
        kg = lifting.sumOf { (it.kg * it.reps).toDouble() }.toFloat(),
        cardioMin = all.filter { MUSCLE_OF[it.ex] == "Cardio" }.sumOf { it.reps },
        setsBy = lifting.groupingBy { MUSCLE_OF[it.ex] ?: "Other" }.eachCount(),
        kgBy = lifting.groupBy { MUSCLE_OF[it.ex] ?: "Other" }.mapValues { (_, v) -> v.sumOf { (it.kg * it.reps).toDouble() }.toFloat() },
        lifts = lifting.groupBy { it.ex }.map { (ex, v) -> v.maxWith(compareBy({ it.kg }, { it.reps })).let { Lift(ex, it.kg, it.reps, before[ex]) } }.sortedByDescending { it.kg },
    )
}

/** To one decimal, so sums and estimates read as 53.3 and not 53.333336. */
fun round1(v: Float) = Math.round(v * 10) / 10f

/** Estimated one-rep max, Epley. shortcut: drifts high above about 12 reps, so it's a rough guide for the 20-rep isolation lifts. */
fun est1rm(kg: Float, reps: Int): Float? = if (kg <= 0f || reps < 1) null else kg * (1 + reps / 30f)

/** A set that beats everything you did on this exercise before: more weight, or more reps at your top weight. Your first time on a lift is not a record. */
fun isPr(before: List<SetLog>, s: SetLog): Boolean {
    if (before.isEmpty() || s.kg <= 0f) return false
    val top = before.maxOf { it.kg }
    return s.kg > top || (s.kg == top && s.reps > before.filter { it.kg == top }.maxOf { it.reps })
}

/** Best estimated one-rep max of each weighted lift, strongest first. */
fun bests(log: Map<LocalDate, List<SetLog>>): List<Pair<String, Float>> =
    log.values.flatten().mapNotNull { s -> est1rm(s.kg, s.reps)?.let { s.ex to it } }
        .groupBy({ it.first }, { it.second }).map { (ex, v) -> ex to v.max() }.sortedByDescending { it.second }

/** Everything you logged as CSV, for a backup you can keep: one row per set, one per body weight. */
fun csv(log: Map<LocalDate, List<SetLog>>, weights: Map<LocalDate, Float>): String =
    (listOf("date,exercise,kg,reps") + log.toSortedMap().flatMap { (d, v) -> v.map { "$d,${it.ex},${kgText(it.kg)},${it.reps}" } } +
        weights.toSortedMap().map { (d, w) -> "$d,bodyweight,${kgText(w)}," }).joinToString("\n")
