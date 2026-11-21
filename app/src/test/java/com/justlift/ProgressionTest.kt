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
        val t = Progression.target(AppData(exercises = listOf(bench)), bench, now)
        assertNull(t.weight)
        assertEquals(8, t.reps)
    }

    @Test fun firstTimeUsesStartingWeight() {
        val ex = bench.copy(startingWeight = 135.0)
        assertEquals(135.0, Progression.target(AppData(exercises = listOf(ex)), ex, now).weight)
    }

    @Test fun doubleAddsRepsWithinRange() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 10, 9, 8, at = now - 3 * day)))))
        val t = Progression.target(d, bench, now)
        assertEquals(135.0, t.weight)
        assertEquals(listOf(10, 10, 9), t.planFor(3)) // later sets catch up to the first
    }

    @Test fun doubleAddsWeightAtTopOfRange() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 12, 12, 12, at = now - 3 * day)))))
        val t = Progression.target(d, bench, now)
        assertEquals(140.0, t.weight)
        assertEquals(8, t.reps)
    }

    @Test fun doubleJumpsTwiceWhenTopOfRangeWasEasy() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 12, 12, 12, rir = 4, at = now - 3 * day)))))
        assertEquals(145.0, Progression.target(d, bench, now).weight)
    }

    @Test fun doubleRequiresAllPlannedSetsBeforeAddingWeight() {
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(now - 3 * day, entry(bench, sets(135.0, 12, 12, at = now - 3 * day)))))
        assertEquals(135.0, Progression.target(d, bench, now).weight)
    }

    @Test fun doubleDropsAfterMissingBottomTwice() {
        val d = AppData(
            exercises = listOf(bench),
            sessions = listOf(
                session(now - 6 * day, entry(bench, sets(140.0, 7, 6, 6, at = now - 6 * day))),
                session(now - 3 * day, entry(bench, sets(140.0, 7, 7, 6, at = now - 3 * day))),
            ),
        )
        assertEquals(135.0, Progression.target(d, bench, now).weight)
    }

    @Test fun linearAddsWeightWhenAllRepsHit() {
        val d = AppData(exercises = listOf(squat), sessions = listOf(session(now - 2 * day, entry(squat, sets(225.0, 5, 5, 5, rir = null, at = now - 2 * day)))))
        val t = Progression.target(d, squat, now)
        assertEquals(230.0, t.weight)
        assertEquals(5, t.reps)
    }

    @Test fun linearHoldsThenResetsAfterThreeStalls() {
        val fail = { at: Long -> session(at, entry(squat, sets(225.0, 5, 5, 3, rir = null, at = at))) }
        val two = AppData(exercises = listOf(squat), sessions = listOf(fail(now - 4 * day), fail(now - 2 * day)))
        assertEquals(225.0, Progression.target(two, squat, now).weight)
        val three = two.copy(sessions = two.sessions + fail(now - day))
        assertEquals(200.0, Progression.target(three, squat, now).weight) // 202.5 floored to 5s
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
        val t = Progression.target(d, y, now)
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
        val t = Progression.target(d, y, now)
        // e1RM ratio 70/189 applied to 231 ≈ 85.6, eased 5% ≈ 81.3; at 8 reps @2 RIR ≈ 61 -> floored to 60.
        assertEquals(60.0, t.weight!!, 0.01)
    }

    @Test fun staleWithoutRelatedDecaysOwnHistory() {
        val then = now - 30 * day
        val d = AppData(exercises = listOf(bench), sessions = listOf(session(then, entry(bench, sets(135.0, 10, 10, 10, at = then)))))
        val t = Progression.target(d, bench, now)
        // e1rm 135*(1+12/30)=189; *0.95=179.6; at 8 reps @2 RIR: 179.6/1.333=134.7 -> 130
        assertEquals(130.0, t.weight)
        assertEquals(8, t.reps)
    }

    @Test fun lateSetFatigueBuildsRepsInsteadOfDropping() {
        val legs = Exercise(name = "Leg Press", minReps = 12, maxReps = 15, increment = 10.0)
        val fade = { at: Long -> session(at, entry(legs, sets(270.0, 15, 13, 11, at = at))) }
        val d = AppData(exercises = listOf(legs), sessions = listOf(fade(now - 6 * day), fade(now - 3 * day)))
        val t = Progression.target(d, legs, now)
        assertEquals(270.0, t.weight)
        assertEquals(listOf(15, 14, 12), t.planFor(3))
    }

    @Test fun fadingSetsTargetPerSet() {
        // From feedback: 8/8/5 should lead to 8/8/6, not 6/6/6.
        val ex = bench.copy(minReps = 6, maxReps = 10)
        val d = AppData(exercises = listOf(ex), sessions = listOf(session(now - 3 * day, entry(ex, sets(135.0, 8, 8, 5, at = now - 3 * day)))))
        val t = Progression.target(d, ex, now)
        assertEquals(135.0, t.weight)
        assertEquals(listOf(8, 8, 6), t.planFor(3))
    }

    @Test fun equalSetsAllGoUpTogether() {
        assertEquals(listOf(9, 9, 9), Progression.buildReps(listOf(8, 8, 8), maxReps = 12, add = 1))
        assertEquals(listOf(10, 10, 10), Progression.buildReps(listOf(8, 8, 8), maxReps = 12, add = 2))
        assertEquals(listOf(12, 12, 12), Progression.buildReps(listOf(11, 11, 11), maxReps = 12, add = 2))
    }

    @Test fun laggingSetsCatchUpWithoutPassingTheBestSet() {
        assertEquals(listOf(8, 8, 6), Progression.buildReps(listOf(8, 7, 5), maxReps = 12, add = 1))
        assertEquals(listOf(10, 10, 8), Progression.buildReps(listOf(10, 8, 6), maxReps = 12, add = 2))
        assertEquals(listOf(10, 10), Progression.buildReps(listOf(10, 9), maxReps = 12, add = 2))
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
}
