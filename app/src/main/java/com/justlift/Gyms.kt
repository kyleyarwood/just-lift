package com.justlift

/** Guesses which exercises run on gym-specific equipment, to pre-tick the list when adding a gym. */
object EquipmentGuess {
    private val keywords = listOf(
        "machine", "cable", "pulldown", "leg press", "hack squat", "leg curl", "leg extension", "pec deck",
        "pushdown", "face pull", "smith", "assisted", "calf raise", "seated row", "crossover", "hip abduct", "hip adduct",
    )

    fun varies(name: String): Boolean = keywords.any { Regex("\\b" + Regex.escape(it)).containsMatchIn(name.lowercase()) }
}
