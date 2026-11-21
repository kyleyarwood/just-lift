package com.justlift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionTest {
    private val day = Progression.DAY_MS
    private val now = 1_000L * day

    private fun sets(weight: Double, vararg reps: Int, rir: Int? = 2, at: Long) =
        reps.map { SetLog(weight, it, rir, at) }

    private fun session(at: Long, vararg entries: ExerciseEntry) =
        Session(splitId = "s", dayIndex = 0, dayName = "d", startedAt = at, endedAt = at, entries = entries.toList())

    private fun entry(ex: Exercise, sets: List<SetLog>, planned: Int = 3, replaced: String? = null) =
        ExerciseEntry("slot", ex.id, replaced, planned, Target(null, 0, ""), sets)

    private val bench = Exercise(name = "Bench", progression = ProgressionType.DOUBLE_RIR, minReps = 8, maxReps = 12, increment = 5.0)
    private val squat = Exercise(name = "Squat", progression = ProgressionType.LINEAR, linearReps = 5, increment = 5.0)

    @Test fun firstTimeWithoutStartingWeightAsksUser() {
        val t = Progression.target(AppData(exercises = listOf(bench)), bench, now = now)
        assertNull(t.weight)
        assertEquals(8, t.reps)
    }

    @Test fun firstTimeUsesStartingWeight() {
        val ex = bench.copy(startingWeight = 135.0)
        assertEquals(135.0, Progression.target(AppData(exercises = listOf(ex)), ex, now = now).weight)
    }

    @Test fun doubleAddsRepsWithinRange() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 10, 9, 8, at = now - 3 * day)))))
        val t = Progression.target(d, bench, now = now)
        assertEquals(135.0, t.weight)
        assertEquals(listOf(11, 10, 9), t.planFor(3)) // every set had 2 reps left: +1 each
    }

    @Test fun doubleAddsWeightAtTopOfRange() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 12, 12, 12, at = now - 3 * day)))))
        val t = Progression.target(d, bench, now = now)
        assertEquals(140.0, t.weight)
        assertEquals(8, t.reps)
    }

    @Test fun doubleJumpsTwiceWhenTopOfRangeWasEasy() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 12, 12, 12, rir = 4, at = now - 3 * day)))))
        assertEquals(145.0, Progression.target(d, bench, now = now).weight)
    }

    @Test fun doubleRequiresAllPlannedSetsBeforeAddingWeight() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 12, 12, at = now - 3 * day)))))
        assertEquals(135.0, Progression.target(d, bench, now = now).weight)
    }

    @Test fun doubleDropsAfterMissingBottomTwice() {
        val d = AppData(
            exercises = listOf(bench),
            sessions = listOf(
                session(now - 6 * day, entry(bench, sets(140.0, 7, 6, 6, at = now - 6 * day))),
                session(now - 3 * day, entry(bench, sets(140.0, 7, 7, 6, at = now - 3 * day))),
            ),
        )
        assertEquals(135.0, Progression.target(d, bench, now = now).weight)
    }

    @Test fun linearAddsWeightWhenAllRepsHit() {
        val d = AppData(exercises = listOf(squat), sessions = listOf(session(now - 2 * day, entry(squat, sets(225.0, 5, 5, 5, rir = null, at = now - 2 * day)))))
        val t = Progression.target(d, squat, now = now)
        assertEquals(230.0, t.weight)
        assertEquals(5, t.reps)
    }

    @Test fun linearHoldsThenResetsAfterThreeStalls() {
        val fail = { at: Long -> session(at, entry(squat, sets(225.0, 5, 5, 3, rir = null, at = at))) }
        val two = AppData(exercises = listOf(squat), sessions = listOf(fail(now - 4 * day), fail(now - 2 * day)))
        assertEquals(225.0, Progression.target(two, squat, now = now).weight)
        val three = two.copy(sessions = two.sessions + fail(now - day))
        assertEquals(200.0, Progression.target(three, squat, now = now).weight) // 202.5 floored to 5s
    }

    @Test fun staleExerciseEstimatedFromRelatedLift() {
        // The example from the requirements: X at 50 while Y at 25; X now 100, Y not done in a while.
        val y = Exercise(name = "Y", minReps = 8, maxReps = 12, increment = 5.0)
        val x = Exercise(name = "X", minReps = 8, maxReps = 12, increment = 5.0, alternateIds = listOf(y.id))
        val then = now - 60 * day
        val d = AppData(
            exercises = listOf(x, y),
            sessions = listOf(
                session(then, entry(x, sets(50.0, 8, 8, 8, at = then))),
                session(then + day, entry(y, sets(25.0, 8, 8, 8, at = then + day))),
                session(now - day, entry(x, sets(100.0, 8, 8, 8, at = now - day))),
            ),
        )
        val t = Progression.target(d, y, now = now)
        // Ratio 0.5 -> ~50 lb at the same reps/RIR, eased 10% for ~8 weeks off -> 45.
        assertEquals(45.0, t.weight!!, 0.01)
        assertTrue(t.note.contains("Estimated from X"))
    }

    @Test fun replacementHistoryLinksExercisesForEstimates() {
        val y = Exercise(name = "DB Bench", increment = 5.0)
        val then = now - 40 * day
        val d = AppData(
            exercises = listOf(bench, y),
            sessions = listOf(
                session(then, entry(bench, sets(135.0, 10, 10, 10, at = then))),
                session(then + 3 * day, entry(y, sets(50.0, 10, 10, 10, at = then + 3 * day), replaced = bench.id)),
                session(now - 2 * day, entry(bench, sets(165.0, 10, 10, 10, at = now - 2 * day))),
            ),
        )
        val t = Progression.target(d, y, now = now)
        // e1RM ratio 70/189 applied to 231 ≈ 85.6, eased 5% ≈ 81.3; at 8 reps @2 RIR ≈ 61 -> floored to 60.
        assertEquals(60.0, t.weight!!, 0.01)
    }

    @Test fun staleWithoutRelatedDecaysOwnHistory() {
        val then = now - 30 * day
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(then, entry(bench, sets(135.0, 10, 10, 10, at = then)))))
        val t = Progression.target(d, bench, now = now)
        // e1rm 135*(1+12/30)=189; *0.95=179.6; at 8 reps @2 RIR: 179.6/1.333=134.7 -> 130
        assertEquals(130.0, t.weight)
        assertEquals(8, t.reps)
    }

    @Test fun lateSetFatigueBuildsRepsInsteadOfDropping() {
        val legs = Exercise(name = "Leg Press", minReps = 12, maxReps = 15, increment = 10.0)
        val fade = { at: Long -> session(at, entry(legs, sets(270.0, 15, 13, 11, at = at))) }
        val d = AppData(exercises = listOf(legs), sessions = listOf(fade(now - 6 * day), fade(now - 3 * day)))
        val t = Progression.target(d, legs, now = now)
        assertEquals(270.0, t.weight)
        assertEquals(listOf(15, 14, 12), t.planFor(3))
    }

    private fun logs(vararg repsAndRir: Pair<Int, Int?>) = repsAndRir.map { (r, rir) -> SetLog(135.0, r, rir) }

    @Test fun fadingSetsTargetPerSet() {
        // From feedback: 8/8/5 should lead to 8/8/6, not 6/6/6 (sets 1-2 were hard, RIR 1).
        val ex = bench.copy(minReps = 6, maxReps = 10)
        val at = now - 3 * day
        val d = AppData(exercises = listOf(ex), sessions = listOf(session(at, entry(ex, sets(135.0, 8, 8, 5, rir = 1, at = at)))))
        val t = Progression.target(d, ex, now = now)
        assertEquals(135.0, t.weight)
        assertEquals(listOf(8, 8, 6), t.planFor(3))
    }

    @Test fun eachSetProgressesOnItsOwnEffort() {
        // Sets with 2+ reps left go up even while a later set is still fading.
        assertEquals(listOf(9, 9, 6), Progression.buildReps(logs(8 to 2, 8 to 2, 5 to 1), maxReps = 12))
        // Hard sets (0-1 RIR) still climb when every set matched.
        assertEquals(listOf(9, 9, 9), Progression.buildReps(logs(8 to 1, 8 to 0, 8 to 1), maxReps = 12))
        // Way too easy (4+): +2.
        assertEquals(listOf(10, 10, 10), Progression.buildReps(logs(8 to 4, 8 to 4, 8 to 4), maxReps = 12))
        // No RIR logged (older data): +1.
        assertEquals(listOf(9, 9), Progression.buildReps(logs(8 to null, 8 to null), maxReps = 12))
    }

    @Test fun fadingSetsCatchUpWithoutPassingTheSetBefore() {
        // One lagging set at a time: the first set below the best one climbs.
        assertEquals(listOf(8, 8, 5), Progression.buildReps(logs(8 to 1, 7 to 0, 5 to 0), maxReps = 12))
        // Easy fading set still can't jump past the set before it.
        assertEquals(listOf(10, 10, 8), Progression.buildReps(logs(10 to 1, 8 to 4, 6 to 4), maxReps = 12))
        // Capped at the top of the range.
        assertEquals(listOf(12, 12, 12), Progression.buildReps(logs(11 to 4, 11 to 4, 11 to 4), maxReps = 12))
    }

    @Test fun livePlanShiftsRemainingSetsAfterAMiss() {
        val t = Target(135.0, 10, "", listOf(10, 10, 9))
        assertEquals(listOf(10, 10, 9), Progression.livePlan(t, 3, emptyList()))
        // Target 10 on set 1, got 8: don't keep aiming for 10.
        val afterMiss = Progression.livePlan(t, 3, listOf(SetLog(135.0, 8)))
        assertEquals(listOf(10, 8, 7), afterMiss)
        // Hitting the adjusted target on set 2 keeps set 3 adjusted.
        assertEquals(listOf(10, 10, 7), Progression.livePlan(t, 3, listOf(SetLog(135.0, 8), SetLog(135.0, 8))))
    }

    @Test fun livePlanShiftsUpAfterBeatingTarget() {
        val t = Target(135.0, 8, "", listOf(8, 8, 6))
        assertEquals(listOf(8, 10, 8), Progression.livePlan(t, 3, listOf(SetLog(135.0, 10))))
    }

    @Test fun livePlanCoversExtraSetsAndOldTargets() {
        // Targets saved before per-set targets existed only have a single rep count.
        val old = Target(100.0, 8, "")
        assertEquals(listOf(8, 8, 8), old.planFor(3))
        // Logging past the planned sets still gives a target for the next one.
        val logged = List(3) { SetLog(100.0, 8) }
        assertEquals(4, Progression.livePlan(old, 3, logged).size)
    }

    private fun slotEntry(ex: Exercise, slot: String, weight: Double, vararg reps: Int, at: Long) =
        ExerciseEntry(slot, ex.id, null, reps.size, Target(null, 0, ""), reps.map { SetLog(weight, it, 2, at) })

    @Test fun sharedTargetsUseTheLatestSessionFromAnyDay() {
        val row = Exercise(name = "T-Bar Row", minReps = 8, maxReps = 12)
        val d = AppData(
            exercises = listOf(row),
            sessions = listOf(
                session(now - 4 * day, slotEntry(row, "upper", 120.0, 12, 12, at = now - 4 * day)),
                session(now - 2 * day, slotEntry(row, "pull", 95.0, 9, 8, 8, at = now - 2 * day)),
            ),
        )
        assertEquals(95.0, Progression.target(d, row, "upper", now = now).weight)
    }

    @Test fun separateTargetsPerDayProgressEachDayFromItsOwnHistory() {
        // From feedback: T-bar rows are heavier on the 2-set day (fresher) than the 3-set day after pull-ups.
        val row = Exercise(name = "T-Bar Row", minReps = 8, maxReps = 12, separateTargetsPerDay = true)
        val d = AppData(
            exercises = listOf(row),
            sessions = listOf(
                session(now - 4 * day, slotEntry(row, "upper", 120.0, 12, 12, at = now - 4 * day)),
                session(now - 2 * day, slotEntry(row, "pull", 95.0, 9, 8, 8, at = now - 2 * day)),
            ),
        )
        assertEquals(125.0, Progression.target(d, row, "upper", now = now).weight) // 12/12 on its own day: +5
        assertEquals(95.0, Progression.target(d, row, "pull", now = now).weight)
    }

    @Test fun separateTargetsFallBackToOtherDaysUntilADayHasHistory() {
        val row = Exercise(name = "T-Bar Row", minReps = 8, maxReps = 12, separateTargetsPerDay = true)
        val d = AppData(exercises = listOf(row), sessions = listOf(session(now - 2 * day, slotEntry(row, "pull", 95.0, 9, 8, 8, at = now - 2 * day))))
        assertEquals(95.0, Progression.target(d, row, "brand-new-slot", now = now).weight)
    }

    @Test fun setTargetsNeverIncreaseAcrossSets() {
        // From feedback: 12/12/17 produced 14/13/15. Later sets shouldn't target more than earlier ones.
        assertEquals(listOf(14, 13, 13), Progression.buildReps(logs(12 to 4, 12 to 2, 15 to 0), maxReps = 15))
        // Set 2 had 4+ left (+2) but can't pass set 1's target.
        assertEquals(listOf(9, 9), Progression.buildReps(logs(8 to 1, 8 to 4), maxReps = 12))
    }

    @Test fun overshootingTheRangeBumpsTheWeight() {
        // From feedback: leg curls 12/12/17 (range 10-15, last set to failure) -> weight is too light.
        val curl = Exercise(name = "Leg Curl", minReps = 10, maxReps = 15, increment = 5.0)
        val at = now - 3 * day
        val sets = listOf(SetLog(70.0, 12, 4, at), SetLog(70.0, 12, 2, at), SetLog(70.0, 17, 0, at))
        val d = AppData(exercises = listOf(curl), sessions = listOf(session(at, entry(curl, sets))))
        val t = Progression.target(d, curl, now = now)
        // 70 x 17 @0 -> e1RM ~109.7; for 10 reps @2 that's ~78 -> 75 (+1 step).
        assertEquals(75.0, t.weight)
        assertEquals(listOf(10, 10, 10), t.planFor(3))
        assertTrue(t.note.contains("too light"))
    }

    @Test fun overshootJumpIsCappedAtAboutTenPercent() {
        // A huge overshoot at a heavy weight shouldn't trust the high-rep estimate fully.
        val ex = Exercise(name = "Leg Press", minReps = 8, maxReps = 12, increment = 10.0)
        val at = now - 3 * day
        val d = AppData(exercises = listOf(ex), sessions = listOf(session(at, entry(ex, listOf(SetLog(300.0, 25, 0, at))))))
        assertEquals(330.0, Progression.target(d, ex, now = now).weight)
    }

    @Test fun repLadderAllUpWhenEqualThenOneSetAtATime() {
        // From feedback: leg extensions 12/12/12 should lead to 13/13/13, even with the later sets rated hard.
        assertEquals(listOf(13, 13, 13), Progression.buildReps(logs(12 to 2, 12 to 1, 12 to 1), maxReps = 15))
        // Missing that and getting 13/12/12 -> 13/13/12, then 13/13/13.
        assertEquals(listOf(13, 13, 12), Progression.buildReps(logs(13 to 1, 12 to 0, 12 to 0), maxReps = 15))
        assertEquals(listOf(13, 13, 13), Progression.buildReps(logs(13 to 1, 13 to 0, 12 to 0), maxReps = 15))
    }
}
