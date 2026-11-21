package com.justlift

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round

/**
 * Decides what weight and reps to aim for next time an exercise comes up.
 *
 * Strength is compared across exercises and over time with an estimated 1-rep max
 * (Epley, counting reps in reserve as reps you could have done): e1RM = w * (1 + (reps + rir) / 30).
 */
object Progression {
    const val DAY_MS = 24L * 60 * 60 * 1000

    /** Beyond this many days since last doing an exercise, its own history is considered stale. */
    const val STALE_DAYS = 21

    /** Two exercises done within this many days of each other are treated as "same strength level". */
    const val PAIR_WINDOW_DAYS = 14

    /** RIR assumed when converting an estimated max back into a working weight. */
    const val TARGET_RIR = 2

    /** Largest weight increase (as a multiplier) after a set overshoots the rep range. */
    const val MAX_OVERSHOOT_JUMP = 1.10

    /** Linear: this many failed sessions in a row at one weight triggers a 10% reset. */
    const val LINEAR_STALL_SESSIONS = 3

    data class Performance(
        val exerciseId: String,
        val time: Long,
        val plannedSets: Int,
        val sets: List<SetLog>,
        val slotId: String? = null,
        val gymId: String = DEFAULT_GYM_ID,
    ) {
        val topWeight: Double get() = sets.maxOf { it.weight }
        val workSets: List<SetLog> get() = sets.filter { it.weight == topWeight }
        val bestE1rm: Double get() = sets.maxOf { e1rm(it) }
    }

    fun e1rm(set: SetLog): Double = set.weight * (1 + (set.reps + (set.rir ?: 0)) / 30.0)

    fun weightFor(e1rm: Double, reps: Int, rir: Int = TARGET_RIR): Double = e1rm / (1 + (reps + rir) / 30.0)

    fun roundTo(weight: Double, increment: Double): Double =
        if (increment <= 0) weight else round(weight / increment) * increment

    /** Round down to an available weight, but never to zero. */
    fun floorTo(weight: Double, increment: Double): Double =
        if (increment <= 0) weight else max(increment, floor(weight / increment + 1e-9) * increment)

    fun history(data: AppData, exerciseId: String): List<Performance> =
        data.sessions.filter { !it.deload }.flatMap { s ->
            s.entries
                .filter { it.exerciseId == exerciseId && !it.skipped && it.sets.isNotEmpty() }
                .map { Performance(exerciseId, it.sets.first().timestamp, it.plannedSets, it.sets, it.slotId, s.gym) }
        }.sortedBy { it.time }

    fun startReps(ex: Exercise): Int =
        if (ex.progression == ProgressionType.LINEAR) ex.linearReps else ex.minReps

    /**
     * History that drives this exercise's targets in [slotId] at [gymId]:
     * - machine/cable exercises only count sessions at that gym (weights don't carry between gyms);
     * - exercises with separate per-day targets use just that day's slot, falling back to all days
     *   until the slot has history of its own.
     */
    fun historyFor(data: AppData, ex: Exercise, slotId: String?, gymId: String = data.currentGym.id): List<Performance> {
        var hist = history(data, ex.id)
        if (ex.equipmentVaries) hist = hist.filter { it.gymId == gymId }
        if (!ex.separateTargetsPerDay || slotId == null) return hist
        return hist.filter { it.slotId == slotId }.ifEmpty { hist }
    }

    fun target(
        data: AppData,
        ex: Exercise,
        slotId: String? = null,
        gymId: String = data.currentGym.id,
        now: Long = System.currentTimeMillis(),
    ): Target {
        val hist = historyFor(data, ex, slotId, gymId)
        if (hist.isEmpty() && ex.equipmentVaries) newGymTarget(data, ex, slotId, now)?.let { return it }
        val last = hist.lastOrNull()
        if (last != null && daysBetween(last.time, now) < STALE_DAYS) {
            return when (ex.progression) {
                ProgressionType.DOUBLE_RIR -> doubleProgression(ex, hist)
                ProgressionType.LINEAR -> linearProgression(ex, hist)
            }
        }
        estimateFromRelated(data, ex, hist, now)?.let { return it }
        if (last != null) return decayedFromOwn(ex, last, now)
        val reps = startReps(ex)
        if (ex.startingWeight != null) {
            return Target(ex.startingWeight, reps, "First time: using your starting weight")
        }
        return Target(null, reps, "First time: pick a weight you could do for $reps reps with ~2 left in the tank")
    }

    private fun doubleProgression(ex: Exercise, hist: List<Performance>): Target {
        val last = hist.last()
        val w = last.topWeight
        val work = last.workSets
        val reps = work.map { it.reps }
        val rirs = work.mapNotNull { it.rir }
        val didAllSets = work.size >= last.plannedSets

        // A set past the top of the range means the weight is too light: size the jump from the strength
        // that set showed, aiming for the bottom of the range with ~2 reps left.
        val overshoot = work.filter { it.reps > ex.maxReps }.maxByOrNull { e1rm(it) }
        if (overshoot != null) {
            val estimated = floorTo(weightFor(e1rm(overshoot), ex.minReps), ex.increment)
            // At least one step; at most ~10%, since estimates from very high-rep sets are rough.
            val ceiling = maxOf(w + ex.increment, floorTo(w * MAX_OVERSHOOT_JUMP, ex.increment))
            val next = estimated.coerceIn(w + ex.increment, ceiling)
            return Target(
                next, ex.minReps,
                "Got ${overshoot.reps} reps on a set, past your ${ex.maxReps}-rep top: weight's too light, " +
                    "+${fmt(next - w)} lb, back to ${ex.minReps} reps",
            )
        }

        if (didAllSets && reps.all { it >= ex.maxReps }) {
            val easy = rirs.isNotEmpty() && rirs.last() >= 3
            val jump = if (easy) 2 * ex.increment else ex.increment
            return Target(
                roundTo(w + jump, ex.increment), ex.minReps,
                "Hit ${ex.maxReps}+ on every set" + (if (easy) " with reps to spare" else "") +
                    ": +${fmt(jump)} lb, back to ${ex.minReps} reps",
            )
        }

        val plan = buildReps(work, ex.maxReps)
        val last3 = reps.joinToString("/")

        // Only the first set says whether the weight is too heavy; later sets dropping off is fatigue,
        // handled below by building reps at the same weight.
        if (reps.first() < ex.minReps) {
            val prev = hist.getOrNull(hist.size - 2)
            val missedTwice = prev != null && prev.topWeight == w && prev.workSets.first().reps < ex.minReps
            if (missedTwice && w - ex.increment > 0) {
                return Target(
                    roundTo(w - ex.increment, ex.increment), ex.minReps,
                    "Below ${ex.minReps} reps two sessions running: dropping ${fmt(ex.increment)} lb",
                )
            }
            return Target(
                w, plan.first(),
                "Last time $last3, first set under ${ex.minReps}: same weight, building toward ${ex.minReps}", plan,
            )
        }

        val why = when {
            plan == reps -> "repeat it and own it"
            reps.distinct().size == 1 -> "every set matched, so +1 rep on each"
            else -> "bring the next set up" + if (work.any { (it.rir ?: 0) >= 2 }) ", +1 where you had 2+ reps left" else ""
        }
        return Target(w, plan.first(), "Last time $last3: $why", plan)
    }

    /**
     * Next session's per-set reps at the same weight, climbing a ladder:
     * - Every set matched (12/12/12): all go up together (13/13/13).
     * - Sets uneven: the first set below your best set gets +1, one set at a time, so a missed 13/13/13
     *   that came out 13/12/12 is next aimed at 13/13/12, then 13/13/13.
     * - On top of that, each set's own effort: 2–3 reps left gives +1 and 4+ gives +2 (no RIR logged: +1),
     *   so the first set isn't held back while later ones catch up (8/8/5 with 2 left on the 8s -> 9/9/6).
     * - No set targets more reps than the set before it, and nothing goes past the top of the range.
     */
    fun buildReps(last: List<SetLog>, maxReps: Int): List<Int> {
        val allEqual = last.all { it.reps == last.first().reps }
        val top = last.maxOf { it.reps }
        val nextToClimb = if (allEqual) -1 else last.indexOfFirst { it.reps < top }
        val plan = mutableListOf<Int>()
        last.forEachIndexed { i, set ->
            val byEffort = when (val rir = set.rir) {
                null -> 1
                in 0..1 -> 0
                in 2..3 -> 1
                else -> 2
            }
            val climbs = allEqual || i == nextToClimb
            var next = set.reps + if (climbs) maxOf(1, byEffort) else byEffort
            if (i > 0) next = minOf(next, plan[i - 1])
            plan += minOf(maxReps, next)
        }
        return plan
    }

    /**
     * Rep targets during a workout: when the latest set beats or misses its planned reps, the
     * remaining sets shift by the same amount. Planned 10/10/9 and 8 on set 1 gives 10/8/7.
     */
    fun livePlan(target: Target, plannedSets: Int, logged: List<SetLog>): List<Int> {
        val plan = target.planFor(maxOf(plannedSets, logged.size + 1))
        val i = logged.lastIndex
        if (i < 0) return plan
        val shift = logged[i].reps - plan[i]
        return plan.mapIndexed { j, r -> if (j <= i) r else maxOf(1, r + shift) }
    }

    private fun linearProgression(ex: Exercise, hist: List<Performance>): Target {
        val last = hist.last()
        val w = last.topWeight
        fun succeeded(p: Performance) = p.workSets.size >= p.plannedSets && p.workSets.all { it.reps >= ex.linearReps }

        if (succeeded(last)) {
            return Target(
                roundTo(w + ex.increment, ex.increment), ex.linearReps,
                "Got all sets of ${ex.linearReps} last time: +${fmt(ex.increment)} lb",
            )
        }
        val failsAtWeight = hist.reversed().takeWhile { it.topWeight == w && !succeeded(it) }.size
        if (failsAtWeight >= LINEAR_STALL_SESSIONS) {
            return Target(
                floorTo(w * 0.9, ex.increment), ex.linearReps,
                "Stalled at ${fmt(w)} lb for $failsAtWeight sessions: resetting ~10% to build back up",
            )
        }
        return Target(w, ex.linearReps, "Missed some reps last time: same weight, get all sets of ${ex.linearReps}")
    }

    /**
     * First time on this machine at a new gym: the numbers on a different stack mean nothing, so give the
     * reps you'd be aiming for and describe the effort from your last session elsewhere instead of a weight.
     */
    private fun newGymTarget(data: AppData, ex: Exercise, slotId: String?, now: Long): Target? {
        val elsewhere = history(data, ex.id).lastOrNull() ?: return null
        val asThere = target(data, ex, slotId, elsewhere.gymId, now)
        val best = elsewhere.sets.maxBy { e1rm(it) }
        val reps = asThere.planFor(maxOf(1, asThere.setReps.size)).first()
        return Target(
            null, reps,
            "New gym: this equipment won't match your old one. Find a weight you can do for $reps reps with ~2 left in the tank " +
                "(at ${data.gymName(elsewhere.gymId)} that was ${fmt(best.weight)} lb × ${best.reps}).",
            asThere.setReps,
        )
    }

    /** Fraction to ease off after time away from an exercise. */
    fun detrainingFactor(daysOff: Long): Double = when {
        daysOff < STALE_DAYS -> 1.0
        daysOff < 56 -> 0.95
        else -> 0.90
    }

    private fun decayedFromOwn(ex: Exercise, last: Performance, now: Long): Target {
        val days = daysBetween(last.time, now)
        val factor = detrainingFactor(days)
        val reps = startReps(ex)
        val w = floorTo(weightFor(last.bestE1rm * factor, reps), ex.increment)
        return Target(w, reps, "Haven't done this in ${days / 7} weeks: easing back in (~${pct(factor)} below where you were)")
    }

    /**
     * Exercises considered "the same movement" for strength transfer: alternates in either
     * direction, plus anything that has replaced (or been replaced by) this exercise in a workout.
     */
    fun relatedIds(data: AppData, ex: Exercise): Set<String> {
        val ids = ex.alternateIds.toMutableSet()
        data.exercises.filter { ex.id in it.alternateIds }.forEach { ids += it.id }
        data.sessions.flatMap { it.entries }.forEach { e ->
            if (e.replacedExerciseId == ex.id) ids += e.exerciseId
            if (e.exerciseId == ex.id && e.replacedExerciseId != null) ids += e.replacedExerciseId
        }
        ids -= ex.id
        return ids
    }

    /**
     * If this exercise and a related one were both done around the same time, their strength ratio
     * is assumed to hold. When the related one has been trained more recently, project this
     * exercise forward from it, then ease off for the time spent away from this exercise.
     */
    fun estimateFromRelated(data: AppData, ex: Exercise, hist: List<Performance>, now: Long): Target? {
        if (hist.isEmpty()) return null
        val lastOwn = hist.last()
        val reps = startReps(ex)

        val candidates = relatedIds(data, ex).mapNotNull { rid ->
            val other = data.exercise(rid) ?: return@mapNotNull null
            val rHist = historyFor(data, other, null)
            val rLatest = rHist.lastOrNull() ?: return@mapNotNull null
            if (rLatest.time <= lastOwn.time) return@mapNotNull null
            // Most recent moment both were trained close together.
            val pair = hist.reversed().firstNotNullOfOrNull { y ->
                rHist.filter { abs(daysBetween(it.time, y.time)) <= PAIR_WINDOW_DAYS }
                    .minByOrNull { abs(it.time - y.time) }
                    ?.let { y to it }
            } ?: return@mapNotNull null
            Candidate(other, pair.first, pair.second, rLatest)
        }
        val best = candidates.maxByOrNull { it.rLatest.time } ?: return null

        val ratio = best.yThen.bestE1rm / best.rThen.bestE1rm
        val days = daysBetween(lastOwn.time, now)
        val factor = detrainingFactor(days)
        val est = ratio * best.rLatest.bestE1rm * factor
        val w = floorTo(weightFor(est, reps), ex.increment)
        val ease = if (factor < 1.0) ", eased ~${pct(factor)} for ${days / 7} weeks off" else ""
        return Target(
            w, reps,
            "Estimated from ${best.other.name}: you did ${desc(best.rThen)} there when you did ${desc(best.yThen)} here; " +
                "now ${desc(best.rLatest)}$ease",
        )
    }

    private data class Candidate(val other: Exercise, val yThen: Performance, val rThen: Performance, val rLatest: Performance)

    private fun desc(p: Performance): String {
        val s = p.sets.maxBy { e1rm(it) }
        return "${fmt(s.weight)}×${s.reps}"
    }

    private fun pct(factor: Double) = "${round((1 - factor) * 100).toInt()}%"

    fun daysBetween(from: Long, to: Long): Long = (to - from) / DAY_MS
}

fun fmt(w: Double): String = if (w % 1.0 == 0.0) w.toLong().toString() else "%.1f".format(w)
