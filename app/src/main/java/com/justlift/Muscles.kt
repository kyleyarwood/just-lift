package com.justlift

import kotlinx.serialization.Serializable

@Serializable
enum class Muscle(val label: String) {
    CHEST("Chest"),
    FRONT_DELTS("Front delts"),
    SIDE_DELTS("Side delts"),
    REAR_DELTS("Rear delts"),
    LATS("Lats"),
    UPPER_BACK("Upper back & traps"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    ABS("Abs"),
    LOWER_BACK("Lower back"),
}

/** Best-guess muscles from an exercise name, so an existing library doesn't need tagging by hand. */
object MuscleGuess {
    private data class Rule(val keywords: List<String>, val primary: Muscle, val secondary: List<Muscle> = emptyList())

    private fun rule(vararg keywords: String, primary: Muscle, secondary: List<Muscle> = emptyList()) =
        Rule(keywords.toList(), primary, secondary)

    // Order matters: more specific phrases first ("leg curl" before "curl", "row" before "chest").
    private val rules = listOf(
        rule("rear delt", "face pull", "reverse fly", "reverse pec", primary = Muscle.REAR_DELTS, secondary = listOf(Muscle.UPPER_BACK)),
        rule("upright row", primary = Muscle.SIDE_DELTS, secondary = listOf(Muscle.UPPER_BACK)),
        rule("lateral raise", "side raise", "y raise", primary = Muscle.SIDE_DELTS),
        rule("front raise", primary = Muscle.FRONT_DELTS),
        rule("leg curl", "hamstring curl", "nordic", primary = Muscle.HAMSTRINGS),
        rule("leg extension", primary = Muscle.QUADS),
        rule("back extension", "hyperextension", primary = Muscle.LOWER_BACK, secondary = listOf(Muscle.GLUTES, Muscle.HAMSTRINGS)),
        rule("wrist curl", "forearm", primary = Muscle.FOREARMS),
        rule("romanian", "rdl", "stiff leg", "good morning", primary = Muscle.HAMSTRINGS, secondary = listOf(Muscle.GLUTES, Muscle.LOWER_BACK)),
        rule("deadlift", primary = Muscle.HAMSTRINGS, secondary = listOf(Muscle.GLUTES, Muscle.LOWER_BACK, Muscle.UPPER_BACK)),
        rule("hip thrust", "glute", primary = Muscle.GLUTES, secondary = listOf(Muscle.HAMSTRINGS)),
        rule("calf", primary = Muscle.CALVES),
        rule("pulldown", "pull-up", "pullup", "pull up", "chin", "lat ", "pullover", primary = Muscle.LATS, secondary = listOf(Muscle.BICEPS, Muscle.UPPER_BACK)),
        rule("row", primary = Muscle.UPPER_BACK, secondary = listOf(Muscle.LATS, Muscle.BICEPS, Muscle.REAR_DELTS)),
        rule("shrug", primary = Muscle.UPPER_BACK),
        rule("tricep", "pushdown", "skull", "kickback", primary = Muscle.TRICEPS),
        rule("curl", primary = Muscle.BICEPS, secondary = listOf(Muscle.FOREARMS)),
        rule("overhead press", "shoulder press", "military", "ohp", "arnold", primary = Muscle.FRONT_DELTS, secondary = listOf(Muscle.SIDE_DELTS, Muscle.TRICEPS)),
        rule("incline", primary = Muscle.CHEST, secondary = listOf(Muscle.FRONT_DELTS, Muscle.TRICEPS)),
        rule("bench", "chest press", "push-up", "pushup", "push up", "dip", primary = Muscle.CHEST, secondary = listOf(Muscle.FRONT_DELTS, Muscle.TRICEPS)),
        rule("fly", "flye", "pec deck", "crossover", primary = Muscle.CHEST, secondary = listOf(Muscle.FRONT_DELTS)),
        rule("squat", "leg press", "lunge", "step-up", "step up", primary = Muscle.QUADS, secondary = listOf(Muscle.GLUTES)),
        rule("crunch", "plank", "leg raise", "sit-up", "situp", "ab wheel", "abs ", primary = Muscle.ABS),
    )

    // Keywords match at the start of a word, so "chin" (chin-up) doesn't match "machine".
    private val patterns = rules.associateWith { r -> r.keywords.map { Regex("\\b" + Regex.escape(it.trim()) + if (it.endsWith(" ")) "\\b" else "") } }

    fun guess(name: String): Pair<Muscle, List<Muscle>>? {
        val n = name.lowercase()
        val r = rules.firstOrNull { rule -> patterns.getValue(rule).any { it.containsMatchIn(n) } } ?: return null
        return r.primary to r.secondary
    }

    /** Fills in muscles for exercises that have none yet; leaves tagged ones alone. */
    fun fillMissing(ex: Exercise): Exercise {
        if (ex.primaryMuscle != null) return ex
        val (p, s) = guess(ex.name) ?: return ex
        return ex.copy(primaryMuscle = p, secondaryMuscles = s)
    }
}
