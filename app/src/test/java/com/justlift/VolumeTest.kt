package com.justlift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeTest {
    private val day = Progression.DAY_MS
    private val now = 1_000L * day

    private val bench = Exercise(id = "bench", name = "Bench", primaryMuscle = Muscle.CHEST, secondaryMuscles = listOf(Muscle.TRICEPS, Muscle.FRONT_DELTS))
    private val pushdown = Exercise(id = "pd", name = "Pushdown", primaryMuscle = Muscle.TRICEPS)
    private val mystery = Exercise(id = "m", name = "Mystery")

    private fun session(at: Long, vararg entries: Pair<Exercise, List<SetLog>>, deload: Boolean = false) = Session(
        splitId = "s", dayIndex = 0, dayName = "d", startedAt = at, deload = deload,
        entries = entries.map { (ex, sets) -> ExerciseEntry("slot", ex.id, null, sets.size, Target(null, 0, ""), sets) },
    )

    private fun sets(n: Int, weight: Double = 100.0, reps: Int = 8, at: Long) = List(n) { SetLog(weight, reps, 2, at) }

    @Test fun primaryCountsFullAndSecondaryHalf() {
        val at = now - 2 * day
        val d = AppData(exercises = listOf(bench, pushdown), sessions = listOf(session(at, bench to sets(3, at = at), pushdown to sets(3, at = at))))
        val w = Volume.week(d, now)
        assertEquals(3.0, w.sets[Muscle.CHEST]!!, 0.0)
        assertEquals(4.5, w.sets[Muscle.TRICEPS]!!, 0.0) // 3 direct + 1.5 from bench
        assertEquals(1.5, w.sets[Muscle.FRONT_DELTS]!!, 0.0)
    }

    @Test fun onlyCountsTheSevenDayWindowAndReportsUntagged() {
        val d = AppData(
            exercises = listOf(bench, mystery),
            sessions = listOf(
                session(now - 8 * day, bench to sets(4, at = now - 8 * day)),
                session(now - day, bench to sets(2, at = now - day), mystery to sets(3, at = now - day)),
            ),
        )
        val w = Volume.week(d, now)
        assertEquals(2.0, w.sets[Muscle.CHEST]!!, 0.0)
        assertEquals(3, w.untaggedSets)
    }

    @Test fun levels() {
        assertEquals(Volume.Level.LOW, Volume.level(9.5))
        assertEquals(Volume.Level.GOOD, Volume.level(10.0))
        assertEquals(Volume.Level.GOOD, Volume.level(20.0))
        assertEquals(Volume.Level.HIGH, Volume.level(20.5))
    }

    private fun weeklyBench(perWeekSets: Int, weights: List<Double>) = AppData(
        exercises = listOf(bench),
        sessions = weights.mapIndexed { i, w ->
            val at = now - (weights.size - i) * 7 * day + day
            session(at, bench to sets(perWeekSets, weight = w, at = at))
        },
    )

    @Test fun highVolumeWithoutProgressSuggestsRecoveryLimit() {
        val i = Volume.insight(weeklyBench(22, listOf(185.0, 185.0, 185.0, 185.0, 185.0)), Muscle.CHEST, now)
        assertEquals(Volume.Trend.FLAT, i.trend)
        assertTrue(i.message.contains("more than you're recovering from"))
    }

    @Test fun lowVolumeWithoutProgressSuggestsMoreSets() {
        val i = Volume.insight(weeklyBench(4, listOf(185.0, 185.0, 185.0, 185.0, 185.0)), Muscle.CHEST, now)
        assertTrue(i.message.contains("More sets may help"))
    }

    @Test fun progressIsReported() {
        val i = Volume.insight(weeklyBench(12, listOf(175.0, 180.0, 185.0, 190.0, 195.0)), Muscle.CHEST, now)
        assertEquals(Volume.Trend.PROGRESSING, i.trend)
    }

    @Test fun shortHistoryIsNotJudged() {
        assertNull(Volume.strengthChangePct(weeklyBench(12, listOf(185.0, 185.0)), Muscle.CHEST, now))
    }

    @Test fun guessesMusclesForTemplateAndCommonNames() {
        fun p(name: String) = MuscleGuess.guess(name)?.first
        assertEquals(Muscle.CHEST, p("Barbell Bench Press"))
        assertEquals(Muscle.CHEST, p("Incline Dumbbell Press"))
        assertEquals(Muscle.UPPER_BACK, p("Chest-Supported Row"))
        assertEquals(Muscle.UPPER_BACK, p("T-Bar Row"))
        assertEquals(Muscle.LATS, p("Lat Pulldown"))
        assertEquals(Muscle.LATS, p("Pull-Up (assisted / weighted)"))
        assertEquals(Muscle.HAMSTRINGS, p("Leg Curl"))
        assertEquals(Muscle.BICEPS, p("Cable Curl"))
        assertEquals(Muscle.QUADS, p("Leg Extension"))
        assertEquals(Muscle.TRICEPS, p("Overhead Cable Triceps Extension"))
        assertEquals(Muscle.FRONT_DELTS, p("Overhead Press"))
        assertEquals(Muscle.SIDE_DELTS, p("Cable Lateral Raise"))
        assertEquals(Muscle.REAR_DELTS, p("Rear Delt Fly (machine)"))
        assertEquals(Muscle.HAMSTRINGS, p("Dumbbell Romanian Deadlift"))
        assertEquals(Muscle.QUADS, p("Hack Squat"))
        assertEquals(Muscle.CALVES, p("Standing Calf Raise"))
        assertNull(p("Mystery Machine"))
        // Regression: "machine" contains "chin" and was tagged as a lat exercise.
        assertEquals(Muscle.CHEST, p("Machine Chest Press"))
        assertEquals(Muscle.CHEST, p("Incline Machine Press"))
        assertEquals(Muscle.FRONT_DELTS, p("Machine Shoulder Press"))
        assertEquals(Muscle.LATS, p("Chin-Up"))
        assertEquals(Muscle.SIDE_DELTS, p("Lateral Raise"))
        // Every template exercise gets tagged.
        assertTrue(Templates.pushPullLegs().first.all { it.primaryMuscle != null })
    }
}
