package com.justlift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeloadTest {
    private val day = Progression.DAY_MS
    private val week = 7 * day
    private val t0 = 1_000L * day

    private val bench = Exercise(name = "Barbell Bench Press", minReps = 5, maxReps = 8, increment = 5.0)
    private val curl = Exercise(name = "Curl", minReps = 8, maxReps = 12)

    private fun split(core: Boolean = true, every: Int? = null) = Split(
        id = "split",
        name = "Push",
        days = listOf(SplitDay(name = "Push", slots = listOf(Slot(exerciseId = bench.id, core = core), Slot(exerciseId = curl.id)))),
        deloadEveryWeeks = every,
    )

    private fun benchSession(at: Long, vararg reps: Int, weight: Double = 135.0, deload: Boolean = false) = Session(
        splitId = "split", dayIndex = 0, dayName = "Push", startedAt = at, endedAt = at, deload = deload,
        entries = listOf(ExerciseEntry("slot", bench.id, null, reps.size, Target(null, 0, ""), reps.map { SetLog(weight, it, 2, at) })),
    )

    private fun data(split: Split, vararg sessions: Session) =
        AppData(exercises = listOf(bench, curl), splits = listOf(split), currentSplitId = split.id, sessions = sessions.toList())

    @Test fun stalledCoreLiftTriggersEarlyDeload() {
        // The example from the requirements.
        val sp = split()
        val d = data(sp, benchSession(t0, 8, 6, 5), benchSession(t0 + week, 8, 5, 5), benchSession(t0 + 2 * week, 8, 6, 5))
        val status = Deload.status(d, sp, t0 + 3 * week - day)
        assertTrue(status is Deload.Status.Due)
        status as Deload.Status.Due
        assertEquals(listOf(bench.id), status.stalls.map { it.exercise.id })
        assertTrue(status.reason.contains("hasn't improved"))
    }

    @Test fun repsGainedOnLaterSetsCountsAsProgress() {
        val sp = split()
        val d = data(sp, benchSession(t0, 8, 6, 5), benchSession(t0 + week, 8, 6, 5), benchSession(t0 + 2 * week, 8, 7, 5))
        assertTrue(Deload.status(d, sp, t0 + 3 * week - day) is Deload.Status.Training)
    }

    @Test fun heavierWeightWithFewerRepsCanBeProgress() {
        val sp = split()
        val d = data(sp, benchSession(t0, 8, 8, 8), benchSession(t0 + 2 * week, 7, 7, 7, weight = 145.0))
        assertTrue(Deload.status(d, sp, t0 + 2 * week + day) is Deload.Status.Training)
    }

    @Test fun nonCoreLiftsDontTriggerDeload() {
        val sp = split(core = false)
        val d = data(sp, benchSession(t0, 8, 6, 5), benchSession(t0 + 2 * week, 8, 6, 5))
        assertTrue(Deload.status(d, sp, t0 + 2 * week + day) is Deload.Status.Training)
    }

    @Test fun needsTwoWeeksOfDataBeforeCallingAStall() {
        val sp = split()
        val d = data(sp, benchSession(t0, 8, 6, 5), benchSession(t0 + week, 8, 6, 5))
        assertTrue(Deload.status(d, sp, t0 + week + day) is Deload.Status.Training)
    }

    @Test fun scheduledDeloadFallsInWeekN() {
        val sp = split(core = false, every = 4)
        val d = data(sp, benchSession(t0, 5, 5, 5))
        assertEquals(Deload.Status.Training(3, 4), Deload.status(d, sp, t0 + 2 * week + day))
        val due = Deload.status(d, sp, t0 + 3 * week + day)
        assertTrue(due is Deload.Status.Due && due.scheduled)
    }

    @Test fun deloadWeekIsActiveThenBlockRestarts() {
        val start = t0 + 4 * week
        val sp = split(every = 4).copy(deloadStartedAt = start)
        val d = data(sp, benchSession(t0, 8, 6, 5), benchSession(t0 + 2 * week, 8, 6, 5))
        assertEquals(Deload.Status.Active(start + week), Deload.status(d, sp, start + 3 * day))
        // After the deload: week 1 of a new block, and the old stall no longer counts.
        assertEquals(Deload.Status.Training(1, 4), Deload.status(d, sp, start + week + day))
    }

    @Test fun skippingRestartsTheBlock() {
        val skipAt = t0 + 2 * week + day
        val sp = split(every = 4).copy(blockStartedAt = skipAt)
        val d = data(sp, benchSession(t0, 8, 6, 5), benchSession(t0 + 2 * week, 8, 6, 5))
        assertEquals(Deload.Status.Training(1, 4), Deload.status(d, sp, skipAt + day))
    }

    @Test fun deloadSessionsDontAffectProgressionOrStalls() {
        val sp = split()
        val d = data(sp, benchSession(t0, 8, 8, 8), benchSession(t0 + week, 5, 5, weight = 120.0, deload = true))
        val target = Progression.target(d, bench, now = t0 + week + day)
        assertEquals(140.0, target.weight) // progressed from the real session, not the deload
    }

    @Test fun deloadTargetHalvesSetsAndDropsWeight() {
        assertEquals(2, Deload.deloadSets(3))
        assertEquals(2, Deload.deloadSets(4))
        assertEquals(1, Deload.deloadSets(1))
        val t = Deload.deloadTarget(bench, Target(185.0, 7, ""))
        assertEquals(165.0, t.weight) // 166.5 floored to 5s
        assertEquals(5, t.reps)
    }

    @Test fun separatePerDayCoreLiftIsJudgedPerDay() {
        // Heavier 2-set day alternating with a lighter 3-set day: shared comparison would look like a stall
        // or progress depending on which day landed two weeks apart; per-day, each day is compared to itself.
        val ohp = Exercise(id = "ohp", name = "Overhead Press", minReps = 6, maxReps = 10, separateTargetsPerDay = true)
        val sp = Split(
            id = "split", name = "UL",
            days = listOf(
                SplitDay(name = "Upper", slots = listOf(Slot(id = "upper", exerciseId = ohp.id, core = true))),
                SplitDay(name = "Push", slots = listOf(Slot(id = "push", exerciseId = ohp.id, core = true))),
            ),
        )
        fun s(at: Long, slot: String, w: Double, vararg reps: Int) = Session(
            splitId = "split", dayIndex = 0, dayName = slot, startedAt = at,
            entries = listOf(ExerciseEntry(slot, ohp.id, null, reps.size, Target(null, 0, ""), reps.map { SetLog(w, it, 2, at) })),
        )
        val d = AppData(
            exercises = listOf(ohp), splits = listOf(sp), currentSplitId = sp.id,
            sessions = listOf(
                s(t0, "upper", 95.0, 8, 8), s(t0 + 2 * day, "push", 75.0, 8, 7, 6),
                s(t0 + 14 * day, "upper", 95.0, 9, 9), s(t0 + 16 * day, "push", 75.0, 8, 7, 6),
            ),
        )
        val stalls = Deload.stalledCoreLifts(d, sp, t0, t0 + 17 * day)
        assertEquals(1, stalls.size) // only the Push-day slot stalled; Upper progressed
        assertEquals(75.0, stalls.single().now.topWeight, 0.0)
    }

    @Test fun cancellingAnActiveDeloadStartsAFreshBlock() {
        val start = t0 + 4 * week
        val sp = split(every = 4).copy(deloadStartedAt = start)
        val d = data(sp, benchSession(t0, 8, 6, 5))
        val cancelled = Deload.cancel(d, sp.id, start + 2 * day)
        assertEquals(Deload.Status.Training(1, 4), Deload.status(cancelled, cancelled.splits.single(), start + 3 * day))
    }

    @Test fun cancellingTurnsAnInProgressDeloadWorkoutBackToNormal() {
        val sp = split(every = 4)
        val d = data(sp, benchSession(t0, 8, 8, 8))
        val deloadWorkout = Planner.planDay(d.copy(splits = listOf(sp.copy(deloadStartedAt = t0 + week))), sp.copy(deloadStartedAt = t0 + week), 0, now = t0 + week + day)!!
        assertTrue(deloadWorkout.deload)
        // One set already logged during the deload.
        val logged = deloadWorkout.copy(entries = deloadWorkout.entries.mapIndexed { i, e -> if (i == 0) e.copy(sets = listOf(SetLog(120.0, 5))) else e })
        val cancelled = Deload.cancel(d.copy(activeSession = logged), sp.id, t0 + week + day)

        val s = cancelled.activeSession!!
        assertEquals(false, s.deload)
        val benchEntry = s.entries.first()
        assertEquals(3, benchEntry.plannedSets) // back from 2 deload sets
        assertEquals(1, benchEntry.sets.size) // logged set kept
        assertEquals(140.0, benchEntry.target.weight) // normal progression target, not ~90%
    }
}
