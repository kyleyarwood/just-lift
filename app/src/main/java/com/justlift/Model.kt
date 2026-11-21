package com.justlift

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Serializable
enum class ProgressionType {
    /** Rep range (e.g. 8-12). Hit the top on every set -> add weight, reset to bottom. Uses RIR. */
    DOUBLE_RIR,

    /** Fixed reps every set (e.g. 5x5). Hit them all -> add weight next time. */
    LINEAR,
}

@Serializable
data class Exercise(
    val id: String = newId(),
    val name: String,
    val progression: ProgressionType = ProgressionType.DOUBLE_RIR,
    /** Double progression rep range. */
    val minReps: Int = 8,
    val maxReps: Int = 12,
    /** Linear progression fixed reps. */
    val linearReps: Int = 5,
    /** Smallest weight jump available (lb). */
    val increment: Double = 5.0,
    /** Used the first time when there is no history to go on. */
    val startingWeight: Double? = null,
    val restSeconds: Int = 120,
    /** Exercise ids offered first when swapping this one out. */
    val alternateIds: List<String> = emptyList(),
    /**
     * Each split day's slot progresses from its own history, for exercises done at different points
     * in different workouts (e.g. overhead press after two other presses vs. after one).
     */
    val separateTargetsPerDay: Boolean = false,
    val primaryMuscle: Muscle? = null,
    val secondaryMuscles: List<Muscle> = emptyList(),
    /** Machine/cable: the same number means different resistance at different gyms. */
    val equipmentVaries: Boolean = false,
)

@Serializable
data class Gym(val id: String = newId(), val name: String)

/** Workouts logged before gyms existed belong to this gym. */
const val DEFAULT_GYM_ID = "default"

@Serializable
data class Slot(
    val id: String = newId(),
    val exerciseId: String,
    val sets: Int = 3,
    /** Core lifts are watched for stalls; one stalling pulls the next deload earlier. */
    val core: Boolean = false,
)

@Serializable
data class SplitDay(
    val id: String = newId(),
    val name: String,
    val slots: List<Slot> = emptyList(),
)

@Serializable
data class Split(
    val id: String = newId(),
    val name: String,
    val days: List<SplitDay> = emptyList(),
    val nextDayIndex: Int = 0,
    /** Every Nth week is a deload; null = no scheduled deloads (stalls can still trigger one). */
    val deloadEveryWeeks: Int? = null,
    /** Set when a deload is skipped, restarting the block. */
    val blockStartedAt: Long? = null,
    /** Start of the most recent deload week. */
    val deloadStartedAt: Long? = null,
)

@Serializable
data class SetLog(
    val weight: Double,
    val reps: Int,
    /** Reps in reserve; null for linear exercises. */
    val rir: Int? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

@Serializable
data class Target(
    val weight: Double?,
    /** Reps for the first set (and every set, when [setReps] is empty, as in older saved data). */
    val reps: Int,
    /** Human-readable reason, e.g. "Hit 12 on all sets last time: +5 lb". */
    val note: String,
    /** Per-set rep targets; may be shorter or longer than the sets actually planned. */
    val setReps: List<Int> = emptyList(),
) {
    /** Rep target for each of [sets] sets: extra sets repeat the last target. */
    fun planFor(sets: Int): List<Int> = List(sets) { i -> setReps.getOrNull(i) ?: setReps.lastOrNull() ?: reps }

    fun planText(sets: Int): String = planFor(sets).let { p -> if (p.distinct().size == 1) "${p.first()}" else p.joinToString("/") }
}

@Serializable
data class ExerciseEntry(
    val slotId: String,
    val exerciseId: String,
    /** Set when this entry is a replacement for the slot's planned exercise. */
    val replacedExerciseId: String? = null,
    val plannedSets: Int,
    val target: Target,
    val sets: List<SetLog> = emptyList(),
    val skipped: Boolean = false,
)

@Serializable
data class Session(
    val id: String = newId(),
    val splitId: String,
    val dayIndex: Int,
    val dayName: String,
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long? = null,
    val entries: List<ExerciseEntry> = emptyList(),
    /** Index into [entries] of the exercise currently on screen. */
    val currentIndex: Int = 0,
    /** Wall-clock time the rest timer ends, if running. */
    val restEndsAt: Long? = null,
    val deload: Boolean = false,
    /** Null for workouts logged before gyms existed: see [DEFAULT_GYM_ID]. */
    val gymId: String? = null,
) {
    val gym: String get() = gymId ?: DEFAULT_GYM_ID
}

@Serializable
data class AppData(
    val exercises: List<Exercise> = emptyList(),
    val splits: List<Split> = emptyList(),
    val currentSplitId: String? = null,
    val sessions: List<Session> = emptyList(),
    val activeSession: Session? = null,
    val gyms: List<Gym> = emptyList(),
    val currentGymId: String? = null,
    /** Color theme name (see ui.AppTheme); null = default. */
    val theme: String? = null,
) {
    /** Always at least one gym, so data from before gyms existed has a home. */
    val gymList: List<Gym> get() = gyms.ifEmpty { listOf(Gym(DEFAULT_GYM_ID, "My gym")) }
    val currentGym: Gym get() = gymList.firstOrNull { it.id == currentGymId } ?: gymList.first()
    fun gymName(id: String): String = gymList.firstOrNull { it.id == id }?.name ?: "another gym"
    fun exercise(id: String): Exercise? = exercises.firstOrNull { it.id == id }
    fun split(id: String?): Split? = splits.firstOrNull { it.id == id }
    val currentSplit: Split? get() = split(currentSplitId)
}
