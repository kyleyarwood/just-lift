package com.justlift

/** Builds a day's workout. Shared by Start lift and the preview so they always agree. */
object Planner {
    fun targetFor(
        data: AppData,
        ex: Exercise,
        slotId: String?,
        deload: Boolean,
        gymId: String = data.currentGym.id,
        now: Long = System.currentTimeMillis(),
    ): Target {
        val normal = Progression.target(data, ex, slotId, gymId, now)
        return if (deload) Deload.deloadTarget(ex, normal) else normal
    }

    fun planDay(data: AppData, split: Split, dayIndex: Int, now: Long = System.currentTimeMillis()): Session? {
        val day = split.days.getOrNull(dayIndex) ?: return null
        val deload = Deload.status(data, split, now) !is Deload.Status.Training
        val gym = data.currentGym.id
        val entries = day.slots.mapNotNull { slot ->
            val ex = data.exercise(slot.exerciseId) ?: return@mapNotNull null
            val sets = if (deload) Deload.deloadSets(slot.sets) else slot.sets
            ExerciseEntry(slot.id, ex.id, null, sets, targetFor(data, ex, slot.id, deload, gym, now))
        }
        return Session(splitId = split.id, dayIndex = dayIndex, dayName = day.name, entries = entries, deload = deload, gymId = gym)
    }
}
