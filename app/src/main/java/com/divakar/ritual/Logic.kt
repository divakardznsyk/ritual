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
    fun available(have: Set<String>) = options.filter { have.containsAll(it.needs) }
    fun pick(have: Set<String>, swap: String?): Option =
        available(have).let { a -> a.firstOrNull { it.id == swap } ?: a.first() }
}

private fun o(id: String, vararg needs: String) = Option(id, needs.toSet())
private fun home(id: String, note: String) = Option(id, note = note)
private const val BOTTLE = "No machine ticked for this: use filled water bottles"
private const val BAG = "No machine ticked for this: use a loaded backpack"

private val incline = listOf(o("Incline_Dumbbell_Press", "db", "incline"), o("Smith_Machine_Incline_Bench_Press", "smith", "incline"), o("Leverage_Incline_Chest_Press", "chestm"), o("Barbell_Incline_Bench_Press_-_Medium_Grip", "bb", "incline", "rack"), o("Dumbbell_Bench_Press", "db", "bench"), o("Incline_Push-Up"))
private val ohp = listOf(o("Dumbbell_Shoulder_Press", "db"), o("Machine_Shoulder_Military_Press", "shoulderm"), o("Smith_Machine_Overhead_Shoulder_Press", "smith"), o("Standing_Military_Press", "bb"), home("Pushups", "Raise your hips high to load the shoulders"))
private val lateral = listOf(o("Side_Lateral_Raise", "db"), o("Cable_Seated_Lateral_Raise", "cable"), home("Side_Lateral_Raise", BOTTLE))
private val pushdown = listOf(o("Triceps_Pushdown", "cable"), o("Standing_Dumbbell_Triceps_Extension", "db"), o("Bench_Dips", "bench"), o("Incline_Push-Up_Close-Grip"))
private val overhead = listOf(o("Cable_Rope_Overhead_Triceps_Extension", "cable"), o("Standing_Dumbbell_Triceps_Extension", "db"), o("Standing_Overhead_Barbell_Triceps_Extension", "bb"), o("Incline_Push-Up_Close-Grip"))
private val pulldown = listOf(o("Wide-Grip_Lat_Pulldown", "latpd"), o("Close-Grip_Front_Lat_Pulldown", "latpd"), o("Pullups", "pullup"), o("Inverted_Row", "smith"), home("Bent_Over_Two-Dumbbell_Row", BAG))
private val row = listOf(o("Seated_Cable_Rows", "row"), o("Bent_Over_Two-Dumbbell_Row", "db"), o("Bent_Over_Barbell_Row", "bb"), o("Inverted_Row", "smith"), home("Bent_Over_Two-Dumbbell_Row", BAG))
private val rear = listOf(o("Face_Pull", "cable"), o("Reverse_Machine_Flyes", "pecdeck"), o("Reverse_Flyes", "db", "incline"), o("Seated_Bent-Over_Rear_Delt_Raise", "db"), home("Seated_Bent-Over_Rear_Delt_Raise", BOTTLE))
private val revfly = listOf(rear[1], rear[2], o("Cable_Rear_Delt_Fly", "cable"), rear[3], rear[4])
private val curl = listOf(o("Barbell_Curl", "bb"), o("EZ-Bar_Curl", "ez"), o("Dumbbell_Bicep_Curl", "db"), o("Standing_Biceps_Cable_Curl", "cable"), home("Dumbbell_Bicep_Curl", BAG))
private val hammer = listOf(o("Hammer_Curls", "db"), o("Cable_Hammer_Curls_-_Rope_Attachment", "cable"), home("Hammer_Curls", BOTTLE))
private val inclcurl = listOf(o("Incline_Dumbbell_Curl", "db", "incline"), o("Dumbbell_Bicep_Curl", "db"), o("Standing_Biceps_Cable_Curl", "cable"), o("EZ-Bar_Curl", "ez"), home("Dumbbell_Bicep_Curl", BOTTLE))
private val dip = listOf(o("Dips_-_Triceps_Version", "dips"), o("Triceps_Pushdown", "cable"), o("Bench_Dips", "bench"), o("Incline_Push-Up_Close-Grip"))
private val wrist = listOf(o("Palms-Up_Barbell_Wrist_Curl_Over_A_Bench", "bb", "bench"), o("Seated_Dumbbell_Palms-Up_Wrist_Curl", "db"), home("Seated_Dumbbell_Palms-Up_Wrist_Curl", BOTTLE))
private val bench = listOf(o("Barbell_Bench_Press_-_Medium_Grip", "bb", "bench", "rack"), o("Dumbbell_Bench_Press", "db", "bench"), o("Machine_Bench_Press", "chestm"), o("Smith_Machine_Bench_Press", "smith", "bench"), o("Pushups"))
private val onearm = listOf(o("One-Arm_Dumbbell_Row", "db"), o("Seated_Cable_Rows", "row"), home("One-Arm_Dumbbell_Row", BAG))
private val squat = listOf(o("Barbell_Squat", "bb", "rack"), o("Smith_Machine_Squat", "smith"), o("Goblet_Squat", "db"), o("Bodyweight_Squat"))
private val rdl = listOf(o("Romanian_Deadlift", "bb"), o("Stiff-Legged_Dumbbell_Deadlift", "db"), o("Smith_Machine_Stiff-Legged_Deadlift", "smith"), o("Single_Leg_Glute_Bridge"))
private val press = listOf(o("Leg_Press", "legpress"), o("Dumbbell_Lunges", "db"), o("Bodyweight_Walking_Lunge"))
private val calf = listOf(o("Standing_Calf_Raises", "calfm"), o("Smith_Machine_Calf_Raise", "smith"), o("Standing_Dumbbell_Calf_Raise", "db"), home("Standing_Dumbbell_Calf_Raise", BAG))
private val knee = listOf(o("Hanging_Leg_Raise", "pullup"), o("Knee_Hip_Raise_On_Parallel_Bars", "dips"), o("Reverse_Crunch"))
private val farmer = listOf(o("Farmers_Walk", "db"), home("Farmers_Walk", BAG))

val SESSIONS: List<Pair<String, List<Slot>>> = listOf(
    ("Push" to listOf(Slot("incline", 3, 8, 10, incline), Slot("ohp", 3, 8, 10, ohp), Slot("lateral", 4, 12, 15, lateral), Slot("pushdown", 3, 10, 15, pushdown), Slot("overhead", 2, 10, 12, overhead))),
    ("Pull" to listOf(Slot("pulldown", 3, 8, 12, pulldown), Slot("row", 3, 8, 12, row), Slot("rear", 3, 12, 15, rear), Slot("curl", 3, 8, 12, curl), Slot("hammer", 3, 10, 12, hammer))),
    ("Legs and core" to listOf(Slot("squat", 3, 8, 10, squat), Slot("rdl", 3, 8, 10, rdl), Slot("press", 2, 10, 12, press), Slot("calf", 3, 12, 15, calf), Slot("knee", 3, 8, 15, knee))),
    ("Shoulders and arms" to listOf(Slot("ohp2", 3, 8, 10, ohp), Slot("lateral2", 4, 12, 15, lateral), Slot("revfly", 3, 12, 15, revfly), Slot("inclcurl", 3, 10, 12, inclcurl), Slot("dip", 3, 8, 12, dip), Slot("wrist", 2, 12, 15, wrist))),
    ("Upper and core" to listOf(Slot("bench", 3, 6, 10, bench), Slot("onearm", 3, 8, 12, onearm), Slot("pushup", 2, 8, 20, listOf(o("Pushups"))), Slot("farmer", 3, 30, 40, farmer, "metres"), Slot("plank", 3, 30, 45, listOf(o("Plank")), "seconds"))),
)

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
    Triple("smith", "Smith machine", "Smith_Machine_Squat"), Triple("cable", "Cable station", "Triceps_Pushdown"),
    Triple("latpd", "Lat pulldown", "Wide-Grip_Lat_Pulldown"), Triple("row", "Seated row", "Seated_Cable_Rows"),
    Triple("pullup", "Pull-up bar", "Pullups"), Triple("dips", "Dip bars", "Dips_-_Triceps_Version"),
    Triple("chestm", "Chest press machine", "Machine_Bench_Press"), Triple("shoulderm", "Shoulder press machine", "Machine_Shoulder_Military_Press"),
    Triple("pecdeck", "Rear delt / pec deck", "Reverse_Machine_Flyes"), Triple("legpress", "Leg press", "Leg_Press"),
    Triple("calfm", "Calf raise machine", "Standing_Calf_Raises"),
)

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
