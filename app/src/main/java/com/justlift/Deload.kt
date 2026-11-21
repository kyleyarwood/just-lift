package com.justlift

import com.justlift.Progression.DAY_MS
import com.justlift.Progression.daysBetween

/**
 * Deload weeks: scheduled every N weeks per split, or pulled earlier when a core lift
 * has made no progress over two weeks.
 *
 * A deload lasts [LENGTH_DAYS] from its first completed workout and covers every workout in that
 * window: half the sets, ~90% of the weight, bottom of the rep range, 3+ reps in reserve.
 * Deload sessions are excluded from progression history, so training resumes where it left off.
 */
object Deload {
    const val LENGTH_DAYS = 7
    const val WEEK_MS = 7 * DAY_MS

    /** "Two weeks ago", with a day of slack for schedules that drift. */
    const val STALL_WINDOW_DAYS = 13

    /** A core lift only counts toward a stall if it has been trained this recently. */
    const val RECENT_DAYS = 10

    const val LOAD_FACTOR = 0.9

    data class Stall(val exercise: Exercise, val before: Progression.Performance, val now: Progression.Performance)

    sealed interface Status {
        /** Normal training. [week] is 1-based within the current block; [every] is the schedule, if any. */
        data class Training(val week: Int, val every: Int?) : Status

        data class Due(val scheduled: Boolean, val stalls: List<Stall>) : Status {
            val reason: String
                get() = if (stalls.isNotEmpty()) {
                    stalls.joinToString(", ") { it.exercise.name } +
                        (if (stalls.size == 1) " hasn't" else " haven't") + " improved in 2 weeks"
                } else {
                    "Scheduled deload week"
                }
        }

        data class Active(val endsAt: Long) : Status
    }

    fun deloadEndsAt(split: Split): Long? = split.deloadStartedAt?.plus(LENGTH_DAYS * DAY_MS)

    /** When the current training block began: after the last deload/skip, else the split's first workout. */
    fun blockStart(data: AppData, split: Split): Long? =
        listOfNotNull(deloadEndsAt(split), split.blockStartedAt).maxOrNull()
            ?: data.sessions.filter { it.splitId == split.id && !it.deload }.minOfOrNull { it.startedAt }

    fun status(data: AppData, split: Split, now: Long = System.currentTimeMillis()): Status {
        deloadEndsAt(split)?.let { if (now < it) return Status.Active(it) }
        val start = blockStart(data, split) ?: return Status.Training(1, split.deloadEveryWeeks)
        val week = ((now - start) / WEEK_MS).toInt() + 1
        val every = split.deloadEveryWeeks?.takeIf { it >= 2 }
        val stalls = stalledCoreLifts(data, split, start, now)
        val scheduled = every != null && week >= every
        if (scheduled || stalls.isNotEmpty()) return Status.Due(scheduled, stalls)
        return Status.Training(week, every)
    }

    fun coreSlots(split: Split): List<Slot> = split.days.flatMap { it.slots }.filter { it.core }

    /**
     * Core lifts with no progress over two weeks. Exercises with separate per-day targets are judged per day,
     * since their days aren't comparable; shared ones are judged once across all days.
     */
    fun stalledCoreLifts(data: AppData, split: Split, since: Long, now: Long): List<Stall> =
        coreSlots(split)
            .mapNotNull { slot -> data.exercise(slot.exerciseId)?.let { it to slot } }
            .distinctBy { (ex, slot) -> if (ex.separateTargetsPerDay) slot.id else ex.id }
            .mapNotNull { (ex, slot) ->
                val hist = Progression.historyFor(data, ex, slot.id).filter { it.time >= since }
                val latest = hist.lastOrNull() ?: return@mapNotNull null
                if (daysBetween(latest.time, now) > RECENT_DAYS) return@mapNotNull null
                val before = hist.lastOrNull { daysBetween(it.time, latest.time) >= STALL_WINDOW_DAYS } ?: return@mapNotNull null
                if (score(latest) <= score(before)) Stall(ex, before, latest) else null
            }

    /**
     * Average estimated max across every set, so it rewards reps added on later sets
     * (8/6/5 -> 8/7/6) and compares fairly across weight changes.
     */
    fun score(p: Progression.Performance): Double = p.sets.map { Progression.e1rm(it) }.average()

    /**
     * Reject a deload, whether it's due, underway, or the current workout is one: start a fresh training
     * block now, and turn an in-progress deload workout back into a normal one (logged sets are kept).
     */
    fun cancel(data: AppData, splitId: String, now: Long = System.currentTimeMillis()): AppData {
        val splits = data.splits.map { if (it.id == splitId) it.copy(deloadStartedAt = null, blockStartedAt = now) else it }
        val updated = data.copy(splits = splits)
        val s = updated.activeSession?.takeIf { it.deload && it.splitId == splitId } ?: return updated
        val slots = updated.split(splitId)?.days.orEmpty().flatMap { it.slots }.associateBy { it.id }
        val entries = s.entries.map { e ->
            val ex = updated.exercise(e.exerciseId) ?: return@map e
            val slotSets = slots[e.slotId]?.sets
            // Only restore the set count for entries still at their deload size (swaps may have split them).
            val sets = if (slotSets != null && e.plannedSets == deloadSets(slotSets)) slotSets else e.plannedSets
            e.copy(plannedSets = maxOf(sets, e.sets.size), target = Planner.targetFor(updated, ex, e.slotId, deload = false, gymId = s.gym, now = now))
        }
        return updated.copy(activeSession = s.copy(deload = false, entries = entries))
    }

    fun deloadSets(planned: Int): Int = maxOf(1, (planned + 1) / 2)

    fun deloadTarget(ex: Exercise, normal: Target): Target = Target(
        weight = normal.weight?.let { Progression.floorTo(it * LOAD_FACTOR, ex.increment) },
        reps = Progression.startReps(ex),
        note = "Deload: ~90% weight, half the sets. Stop with 3+ reps left; this week is for recovery.",
    )
}
