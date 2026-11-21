package com.justlift

import com.justlift.Progression.DAY_MS

/**
 * Weekly sets per muscle and how that lines up with strength progress.
 *
 * Counting is fractional, as in the volume research: a set counts 1 for the exercise's primary muscle
 * and 0.5 for each secondary muscle. The 10–20 weekly sets band is a common general guideline for
 * muscle growth, not a personal prescription.
 */
object Volume {
    const val LOW_BELOW = 10.0
    const val HIGH_ABOVE = 20.0
    const val SECONDARY_WEIGHT = 0.5
    const val WEEK_MS = 7 * DAY_MS

    /** Weeks averaged, and the span strength progress is measured over, for insights. */
    const val TREND_WEEKS = 4

    enum class Level(val label: String, val symbol: String) { LOW("Low", "▼"), GOOD("Good", "✓"), HIGH("High", "▲") }

    fun level(sets: Double): Level = when {
        sets < LOW_BELOW -> Level.LOW
        sets > HIGH_ABOVE -> Level.HIGH
        else -> Level.GOOD
    }

    data class Week(val sets: Map<Muscle, Double>, val untaggedSets: Int, val deload: Boolean)

    /** Sets in the 7 days ending at [end]. */
    fun week(data: AppData, end: Long): Week {
        val start = end - WEEK_MS
        val sessions = data.sessions.filter { it.startedAt in start until end }
        val totals = mutableMapOf<Muscle, Double>()
        var untagged = 0
        sessions.flatMap { it.entries }.filter { !it.skipped }.forEach { e ->
            val n = e.sets.size
            if (n == 0) return@forEach
            val ex = data.exercise(e.exerciseId)
            val primary = ex?.primaryMuscle
            if (primary == null) {
                untagged += n
                return@forEach
            }
            totals.merge(primary, n.toDouble(), Double::plus)
            ex.secondaryMuscles.filter { it != primary }.forEach { totals.merge(it, n * SECONDARY_WEIGHT, Double::plus) }
        }
        return Week(totals, untagged, sessions.any { it.deload })
    }

    enum class Trend { PROGRESSING, FLAT, NOT_ENOUGH_DATA }

    data class Insight(val muscle: Muscle, val avgSets: Double, val trend: Trend, val changePct: Double?, val message: String)

    /**
     * Strength change for a muscle: across exercises whose primary muscle it is, compare the latest session
     * with the earliest one roughly [TREND_WEEKS] weeks back (average estimated max per set), then average.
     */
    fun strengthChangePct(data: AppData, muscle: Muscle, now: Long): Double? {
        val windowStart = now - (TREND_WEEKS + 2) * WEEK_MS
        val changes = data.exercises.filter { it.primaryMuscle == muscle }.mapNotNull { ex ->
            // Machine lifts only compare within the current gym; a new stack isn't a strength change.
            val hist = Progression.historyFor(data, ex, null).filter { it.time >= windowStart }
            val latest = hist.lastOrNull() ?: return@mapNotNull null
            val earliest = hist.firstOrNull { latest.time - it.time >= (TREND_WEEKS - 1) * WEEK_MS } ?: return@mapNotNull null
            (Deload.score(latest) / Deload.score(earliest) - 1) * 100
        }
        return if (changes.isEmpty()) null else changes.average()
    }

    fun insight(data: AppData, muscle: Muscle, now: Long): Insight {
        val avg = (0 until TREND_WEEKS).map { week(data, now - it * WEEK_MS).sets[muscle] ?: 0.0 }.average()
        val change = strengthChangePct(data, muscle, now)
        val trend = when {
            change == null -> Trend.NOT_ENOUGH_DATA
            change > 0.5 -> Trend.PROGRESSING
            else -> Trend.FLAT
        }
        val avgText = "%.1f".format(avg)
        val message = when {
            trend == Trend.NOT_ENOUGH_DATA -> "Needs about $TREND_WEEKS weeks of history to judge progress."
            trend == Trend.PROGRESSING -> "Progressing (+%.1f%% over ~$TREND_WEEKS weeks) on $avgText sets/week.".format(change)
            level(avg) == Level.HIGH ->
                "No strength gain over ~$TREND_WEEKS weeks despite $avgText sets/week. That much volume may be more than you're recovering from."
            level(avg) == Level.LOW ->
                "No strength gain over ~$TREND_WEEKS weeks on only $avgText sets/week. More sets may help."
            else -> "No strength gain over ~$TREND_WEEKS weeks at $avgText sets/week. Check sleep, rest times and effort before changing volume."
        }
        return Insight(muscle, avg, trend, change, message)
    }

    /** Muscles worth showing: anything trained in the window or targeted by the current split. */
    fun relevantMuscles(data: AppData, week: Week): List<Muscle> {
        val inSplit = data.currentSplit?.days.orEmpty().flatMap { it.slots }
            .mapNotNull { data.exercise(it.exerciseId)?.primaryMuscle }
        return Muscle.entries.filter { it in week.sets || it in inSplit }
    }
}
