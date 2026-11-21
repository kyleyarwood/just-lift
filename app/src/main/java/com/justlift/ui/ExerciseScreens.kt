package com.justlift.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.filled.Check
import com.justlift.Muscle
import com.justlift.MuscleGuess
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.justlift.AppData
import com.justlift.AppViewModel
import com.justlift.Exercise
import com.justlift.ProgressionType
import com.justlift.fmt

@Composable
private fun MuscleChip(muscle: Muscle, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(muscle.label) },
        leadingIcon = if (selected) ({ Icon(Icons.Default.Check, null) }) else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

fun exerciseSummary(ex: Exercise): String {
    val reps = when (ex.progression) {
        ProgressionType.DOUBLE_RIR -> "${ex.minReps}–${ex.maxReps} reps (double progression)"
        ProgressionType.LINEAR -> "${ex.linearReps} reps (linear)"
    }
    return "$reps · +${fmt(ex.increment)} lb"
}

@Composable
fun ExercisesScreen(data: AppData, vm: AppViewModel, onBack: () -> Unit, onEdit: (String?) -> Unit) {
    ScreenScaffold("Exercises", onBack) { mod ->
        Box(mod.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                val untagged = data.exercises.count { it.primaryMuscle == null }
                if (untagged > 0) {
                    item {
                        OutlinedButton(onClick = { vm.autoFillMuscles() }, Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text("Guess muscles for $untagged untagged exercise" + if (untagged == 1) "" else "s")
                        }
                    }
                }
                items(data.exercises.sortedBy { it.name.lowercase() }, key = { it.id }) { ex ->
                    Column(Modifier.fillMaxWidth().clickable { onEdit(ex.id) }.padding(vertical = 12.dp)) {
                        Text(ex.name, style = MaterialTheme.typography.bodyLarge)
                        Text(exerciseSummary(ex), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            ex.primaryMuscle?.let { p ->
                                p.label + if (ex.secondaryMuscles.isNotEmpty()) " + " + ex.secondaryMuscles.joinToString { it.label } else ""
                            } ?: "No muscles set",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider()
                }
            }
            FloatingActionButton(
                onClick = { onEdit(null) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
            ) { Icon(Icons.Default.Add, "New exercise") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseEditScreen(data: AppData, vm: AppViewModel, exerciseId: String?, onBack: () -> Unit) {
    val original = remember { data.exercise(exerciseId ?: "") ?: Exercise(name = "") }
    var name by remember { mutableStateOf(original.name) }
    var type by remember { mutableStateOf(original.progression) }
    var minReps by remember { mutableStateOf(original.minReps.toString()) }
    var maxReps by remember { mutableStateOf(original.maxReps.toString()) }
    var linearReps by remember { mutableStateOf(original.linearReps.toString()) }
    var increment by remember { mutableStateOf(fmt(original.increment)) }
    var start by remember { mutableStateOf(original.startingWeight?.let { fmt(it) } ?: "") }
    var rest by remember { mutableStateOf(original.restSeconds.toString()) }
    var alternates by remember { mutableStateOf(original.alternateIds) }
    var perDay by remember { mutableStateOf(original.separateTargetsPerDay) }
    var equipmentVaries by remember { mutableStateOf(original.equipmentVaries) }
    var primary by remember { mutableStateOf(original.primaryMuscle) }
    var secondary by remember { mutableStateOf(original.secondaryMuscles) }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val min = minReps.toIntOrNull()
    val max = maxReps.toIntOrNull()
    val valid = name.isNotBlank() && (increment.toDoubleOrNull() ?: 0.0) > 0 && when (type) {
        ProgressionType.DOUBLE_RIR -> min != null && max != null && min in 1..max
        ProgressionType.LINEAR -> (linearReps.toIntOrNull() ?: 0) > 0
    }

    // Reads the field state at click time. (Don't pass this as `::save`: Compose memoizes function
    // references without tracking what the local function captures, which saved a stale rep range.)
    fun save() {
        vm.upsertExercise(
            original.copy(
                name = name.trim(),
                progression = type,
                minReps = minReps.toIntOrNull() ?: original.minReps,
                maxReps = maxReps.toIntOrNull() ?: original.maxReps,
                linearReps = linearReps.toIntOrNull() ?: original.linearReps,
                increment = increment.toDoubleOrNull() ?: original.increment,
                startingWeight = start.toDoubleOrNull(),
                restSeconds = rest.toIntOrNull() ?: original.restSeconds,
                alternateIds = alternates,
                separateTargetsPerDay = perDay,
                equipmentVaries = equipmentVaries,
                primaryMuscle = primary,
                secondaryMuscles = secondary - setOfNotNull(primary),
            ),
        )
        onBack()
    }

    ScreenScaffold(
        title = if (exerciseId == null) "New exercise" else "Edit exercise",
        onBack = onBack,
        actions = {
            if (exerciseId != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
            TextButton(onClick = { save() }, enabled = valid) { Text("Save") }
        },
    ) { mod ->
        Column(
            mod.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            SectionLabel("Progression")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = type == ProgressionType.DOUBLE_RIR,
                    onClick = { type = ProgressionType.DOUBLE_RIR },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("Rep range + RIR") }
                SegmentedButton(
                    selected = type == ProgressionType.LINEAR,
                    onClick = { type = ProgressionType.LINEAR },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Linear") }
            }
            Text(
                when (type) {
                    ProgressionType.DOUBLE_RIR ->
                        "Add reps each session until every set hits the top of the range, then add weight and drop back to the bottom. " +
                            "You'll rate each set's reps in reserve (RIR); easy sets speed things up."
                    ProgressionType.LINEAR ->
                        "Same reps every set. Get them all and the weight goes up next time. Stall 3 sessions in a row and it resets ~10%."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (type) {
                ProgressionType.DOUBLE_RIR -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("Min reps", minReps, { minReps = it }, modifier = Modifier.weight(1f))
                    NumberField("Max reps", maxReps, { maxReps = it }, modifier = Modifier.weight(1f))
                }
                ProgressionType.LINEAR -> NumberField("Reps per set", linearReps, { linearReps = it }, modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Weight jump (lb)", increment, { increment = it }, decimal = true, modifier = Modifier.weight(1f))
                NumberField("Rest (sec)", rest, { rest = it }, modifier = Modifier.weight(1f))
            }
            NumberField("Starting weight (lb, optional)", start, { start = it }, decimal = true, modifier = Modifier.fillMaxWidth())
            Text(
                "Only used the first time, before there's any history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Separate targets for each day", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Turn on if you do this at a different point in different workouts (e.g. overhead press after two " +
                            "other presses on one day, one on another). Each day then progresses from its own history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = perDay, onCheckedChange = { perDay = it })
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Machine or cable: weights differ between gyms", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Targets only use history from the gym you're at. At a new gym you'll find your weight by feel the first time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = equipmentVaries, onCheckedChange = { equipmentVaries = it })
            }

            SectionLabel("Primary muscle")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Muscle.entries.forEach { m ->
                    MuscleChip(m, primary == m) { primary = if (primary == m) null else m; secondary = secondary - m }
                }
            }
            SectionLabel("Secondary muscles (count as half a set)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Muscle.entries.filter { it != primary }.forEach { m ->
                    MuscleChip(m, m in secondary) { secondary = if (m in secondary) secondary - m else secondary + m }
                }
            }
            if (primary == null && name.isNotBlank()) {
                MuscleGuess.guess(name)?.let { (p, s) ->
                    TextButton(onClick = { primary = p; secondary = s }) {
                        Text("Suggest: ${p.label}" + if (s.isNotEmpty()) " + ${s.joinToString { it.label }}" else "")
                    }
                }
            }

            SectionLabel("Alternates (for when the equipment's taken)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                alternates.forEach { id ->
                    val alt = data.exercise(id) ?: return@forEach
                    AssistChip(
                        onClick = { alternates = alternates - id },
                        label = { Text(alt.name) },
                        trailingIcon = { Icon(Icons.Default.Close, "Remove", Modifier.padding(0.dp)) },
                    )
                }
                AssistChip(onClick = { picking = true }, label = { Text("Add alternate") }, leadingIcon = { Icon(Icons.Default.Add, null) })
            }
        }
    }

    if (picking) {
        ExercisePickerDialog(
            title = "Add alternate",
            all = data.exercises.filter { it.id != original.id && it.id !in alternates },
            subtitle = { exerciseSummary(it) },
            onCreate = { n ->
                val ex = Exercise(name = n)
                vm.upsertExercise(ex)
                alternates = alternates + ex.id
                picking = false
            },
            onPick = { alternates = alternates + it.id; picking = false },
            onDismiss = { picking = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Delete exercise?", "Removes \"${original.name}\" from all splits. History is kept.", "Delete",
            onConfirm = { vm.deleteExercise(original.id); onBack() },
            onDismiss = { confirmDelete = false },
        )
    }
}
