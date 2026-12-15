package com.divakar.ritual

import java.time.DayOfWeek
import java.time.DayOfWeek.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class Targets(val kcal: Int, val protein: Int, val fat: Int, val carbs: Int)

/** Mifflin-St Jeor (male), moderately active, +300 lean bulk, rounded to 50. */
fun targets(kg: Float, cm: Int, age: Int): Targets {
    val kcal = (((10 * kg + 6.25f * cm - 5 * age + 5) * 1.55f + 300) / 50).roundToInt() * 50
    val p = (kg * 1.8f).roundToInt()
    val f = (kg * 1.4f).roundToInt()
    return Targets(kcal, p, f, (kcal - p * 4 - f * 9) / 4)
}

val MEALS = listOf("Breakfast", "Lunch", "Snacks", "Dinner")

data class Food(val name: String, val kcal: Int, val p: Int, val c: Int, val f: Int, val meal: String = "") {
    fun line() = "$name|$kcal|$p|$c|$f" + if (meal.isEmpty()) "" else "|$meal"
}

/** The meal a new entry most likely belongs to at this hour. */
fun mealAt(hour: Int) = when (hour) { in 4..10 -> "Breakfast"; in 11..15 -> "Lunch"; in 19..23 -> "Dinner"; else -> "Snacks" }

/** A packet's per-100 g label values scaled to what was eaten. Null if the numbers are unusable. */
fun portion(name: String, grams: Int, kcal: Double, p: Double, c: Double, f: Double): Food? {
    if (grams !in 1..2000 || kcal.isNaN() || kcal !in 0.0..950.0) return null
    fun at(v: Double) = if (v.isNaN()) 0 else (v.coerceIn(0.0, 950.0) * grams / 100).roundToInt()
    return Food(clean("${clean(name).take(30)}, $grams g"), at(kcal), at(p), at(c), at(f))
}

/** Timeouts, overload, a missing model or a per-model limit: another model may still answer. */
fun tryNextModel(status: Int) = status == 0 || status == 404 || status == 429 || status >= 500

fun clean(s: String) = s.replace(Regex("[|\n\r]"), " ").trim().take(40)
fun lines(s: String?) = s?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
fun foods(s: String?) = lines(s).mapNotNull { l ->
    val a = l.split("|")
    val n = a.drop(1).take(4).mapNotNull { it.toIntOrNull() }
    if (a.size in 5..6 && n.size == 4) Food(a[0], n[0], n[1], n[2], n[3], a.getOrElse(5) { "" }) else null
}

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
    fun pick(have: Set<String>, swap: String?, machinesFirst: Boolean = false): Option =
        available(have, machinesFirst).let { a -> a.firstOrNull { it.id == swap } ?: a.first() }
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
private val pulldown = listOf(o("Wide-Grip_Lat_Pulldown", "latpd"), o("Close-Grip_Front_Lat_Pulldown", "latpd"), o("Underhand_Cable_Pulldowns", "latpd"), o("Pullups", "pullup"), o("Inverted_Row", "smith"), home("Bent_Over_Two-Dumbbell_Row", BAG))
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
private val bench = listOf(o("Barbell_Bench_Press_-_Medium_Grip", "bb", "bench", "rack"), o("Dumbbell_Bench_Press", "db", "bench"), o("Machine_Bench_Press", "chestm"), o("Leverage_Chest_Press", "chestm"), o("Smith_Machine_Bench_Press", "smith", "bench"), o("Standing_Cable_Chest_Press", "cable"), o("Pushups"))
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

val SESSIONS: List<Pair<String, List<Slot>>> = listOf(
    ("Push" to listOf(Slot("incline", 3, 8, 10, incline), Slot("fly", 3, 10, 15, fly), Slot("ohp", 3, 8, 10, ohp), Slot("lateral", 4, 12, 15, lateral), Slot("pushdown", 3, 10, 15, pushdown), Slot("overhead", 2, 10, 12, overhead))),
    ("Pull" to listOf(Slot("pulldown", 3, 8, 12, pulldown), Slot("row", 3, 8, 12, row), Slot("mrow", 3, 10, 12, machineRow), Slot("rear", 3, 12, 15, rear), Slot("curl", 3, 8, 12, curl), Slot("preacher", 3, 10, 12, preacher), Slot("hammer", 3, 10, 12, hammer))),
    ("Legs and core" to listOf(Slot("squat", 3, 8, 10, squat), Slot("press", 3, 10, 12, press), Slot("rdl", 3, 8, 10, rdl), Slot("legext", 3, 12, 15, legext), Slot("legcurl", 3, 10, 15, legcurl), Slot("calf", 3, 12, 15, calf), Slot("knee", 3, 8, 15, knee), Slot("cardio", 1, 10, 15, cardio, "minutes"))),
    ("Shoulders and arms" to listOf(Slot("ohp2", 3, 8, 10, ohp), Slot("lateral2", 4, 12, 15, lateral), Slot("revfly", 3, 12, 15, revfly), Slot("inclcurl", 3, 10, 12, inclcurl), Slot("tri", 3, 10, 12, tri), Slot("dip", 3, 8, 12, dip), Slot("wrist", 2, 12, 15, wrist))),
    ("Upper and core" to listOf(Slot("bench", 3, 6, 10, bench), Slot("onearm", 3, 8, 12, onearm), Slot("shrug", 3, 10, 15, shrug), Slot("pushup", 2, 8, 20, listOf(o("Pushups"))), Slot("farmer", 3, 30, 40, farmer, "metres"), Slot("plank", 3, 30, 45, listOf(o("Plank")), "seconds"), Slot("crunch", 3, 12, 20, crunch), Slot("cardio2", 1, 10, 15, cardio, "minutes"))),
)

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

fun slideEarned(tasks: List<String>, done: List<String>, water: Int, goal: Int, logged: Int, planned: Int) =
    done.containsAll(tasks) && water >= goal && logged * 10 >= planned * 7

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

/** What the gym has, as ticked in "My gym". Used once, so existing installs match too. */
const val MY_GYM = "legext,legcurl,curlm,chestm,pullup,pecdeck,shoulderm,legpress,calfm,abm,smith,db,bike,treadmill,rower,stepper"

val FOODS = foods("""Roti, 1|110|3|20|2
Rice, 1 katori|195|4|43|0
Dal, 1 katori|150|8|20|4
Sabzi, 1 katori|130|3|12|8
Chana or rajma, 1 katori|180|9|26|4
Paneer, 100 g|290|18|4|22
Curd, 1 katori|90|5|7|5
Egg, 1 boiled|72|6|0|5
Muesli, 50 g|190|5|33|4
Milk, 250 ml|160|8|12|8
Poha, 1 plate|270|6|45|8
Banana, 1|105|1|27|0
Peanuts, 30 g|170|8|5|14
Egg omelette, 2 eggs|190|13|2|14
Egg bhurji, 2 eggs|220|14|4|16
Egg curry, 2 eggs|260|15|8|18
Egg white, 1|17|4|0|0
Chapati with ghee, 1|140|3|20|5
Paratha, 1|210|5|28|9
Aloo paratha, 1|290|6|40|12
Bhakri, 1|150|4|30|2
Puri, 1|100|2|12|5
Bread, 2 slices|160|6|30|2
Jeera rice, 1 katori|230|4|42|5
Veg pulao, 1 plate|330|7|55|9
Veg biryani, 1 plate|420|9|65|13
Khichdi, 1 plate|320|11|55|7
Curd rice, 1 plate|300|8|48|8
Sambar, 1 katori|110|5|16|3
Usal, 1 katori|190|10|26|6
Soya chunk sabzi, 1 katori|180|16|12|8
Paneer sabzi, 1 katori|280|13|8|22
Aloo sabzi, 1 katori|180|3|24|8
Salad, 1 plate|40|2|8|0
Upma, 1 plate|250|6|40|7
Idli, 2|130|4|26|1
Medu vada, 2|280|7|30|15
Dosa, 1 plain|170|4|29|4
Masala dosa, 1|330|7|50|12
Misal pav, 1 plate|480|17|62|18
Vada pav, 1|290|6|40|12
Samosa, 1|260|4|30|14
Maggi, 1 pack|310|7|44|12
Sandwich, veg|260|8|38|8
Oats, 50 g|190|7|33|4
Roasted chana, 50 g|185|10|30|3
Soya chunks, 50 g dry|170|26|16|0
Peanut butter, 1 tbsp|95|4|3|8
Almonds, 10|70|3|3|6
Dates, 3|200|2|54|0
Apple, 1|95|0|25|0
Orange, 1|60|1|15|0
Buttermilk, 1 glass|60|3|5|3
Lassi, sweet glass|220|7|32|7
Tea with milk, 1 cup|90|2|13|3
Coffee with milk, 1 cup|100|3|13|4
Banana shake, 1 glass|320|10|52|9
Chicken curry, 1 katori|280|24|6|18
Chicken breast, 100 g|165|31|0|4""")

val COMBOS: Map<String, List<Food>> = FOODS.associateBy { it.name }.let { f ->
    fun g(n: String) = f.getValue(n)
    mapOf(
        "Muesli breakfast" to listOf(g("Muesli, 50 g"), g("Milk, 250 ml"), g("Egg, 1 boiled"), g("Egg, 1 boiled")),
        "Mess thali" to listOf(g("Roti, 1"), g("Roti, 1"), g("Roti, 1"), g("Rice, 1 katori"), g("Dal, 1 katori"), g("Sabzi, 1 katori"), g("Curd, 1 katori")),
    )
}
