package com.justlift.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justlift.AppData
import com.justlift.AppViewModel
import com.justlift.Exercise
import com.justlift.ExerciseEntry
import com.justlift.Progression
import com.justlift.ProgressionType
import com.justlift.fmt
import kotlinx.coroutines.delay

@Composable
fun WorkoutScreen(data: AppData, vm: AppViewModel, onBack: () -> Unit) {
    val session = data.activeSession
    if (session == null || session.entries.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val entry = session.entries[session.currentIndex]
    val ex = data.exercise(entry.exerciseId)
    var menu by remember { mutableStateOf(false) }
    var showSwap by remember { mutableStateOf(false) }
    var showOverview by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmCancelDeload by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = session.dayName + if (session.deload) " · Deload" else "",
        onBack = onBack,
        actions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("All exercises today") }, onClick = { menu = false; showOverview = true })
                    DropdownMenuItem(text = { Text("Add a set") }, onClick = { menu = false; vm.addSet() })
                    DropdownMenuItem(text = { Text("Remove a set") }, onClick = { menu = false; vm.removeSet() })
                    if (session.deload) {
                        DropdownMenuItem(text = { Text("Switch to a normal workout") }, onClick = { menu = false; confirmCancelDeload = true })
                    }
                    DropdownMenuItem(text = { Text("Finish workout") }, onClick = { menu = false; confirmFinish = true })
                    DropdownMenuItem(text = { Text("Discard workout") }, onClick = { menu = false; confirmDiscard = true })
                }
            }
        },
    ) { mod ->
        if (ex == null) {
            Column(mod.padding(16.dp)) {
                Text("This exercise was deleted.")
                Button(onClick = { vm.skipCurrent() }) { Text("Skip it") }
            }
            return@ScreenScaffold
        }
        Column(
            mod
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ProgressDots(session.entries, session.currentIndex) { showOverview = true }

            Column {
                Text(
                    "Exercise ${session.currentIndex + 1} of ${session.entries.size}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(ex.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                entry.replacedExerciseId?.let { data.exercise(it) }?.let {
                    Text("Replacing ${it.name}", color = MaterialTheme.colorScheme.primary)
                }
            }

            TargetCard(ex, entry, session.deload)

            val rest = session.restEndsAt
            if (rest != null) RestTimer(rest, onAdd = { vm.extendRest(30) }, onSkip = { vm.clearRest() })

            SetLogger(
                key = "${entry.exerciseId}-${session.currentIndex}",
                ex = ex,
                entry = entry,
                onLog = { w, r, rir -> vm.logSet(w, r, rir) },
                onDelete = { vm.deleteSet(it) },
            )

            val allDone = entry.sets.size >= entry.plannedSets
            val isLast = session.currentIndex == session.entries.lastIndex
            val remaining = session.entries.withIndex().firstOrNull { (i, e) -> i != session.currentIndex && e.sets.size < e.plannedSets && !e.skipped }
            if (allDone) {
                if (!isLast) {
                    BigButton("Next exercise →") { vm.goTo(session.currentIndex + 1) }
                } else if (remaining != null) {
                    BigButton("Back to ${data.exercise(remaining.value.exerciseId)?.name ?: "unfinished"}") { vm.goTo(remaining.index) }
                    OutlinedButton(onClick = { confirmFinish = true }, Modifier.fillMaxWidth()) { Text("Finish workout") }
                } else {
                    BigButton("Finish workout") { vm.finishWorkout(); onBack() }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showSwap = true }, Modifier.weight(1f)) { Text("Swap") }
                OutlinedButton(onClick = { vm.deferCurrent() }, Modifier.weight(1f), enabled = !isLast && entry.sets.isEmpty()) { Text("Do later") }
                OutlinedButton(
                    onClick = { if (isLast) confirmFinish = true else vm.skipCurrent() },
                    Modifier.weight(1f),
                ) { Text(if (allDone) "Done" else "Skip") }
            }
            if (session.currentIndex > 0) {
                TextButton(onClick = { vm.goTo(session.currentIndex - 1) }) { Text("← Previous exercise") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSwap && ex != null) {
        val original = data.exercise(entry.replacedExerciseId ?: entry.exerciseId)
        val suggested = buildList<Exercise> {
            original?.let { o ->
                if (o.id != ex.id) add(o)
                o.alternateIds.mapNotNull { data.exercise(it) }.forEach { if (it.id != ex.id) add(it) }
            }
            ex.alternateIds.mapNotNull { data.exercise(it) }.forEach { if (it.id != ex.id && none { a -> a.id == it.id }) add(it) }
            data.exercises.filter { ex.id in it.alternateIds && it.id != ex.id }.forEach { if (none { a -> a.id == it.id }) add(it) }
        }
        ExercisePickerDialog(
            title = "Swap ${ex.name} for…",
            all = data.exercises.filter { it.id != ex.id },
            suggested = suggested,
            subtitle = { targetSummary(data, it, entry.slotId, session.gym, session.deload) },
            onCreate = { name ->
                val new = Exercise(name = name)
                vm.upsertExercise(new)
                vm.swapCurrent(new.id)
                showSwap = false
            },
            onPick = { vm.swapCurrent(it.id); showSwap = false },
            onDismiss = { showSwap = false },
        )
    }
    if (showOverview) {
        AlertDialog(
            onDismissRequest = { showOverview = false },
            title = { Text("Today") },
            text = {
                Column {
                    session.entries.forEachIndexed { i, e ->
                        val name = data.exercise(e.exerciseId)?.name ?: "?"
                        val status = when {
                            e.skipped -> "skipped"
                            e.sets.size >= e.plannedSets -> "done"
                            else -> "${e.sets.size}/${e.plannedSets}"
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.goTo(i); showOverview = false }
                                .padding(vertical = 10.dp),
                        ) {
                            Text((if (i == session.currentIndex) "▶ " else "") + name, Modifier.weight(1f))
                            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showOverview = false }) { Text("Close") } },
        )
    }
    if (confirmFinish) {
        val unfinished = session.entries.count { it.sets.size < it.plannedSets && !it.skipped }
        ConfirmDialog(
            "Finish workout?",
            if (unfinished > 0) "$unfinished exercise(s) aren't finished. Exercises with no sets logged are marked skipped." else "Nice work.",
            "Finish",
            onConfirm = { vm.finishWorkout(); onBack() },
            onDismiss = { confirmFinish = false },
        )
    }
    if (confirmCancelDeload) {
        ConfirmDialog(
            "Skip the deload?",
            "This workout goes back to normal sets and targets (sets you've logged are kept), and the deload is " +
                "cancelled. Your next deload will be scheduled from today.",
            "Switch",
            onConfirm = { vm.cancelDeload(session.splitId) },
            onDismiss = { confirmCancelDeload = false },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            "Discard workout?", "Nothing from this session will be saved, and the split stays on this day.", "Discard",
            onConfirm = { vm.discardWorkout(); onBack() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

private fun targetSummary(data: AppData, ex: Exercise, slotId: String, gymId: String, deload: Boolean): String {
    val t = Progression.target(data, ex, slotId, gymId).let { if (deload) com.justlift.Deload.deloadTarget(ex, it) else it }
    return t.weight?.let { "Suggested ${fmt(it)} lb × ${t.planText(t.setReps.size.coerceAtLeast(1))} · ${t.note}" }
        ?: "New: you'll pick the weight"
}

@Composable
private fun ProgressDots(entries: List<ExerciseEntry>, current: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        entries.forEachIndexed { i, e ->
            val color = when {
                i == current -> MaterialTheme.colorScheme.primary
                e.sets.size >= e.plannedSets -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                e.skipped -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .background(color, RoundedCornerShape(3.dp)),
            )
        }
    }
}

@Composable
private fun TargetCard(ex: Exercise, entry: ExerciseEntry, deload: Boolean) {
    val t = entry.target
    val live = Progression.livePlan(t, entry.plannedSets, entry.sets)
    val current = live[minOf(entry.sets.size, live.lastIndex)]
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(if (deload) "DELOAD TARGET" else "TARGET", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    (t.weight ?: entry.sets.firstOrNull()?.weight)?.let { fmt(it) } ?: "?",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(" lb  ×  ", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 10.dp))
                Text("$current", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            SetTargets(live, entry)
            val detail = when (ex.progression) {
                ProgressionType.DOUBLE_RIR ->
                    "${entry.plannedSets} sets · range ${ex.minReps}–${ex.maxReps} · stop with ${if (deload) "3+" else "1–2"} reps left"
                ProgressionType.LINEAR -> "${entry.plannedSets} sets of ${ex.linearReps}"
            }
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(4.dp))
            Text(t.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
        }
    }
}

/** One cell per set: done sets show what you got, the current set is highlighted, later sets show live targets. */
@Composable
private fun SetTargets(live: List<Int>, entry: ExerciseEntry) {
    val planned = entry.target.planFor(live.size)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        live.forEachIndexed { i, target ->
            val done = entry.sets.getOrNull(i)
            val isCurrent = i == entry.sets.size
            val color = MaterialTheme.colorScheme.onPrimaryContainer
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Set ${i + 1}", style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.7f))
                Text(
                    when {
                        done != null -> "${done.reps}" + if (done.reps >= planned[i]) " ✓" else "/${planned[i]}"
                        target < planned[i] -> "$target↓"
                        target > planned[i] -> "$target↑"
                        else -> "$target"
                    },
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (done != null) color.copy(alpha = 0.7f) else color,
                    style = if (isCurrent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    if (live.drop(entry.sets.size).zip(planned.drop(entry.sets.size)).any { (a, b) -> a != b }) {
        Text(
            "Adjusted to today's sets (plan was ${planned.joinToString("/")})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetLogger(
    key: String,
    ex: Exercise,
    entry: ExerciseEntry,
    onLog: (Double, Int, Int?) -> Unit,
    onDelete: (Int) -> Unit,
) {
    val defaultWeight = entry.sets.lastOrNull()?.weight ?: entry.target.weight
    var weight by remember(key) { mutableStateOf(defaultWeight?.let { fmt(it) } ?: "") }
    val live = Progression.livePlan(entry.target, entry.plannedSets, entry.sets)
    val liveReps = live[minOf(entry.sets.size, live.lastIndex)]
    // Re-prefill reps for each new set with its (possibly adjusted) target.
    var reps by remember(key, entry.sets.size, liveReps) { mutableStateOf(liveReps.toString()) }
    var rir by remember(key, entry.sets.size) { mutableStateOf<Int?>(null) }
    var deleteIndex by remember { mutableStateOf<Int?>(null) }
    val usesRir = ex.progression == ProgressionType.DOUBLE_RIR
    val setNumber = entry.sets.size + 1

    if (entry.sets.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            entry.sets.forEachIndexed { i, s ->
                InputChip(
                    selected = false,
                    onClick = { deleteIndex = i },
                    label = { Text("${fmt(s.weight)}×${s.reps}" + (s.rir?.let { " @$it" } ?: "")) },
                )
            }
        }
    }

    if (entry.sets.size < entry.plannedSets) {
        Text("Set $setNumber of ${entry.plannedSets}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    } else {
        Text("All ${entry.plannedSets} sets done", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Stepper("Weight (lb)", weight, { weight = it }, step = ex.increment, decimal = true)
        Stepper("Reps", reps, { reps = it }, step = 1.0, decimal = false)
    }

    if (usesRir) {
        Column {
            Text("Reps left in the tank (RIR)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2, 3, 4).forEach { v ->
                    FilterChip(
                        selected = rir == v,
                        onClick = { rir = v },
                        label = { Text(if (v == 4) "4+" else "$v") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    val w = weight.toDoubleOrNull()
    val r = reps.toIntOrNull()
    val canLog = w != null && r != null && r > 0 && (!usesRir || rir != null)
    Button(
        onClick = { onLog(w!!, r!!, if (usesRir) rir else null) },
        enabled = canLog,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        Text(
            when {
                w == null -> "Enter a weight"
                usesRir && rir == null -> "Tap RIR to log"
                entry.sets.size >= entry.plannedSets -> "Log extra set"
                else -> "Log set $setNumber"
            },
            style = MaterialTheme.typography.titleMedium,
        )
    }

    deleteIndex?.let { i ->
        ConfirmDialog(
            "Delete set ${i + 1}?", "Remove this logged set.", "Delete",
            onConfirm = { onDelete(i) },
            onDismiss = { deleteIndex = null },
        )
    }
}

@Composable
private fun RestTimer(endsAt: Long, onAdd: () -> Unit, onSkip: () -> Unit) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var buzzed by remember(endsAt) { mutableStateOf(endsAt <= System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= endsAt && !buzzed) {
                buzzed = true
                vibrate(context)
            }
            delay(250)
        }
    }
    val left = ((endsAt - now) / 1000).toInt()
    val over = left <= 0
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (over) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(if (over) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
            )
            Spacer(Modifier.size(10.dp))
            val shown = if (over) -left else left
            Text(
                (if (over) "Rest over +" else "Rest ") + "%d:%02d".format(shown / 60, shown % 60),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAdd) { Text("+30s") }
            TextButton(onClick = onSkip) { Text(if (over) "Hide" else "Skip") }
        }
    }
}

@Suppress("DEPRECATION")
private fun vibrate(context: Context) {
    val v = context.getSystemService(Vibrator::class.java) ?: return
    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 300), -1))
}
