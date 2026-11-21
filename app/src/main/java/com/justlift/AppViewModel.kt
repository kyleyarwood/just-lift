package com.justlift

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(File(app.filesDir, "data.json"))
    private val saveLock = Any()
    private val _data = MutableStateFlow(repo.load())
    val data: StateFlow<AppData> = _data

    private fun update(f: (AppData) -> AppData) {
        _data.value = f(_data.value)
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(saveLock) { repo.save(_data.value) }
        }
    }

    // ---- Exercises ----

    fun upsertExercise(ex: Exercise) = update { d ->
        val exists = d.exercises.any { it.id == ex.id }
        val updated = d.copy(exercises = if (exists) d.exercises.map { if (it.id == ex.id) ex else it } else d.exercises + ex)
        // Targets are fixed when a workout starts; refresh them if this exercise is in today's workout.
        val s = updated.activeSession ?: return@update updated
        updated.copy(
            activeSession = s.copy(
                entries = s.entries.map { if (it.exerciseId == ex.id) it.copy(target = Planner.targetFor(updated, ex, it.slotId, s.deload, s.gym)) else it },
            ),
        )
    }

    /** Tag every exercise that has no muscles yet with a guess from its name. */
    fun autoFillMuscles() = update { d -> d.copy(exercises = d.exercises.map(MuscleGuess::fillMissing)) }

    fun deleteExercise(id: String) = update { d ->
        d.copy(
            exercises = d.exercises.filter { it.id != id }.map { it.copy(alternateIds = it.alternateIds - id) },
            splits = d.splits.map { s ->
                s.copy(days = s.days.map { day -> day.copy(slots = day.slots.filter { it.exerciseId != id }) })
            },
        )
    }

    // ---- Splits ----

    fun upsertSplit(split: Split) = update { d ->
        val exists = d.splits.any { it.id == split.id }
        val fixed = split.copy(nextDayIndex = split.nextDayIndex.coerceIn(0, maxOf(0, split.days.size - 1)))
        d.copy(
            splits = if (exists) d.splits.map { if (it.id == split.id) fixed else it } else d.splits + fixed,
            currentSplitId = d.currentSplitId ?: split.id,
        )
    }

    fun deleteSplit(id: String) = update { d ->
        val remaining = d.splits.filter { it.id != id }
        d.copy(splits = remaining, currentSplitId = if (d.currentSplitId == id) remaining.firstOrNull()?.id else d.currentSplitId)
    }

    fun setCurrentSplit(id: String) = update { it.copy(currentSplitId = id) }

    fun addTemplate() = update { d ->
        val (exercises, split) = Templates.pushPullLegs()
        d.copy(
            exercises = d.exercises + exercises,
            splits = d.splits + split,
            currentSplitId = d.currentSplitId ?: split.id,
        )
    }

    // ---- Workout ----

    fun startWorkout(dayIndex: Int) = update { d ->
        val split = d.currentSplit ?: return@update d
        d.copy(activeSession = Planner.planDay(d, split, dayIndex) ?: return@update d)
    }

    private fun updateSession(f: (Session, AppData) -> Session) = update { d ->
        val s = d.activeSession ?: return@update d
        d.copy(activeSession = f(s, d))
    }

    private fun Session.updateCurrent(f: (ExerciseEntry) -> ExerciseEntry): Session =
        copy(entries = entries.mapIndexed { i, e -> if (i == currentIndex) f(e) else e })

    fun logSet(weight: Double, reps: Int, rir: Int?) = updateSession { s, d ->
        val entry = s.entries[s.currentIndex]
        val rest = d.exercise(entry.exerciseId)?.restSeconds ?: 120
        s.updateCurrent { it.copy(sets = it.sets + SetLog(weight, reps, rir)) }
            .copy(restEndsAt = System.currentTimeMillis() + rest * 1000L)
    }

    fun deleteSet(index: Int) = updateSession { s, _ ->
        s.updateCurrent { e -> e.copy(sets = e.sets.filterIndexed { i, _ -> i != index }) }
    }

    fun addSet() = updateSession { s, _ -> s.updateCurrent { it.copy(plannedSets = it.plannedSets + 1) } }

    fun removeSet() = updateSession { s, _ ->
        s.updateCurrent { it.copy(plannedSets = maxOf(1, maxOf(it.sets.size, it.plannedSets - 1))) }
    }

    fun extendRest(seconds: Int) = updateSession { s, _ ->
        s.copy(restEndsAt = maxOf(s.restEndsAt ?: 0L, System.currentTimeMillis()) + seconds * 1000L)
    }

    fun clearRest() = updateSession { s, _ -> s.copy(restEndsAt = null) }

    fun goTo(index: Int) = updateSession { s, _ ->
        s.copy(currentIndex = index.coerceIn(0, s.entries.size - 1), restEndsAt = null)
    }

    fun skipCurrent() = updateSession { s, _ ->
        val skipped = s.updateCurrent { it.copy(skipped = it.sets.isEmpty()) }
        skipped.copy(currentIndex = minOf(s.currentIndex + 1, s.entries.size - 1), restEndsAt = null)
    }

    /** Equipment busy: push this exercise to the end of today's list. */
    fun deferCurrent() = updateSession { s, _ ->
        val list = s.entries.toMutableList()
        val e = list.removeAt(s.currentIndex)
        list += e
        s.copy(entries = list, currentIndex = minOf(s.currentIndex, list.size - 1), restEndsAt = null)
    }

    fun swapCurrent(newExerciseId: String) = updateSession { s, d ->
        val ex = d.exercise(newExerciseId) ?: return@updateSession s
        val cur = s.entries[s.currentIndex]
        val original = cur.replacedExerciseId ?: cur.exerciseId
        val replacedId = if (original == ex.id) null else original
        if (cur.sets.isEmpty()) {
            s.updateCurrent { ExerciseEntry(cur.slotId, ex.id, replacedId, cur.plannedSets, Planner.targetFor(d, ex, cur.slotId, s.deload, s.gym)) }
        } else {
            // Keep what was already done; remaining sets continue on the replacement.
            val remaining = maxOf(1, cur.plannedSets - cur.sets.size)
            val list = s.entries.toMutableList()
            list[s.currentIndex] = cur.copy(plannedSets = cur.sets.size)
            list.add(s.currentIndex + 1, ExerciseEntry(cur.slotId, ex.id, replacedId, remaining, Planner.targetFor(d, ex, cur.slotId, s.deload, s.gym)))
            s.copy(entries = list, currentIndex = s.currentIndex + 1, restEndsAt = null)
        }
    }

    fun finishWorkout() = update { d ->
        val s = d.activeSession ?: return@update d
        val done = s.copy(
            endedAt = System.currentTimeMillis(),
            restEndsAt = null,
            entries = s.entries.map { if (it.sets.isEmpty()) it.copy(skipped = true) else it },
        )
        val splits = d.splits.map { sp ->
            if (sp.id != s.splitId) return@map sp
            val next = if (sp.days.isNotEmpty()) (s.dayIndex + 1) % sp.days.size else 0
            // The first completed deload workout starts the deload week.
            val startsDeload = s.deload && Deload.status(d, sp, s.startedAt) !is Deload.Status.Active
            sp.copy(nextDayIndex = next, deloadStartedAt = if (startsDeload) s.startedAt else sp.deloadStartedAt)
        }
        d.copy(sessions = d.sessions + done, activeSession = null, splits = splits)
    }

    /** Not feeling it: restart the training block now instead of deloading. */
    fun setTheme(name: String) = update { it.copy(theme = name) }

    // ---- Gyms ----

    /** Adds a gym, switches to it, and records which exercises are machine/cable (weights differ by gym). */
    fun addGym(name: String, equipmentVaries: Set<String>) = update { d ->
        val gym = Gym(name = name)
        d.copy(
            gyms = d.gymList + gym,
            currentGymId = gym.id,
            exercises = d.exercises.map { it.copy(equipmentVaries = it.id in equipmentVaries) },
        )
    }

    fun switchGym(id: String) = update { it.copy(gyms = it.gymList, currentGymId = id) }

    fun renameGym(id: String, name: String) = update { d ->
        d.copy(gyms = d.gymList.map { if (it.id == id) it.copy(name = name) else it })
    }

    fun cancelDeload(splitId: String) = update { d -> Deload.cancel(d, splitId) }

    fun discardWorkout() = update { it.copy(activeSession = null) }

    fun deleteSession(id: String) = update { d -> d.copy(sessions = d.sessions.filter { it.id != id }) }

    // ---- Backup ----

    fun exportJson(): String = Repository.export(_data.value)

    fun importJson(text: String): Result<Unit> = runCatching {
        val imported = Repository.import(text)
        update { imported }
    }
}
