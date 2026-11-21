package com.justlift.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.justlift.AppData
import com.justlift.AppViewModel
import com.justlift.Exercise
import com.justlift.Slot
import com.justlift.Split
import com.justlift.SplitDay

@Composable
fun SplitsScreen(data: AppData, vm: AppViewModel, onBack: () -> Unit, onEdit: (String?) -> Unit) {
    ScreenScaffold("Splits", onBack) { mod ->
        LazyColumn(mod.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(data.splits, key = { it.id }) { split ->
                val current = split.id == data.currentSplitId
                Card(
                    Modifier.fillMaxWidth().clickable { onEdit(split.id) },
                    colors = if (current) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(split.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(split.days.joinToString(" · ") { it.name }.ifEmpty { "No days yet" })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (current) {
                                Text("Current split", color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            } else {
                                TextButton(onClick = { vm.setCurrentSplit(split.id) }) { Text("Set as current") }
                                Spacer(Modifier.weight(1f))
                            }
                            TextButton(onClick = { onEdit(split.id) }) { Text("Edit") }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onEdit(null) }, Modifier.fillMaxWidth()) { Text("New split") }
                    OutlinedButton(onClick = { vm.addTemplate() }, Modifier.fillMaxWidth()) { Text("Add Push/Pull/Legs template") }
                }
            }
        }
    }
}

@Composable
fun SplitEditScreen(data: AppData, vm: AppViewModel, splitId: String?, onBack: () -> Unit) {
    val original = remember { data.split(splitId) ?: Split(name = "", days = listOf(SplitDay(name = "Day 1"))) }
    var split by remember { mutableStateOf(original) }
    var deloadText by remember { mutableStateOf(original.deloadEveryWeeks?.toString() ?: "") }
    val deloadEvery = deloadText.toIntOrNull()?.takeIf { it >= 2 }
    var pickerForDay by remember { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun setDay(i: Int, f: (SplitDay) -> SplitDay) {
        split = split.copy(days = split.days.mapIndexed { j, d -> if (j == i) f(d) else d })
    }

    ScreenScaffold(
        title = if (splitId == null) "New split" else "Edit split",
        onBack = onBack,
        actions = {
            if (splitId != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete split") }
            TextButton(
                enabled = split.name.isNotBlank(),
                onClick = { vm.upsertSplit(split.copy(deloadEveryWeeks = deloadText.toIntOrNull()?.takeIf { it >= 2 })); onBack() },
            ) { Text("Save") }
        },
    ) { mod ->
        LazyColumn(mod.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(
                    value = split.name,
                    onValueChange = { split = split.copy(name = it) },
                    label = { Text("Split name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                NumberField(
                    "Deload every N weeks (blank = off)",
                    deloadText,
                    { deloadText = it.take(2) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    (deloadEvery?.let { "${it - 1} training weeks, then a deload week. " } ?: "") +
                        "Star core lifts (★): if one makes no progress for 2 weeks, the deload comes early.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            itemsIndexed(split.days, key = { _, d -> d.id }) { i, day ->
                DayCard(
                    index = i,
                    day = day,
                    data = data,
                    isLast = i == split.days.lastIndex,
                    onChange = { nd -> setDay(i) { nd } },
                    onMove = { dir ->
                        val list = split.days.toMutableList()
                        val j = i + dir
                        if (j in list.indices) {
                            list[i] = list[j].also { list[j] = list[i] }
                            split = split.copy(days = list)
                        }
                    },
                    onRemove = { split = split.copy(days = split.days.filterIndexed { j, _ -> j != i }) },
                    onAddExercise = { pickerForDay = i },
                )
            }
            item {
                OutlinedButton(
                    onClick = { split = split.copy(days = split.days + SplitDay(name = "Day ${split.days.size + 1}")) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add day") }
                Spacer(Modifier.padding(24.dp))
            }
        }
    }

    pickerForDay?.let { dayIdx ->
        ExercisePickerDialog(
            title = "Add exercise",
            all = data.exercises,
            subtitle = { exerciseSummary(it) },
            onCreate = { name ->
                val ex = Exercise(name = name)
                vm.upsertExercise(ex)
                setDay(dayIdx) { it.copy(slots = it.slots + Slot(exerciseId = ex.id)) }
                pickerForDay = null
            },
            onPick = { ex ->
                setDay(dayIdx) { it.copy(slots = it.slots + Slot(exerciseId = ex.id)) }
                pickerForDay = null
            },
            onDismiss = { pickerForDay = null },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Delete split?", "\"${split.name}\" will be removed. Workout history is kept.", "Delete",
            onConfirm = { vm.deleteSplit(original.id); onBack() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DayCard(
    index: Int,
    day: SplitDay,
    data: AppData,
    isLast: Boolean,
    onChange: (SplitDay) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onAddExercise: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = day.name,
                    onValueChange = { onChange(day.copy(name = it)) },
                    label = { Text("Day ${index + 1}") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onMove(-1) }, enabled = index > 0) { Icon(Icons.Default.KeyboardArrowUp, "Move day up") }
                IconButton(onClick = { onMove(1) }, enabled = !isLast) { Icon(Icons.Default.KeyboardArrowDown, "Move day down") }
                IconButton(onClick = onRemove) { Icon(Icons.Default.Close, "Remove day") }
            }
            day.slots.forEachIndexed { si, slot ->
                val ex = data.exercise(slot.exerciseId)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        onChange(day.copy(slots = day.slots.map { if (it.id == slot.id) it.copy(core = !it.core) else it }))
                    }) {
                        if (slot.core) {
                            Icon(Icons.Default.Star, "Core lift", tint = MaterialTheme.colorScheme.primary)
                        } else {
                            Icon(Icons.Default.StarBorder, "Mark as core lift")
                        }
                    }
                    Text(ex?.name ?: "(deleted)", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { onChange(day.copy(slots = day.slots.filter { it.id != slot.id })) }) {
                        Icon(Icons.Default.Close, "Remove")
                    }
                }
                Row(Modifier.padding(start = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        onChange(day.copy(slots = day.slots.map { if (it.id == slot.id) it.copy(sets = maxOf(1, it.sets - 1)) else it }))
                    }) { Text("−", style = MaterialTheme.typography.titleLarge) }
                    Text("${slot.sets} sets", Modifier.width(56.dp))
                    IconButton(onClick = {
                        onChange(day.copy(slots = day.slots.map { if (it.id == slot.id) it.copy(sets = it.sets + 1) else it }))
                    }) { Text("+", style = MaterialTheme.typography.titleLarge) }
                    IconButton(onClick = {
                        if (si > 0) {
                            val l = day.slots.toMutableList()
                            l[si] = l[si - 1].also { l[si - 1] = l[si] }
                            onChange(day.copy(slots = l))
                        }
                    }, enabled = si > 0) { Icon(Icons.Default.KeyboardArrowUp, "Move up") }
                }
            }
            TextButton(onClick = onAddExercise) {
                Icon(Icons.Default.Add, null)
                Text("Add exercise")
            }
        }
    }
}
