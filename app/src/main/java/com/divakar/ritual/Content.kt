package com.divakar.ritual

/* Everything the app suggests. All of it written for Ritual; add a line to add an item. */

private fun list(s: String) = s.trimIndent().lines()

val QUESTS = list("""
    Take a 20 minute walk somewhere new
    Screen off for the hour before bed
    Message a friend you haven't spoken to in a month
    Watch a sunset with your phone in your pocket
    Cook or assemble one meal yourself
    Eat one meal without any screen
    Clear your desk completely
    Give someone a specific compliment
    Sit outside for 15 minutes doing nothing
    Take five photos of things you usually ignore
    Read 10 pages of a real book
    Call someone at home
    Say yes to a plan you'd normally skip
    Visit a part of campus you've never seen
    Draw whatever is in front of you for 10 minutes
    Learn three words in a new language
    Write a thank you note and send it
    Start a conversation with a classmate
    Go to bed before 11
    Delete 50 photos you don't need
    Stretch for 15 minutes with music
    Eat a fruit you rarely buy
    Take the stairs all day
    Listen to a full album start to finish
    Plan a day trip with friends
    Fix one small thing you've been putting off
    Ask someone about their work and listen
    Spend an hour without headphones
    Tidy one drawer or shelf
    Try a new street food stall
    Wake up early and see the morning
    Teach someone something you know
    Put your phone in another room for two hours
    Write down one goal for this month
    Join a game or a sport for 30 minutes
    Make something with your hands
""")

val HABITS = list("""
    Make your bed
    Protein with every meal
    Log every meal
    Walk after dinner
    Screen off 30 min before bed
    Same bedtime every night
    25 minutes of focused work
    5 minutes of slow breathing
    Read 10 pages
    No phone for the first 30 minutes
    Morning sunlight, 10 minutes
    Eat two fruits
    Brush and floss at night
    Plan tomorrow tonight
    Practise an instrument
    Sketch for 10 minutes
    Tidy for 10 minutes
    Write three lines in the journal
""")

val HOBBIES = list("""
    Sketching
    Photography walk
    Guitar
    Cooking
    Origami
    Gardening
    Running
    Cycling
    Chess
    Calligraphy
    Journaling
    Dancing
    Swimming
    Badminton
    Stargazing
    Clay modelling
    Reading fiction
    Learning a language
    Animation
    Hiking
    Singing
    Poetry
""")

val VICES = list("""
    Doomscrolling
    Junk food
    Smoking or vaping
    Late nights
    Alcohol
    Sugary drinks
    Gambling
    Too much gaming
    Too much caffeine
    Procrastination
""")

val URGE_SWAPS = list("""
    Drink a full glass of water
    Walk for five minutes
    Message someone you trust
    Put the phone in another room
    Wait ten minutes, then decide again
""")

class Challenge(val name: String, val days: Int, val strict: Boolean, val rules: List<String>)

val CHALLENGES = listOf(
    Challenge("75-day grind", 75, true, listOf("45 minutes of training or walking", "Eat to your plan", "Hit the water goal", "Read 10 pages", "Take a progress photo")),
    Challenge("30-day push-up builder", 30, false, listOf("Do your push-ups", "Add one rep when yesterday felt easy")),
    Challenge("21-day reader", 21, false, listOf("Read 10 pages")),
    Challenge("14-day early start", 14, true, listOf("Up before 7", "No phone for the first 30 minutes")),
    Challenge("7-day phone reset", 7, true, listOf("No phone in bed", "One hour fully offline", "No feed before noon")),
)

class Lesson(val title: String, val tag: String, val body: String, val action: String)

val LESSONS = listOf(
    Lesson("Start smaller than feels useful", "Grit", "A habit you can do on your worst day survives. One push-up, one page, two minutes. The size grows later, once turning up is automatic.", "Shrink one habit until it takes under two minutes"),
    Lesson("Tie it to something you already do", "Grit", "Memory is a weak trigger. An existing routine is a strong one. Decide the exact moment: after brushing, after dinner, after your last class.", "Write one line: after I ___, I will ___"),
    Lesson("Never miss twice", "Grit", "One missed day changes very little. The second one starts a new pattern. Plan the comeback instead of aiming for a perfect record.", "Decide what your smallest comeback day looks like"),
    Lesson("Muscle needs a reason to grow", "Body", "Muscles adapt when the work slowly gets harder: more weight, more reps or cleaner form than last time. Logging sets is how you can tell.", "Beat one set from your last session by a single rep"),
    Lesson("Sleep is part of training", "Body", "Training is the signal, recovery is when the body acts on it. Short nights make sessions feel harder and cravings louder.", "Set a bedtime for tonight and an alarm to start winding down"),
    Lesson("Eat protein early", "Body", "Spreading protein across the day is easier than catching up at night. Eggs, milk, curd, dal, chana, soya and paneer all count.", "Add one protein food to breakfast tomorrow"),
    Lesson("One thing on screen", "Mind", "Switching tasks has a cost: part of your attention stays behind. A short block on one thing beats a long one full of checks.", "Run one 25 minute focus timer with your phone face down"),
    Lesson("Name the feeling", "Mind", "Putting a plain word on what you feel creates a little distance from it. Tired, nervous and bored need different answers.", "Write one sentence about how today actually felt"),
    Lesson("Make the bad choice slower", "Mind", "Willpower works less often than friction. Log out, move the app, leave the snack at the shop. Every extra step gives you time to choose.", "Add one step between you and your biggest time sink"),
    Lesson("Plan to meet people", "Soul", "Friendships fade from lack of repeats, not from arguments. A fixed time each week does more than good intentions.", "Invite one person to something with a day and a time"),
    Lesson("Collect first times", "Soul", "Days that repeat blur together. A new place, food or skill gives a week something to be remembered by.", "Pick one side quest you've never tried"),
    Lesson("Notice what went right", "Soul", "Problems announce themselves, good moments don't. Writing them down trains you to catch them.", "Save three good things in the gratitude tool"),
)

// Short takes on the central idea of each book, in our own words
val BOOKS = listOf(
    Lesson("Atomic Habits", "James Clear", "Small actions repeated daily add up. Aim at becoming the kind of person who does the thing, and shape your surroundings so the good choice is obvious, easy and satisfying.", "Change one thing in your room that makes a good habit easier"),
    Lesson("Deep Work", "Cal Newport", "Long stretches of undistracted effort produce your best work and are getting rarer. Schedule them, protect them, and let yourself be bored in between.", "Block 45 minutes tomorrow for your hardest task"),
    Lesson("The Power of Habit", "Charles Duhigg", "A habit runs as a loop of cue, routine and reward. Keep the cue and the reward, swap the routine, and an old habit becomes easier to change.", "Write down the cue and reward behind one habit you dislike"),
    Lesson("Mindset", "Carol Dweck", "Believing ability can be developed changes how you meet difficulty: effort and mistakes read as information instead of a verdict.", "Add the word yet to one thing you say you can't do"),
    Lesson("Man's Search for Meaning", "Viktor Frankl", "Drawing on his survival of Nazi camps, Frankl argues that people can endure a great deal when they find meaning, in work, in love or in the stance they take.", "Name one person or project that makes effort worth it"),
    Lesson("Essentialism", "Greg McKeown", "Doing fewer things well beats doing many things thinly. If you don't choose your priorities, other people's requests will choose them.", "Say no to one thing this week"),
    Lesson("Four Thousand Weeks", "Oliver Burkeman", "A life is short and you will never clear the list. Accepting that makes it easier to pick what matters and give it your full attention.", "Choose one thing to deliberately leave undone today"),
    Lesson("Meditations", "Marcus Aurelius", "Notes a Roman emperor wrote to himself: separate what you control from what you don't, do the duty in front of you, and remember that time is limited.", "Sort today's worry into what you can and can't control"),
)

class Prompts(val name: String, val questions: List<String>)

val SESSIONS_AWARE = listOf(
    Prompts("Evening review", listOf("What went well today?", "What drained you?", "What would you do differently?")),
    Prompts("What do I want?", listOf("What do you want more of this month?", "What do you want less of?", "What is one step this week?")),
    Prompts("Untangle a worry", listOf("What is on your mind?", "Which part can you control?", "What is the next small action?")),
    Prompts("Who am I becoming?", listOf("Describe yourself 90 days from now", "What does that person do on a normal day?", "What can you copy tomorrow?")),
)

/** Reminder lines per tone: morning, then evening. */
val NUDGES: Map<String, Pair<List<String>, List<String>>> = mapOf(
    "Positive" to (listOf("A fresh day. Start with one small win", "You showed up yesterday for yourself. Again today?", "Good morning. Your side quest is waiting") to
        listOf("Still time to finish today's list", "One more tick before you rest", "Future you will be glad about tonight")),
    "Stoic" to (listOf("The day is yours to use", "Do what is in front of you", "Begin. Mood is not required") to
        listOf("The day is closing. Finish what you chose", "What remains is within your control", "Act now, rest after")),
    "Harsh" to (listOf("Up. The list won't tick itself", "Excuses build nothing. Start", "Yesterday doesn't count today") to
        listOf("Your list is still open. Fix that", "Skipping tonight costs your streak", "Stop scrolling. Finish the day")),
)
