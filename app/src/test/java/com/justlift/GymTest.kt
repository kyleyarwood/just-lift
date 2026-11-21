package com.justlift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GymTest {
    private val day = Progression.DAY_MS
    private val now = 1_000L * day
    private val home = Gym("home", "Home Gym")
    private val newGym = Gym("new", "New Gym")

    private val triceps = Exercise(id = "tri", name = "Overhead Cable Triceps Extension", minReps = 10, maxReps = 15, increment = 5.0, equipmentVaries = true)
    private val bench = Exercise(id = "bench", name = "Barbell Bench Press", minReps = 6, maxReps = 10)

    private fun session(at: Long, gym: String?, ex: Exercise, weight: Double, vararg reps: Int) = Session(
        splitId = "s", dayIndex = 0, dayName = "d", startedAt = at, gymId = gym,
        entries = listOf(ExerciseEntry("slot", ex.id, null, reps.size, Target(null, 0, ""), reps.map { SetLog(weight, it, 2, at) })),
    )

    private fun data(current: Gym, vararg sessions: Session) = AppData(
        exercises = listOf(triceps, bench), sessions = sessions.toList(), gyms = listOf(home, newGym), currentGymId = current.id,
    )

    @Test fun machineAtANewGymAsksForAWeightByFeel() {
        // From feedback: overhead cable extensions at a new gym; don't guess a number from the old stack.
        val d = data(newGym, session(now - 2 * day, "home", triceps, 50.0, 12, 12, 11))
        val t = Progression.target(d, triceps, now = now)
        assertNull(t.weight)
        assertEquals(listOf(13, 13, 12), t.planFor(3)) // same reps you'd be aiming for at the old gym
        assertTrue(t.note.contains("New gym"))
        assertTrue(t.note.contains("at Home Gym that was 50 lb × 12"))
    }

    @Test fun machineProgressesFromItsOwnGymOnceUsedThere() {
        val d = data(
            newGym,
            session(now - 9 * day, "home", triceps, 50.0, 15, 15, 15),
            session(now - 2 * day, "new", triceps, 30.0, 12, 12, 11),
        )
        assertEquals(30.0, Progression.target(d, triceps, now = now).weight)
        // Back at the old gym, it picks up from the old gym's history (15s at 50 -> 55).
        assertEquals(55.0, Progression.target(d.copy(currentGymId = "home"), triceps, now = now).weight)
    }

    @Test fun freeWeightsCarryAcrossGyms() {
        val d = data(newGym, session(now - 2 * day, "home", bench, 135.0, 8, 8, 8))
        assertEquals(135.0, Progression.target(d, bench, now = now).weight)
    }

    @Test fun workoutsFromBeforeGymsExistedBelongToTheFirstGym() {
        val legacy = AppData(exercises = listOf(triceps), sessions = listOf(session(now - 2 * day, null, triceps, 50.0, 12, 12, 12)))
        assertEquals(DEFAULT_GYM_ID, legacy.currentGym.id)
        assertEquals(50.0, Progression.target(legacy, triceps, now = now).weight)
    }

    @Test fun newGymWorkoutsRecordTheirGym() {
        val split = Split(id = "s", name = "S", days = listOf(SplitDay(name = "D", slots = listOf(Slot(exerciseId = triceps.id)))))
        val d = data(newGym).copy(splits = listOf(split), currentSplitId = "s")
        assertEquals("new", Planner.planDay(d, split, 0, now)!!.gymId)
    }

    @Test fun machineStallsAreJudgedWithinOneGym() {
        // Lighter numbers on the new gym's stack must not look like a stall vs. the old gym.
        val split = Split(id = "s", name = "S", days = listOf(SplitDay(name = "D", slots = listOf(Slot(exerciseId = triceps.id, core = true)))))
        val d = data(
            newGym,
            session(now - 16 * day, "home", triceps, 50.0, 12, 12, 12),
            session(now - 1 * day, "new", triceps, 30.0, 12, 12, 12),
        ).copy(splits = listOf(split), currentSplitId = "s")
        assertTrue(Deload.stalledCoreLifts(d, split, 0, now).isEmpty())
    }

    @Test fun guessesGymSpecificEquipment() {
        assertTrue(EquipmentGuess.varies("Overhead Cable Triceps Extension"))
        assertTrue(EquipmentGuess.varies("Machine Chest Press"))
        assertTrue(EquipmentGuess.varies("Lat Pulldown"))
        assertTrue(EquipmentGuess.varies("Leg Press"))
        assertFalse(EquipmentGuess.varies("Barbell Bench Press"))
        assertFalse(EquipmentGuess.varies("Dumbbell Curl"))
        assertFalse(EquipmentGuess.varies("Back Squat"))
    }
}
