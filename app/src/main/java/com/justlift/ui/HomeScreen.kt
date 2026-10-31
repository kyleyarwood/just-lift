package com.justlift.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.justlift.AppData
import com.justlift.AppViewModel

@Composable
fun HomeScreen(
    data: AppData,
    vm: AppViewModel,
    onStartOrResume: () -> Unit,
    onSplits: () -> Unit,
    onExercises: () -> Unit,
    onHistory: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    ScreenScaffold(
        title = "Just Lift",
        onBack = null,
        actions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Export backup") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(text = { Text("Import backup") }, onClick = { menu = false; onImport() })
                }
            }
        },
    ) { mod ->
        Column(
            mod
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val active = data.activeSession
            val split = data.currentSplit
            when {
                active != null -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Workout in progress", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(active.dayName, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        val done = active.entries.count { it.sets.size >= it.plannedSets }
                        Text("$done of ${active.entries.size} exercises done")
                        Spacer(Modifier.height(16.dp))
                        BigButton("Resume lift", onStartOrResume)
                    }
                }
                split == null || split.days.isEmpty() -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("No split yet", style = MaterialTheme.typography.headlineSmall)
                        Text("Create your own split, or start from a Push/Pull/Legs template (with alternates already linked) and edit it.")
                        Button(onClick = onSplits, Modifier.fillMaxWidth()) { Text("Create a split") }
                        OutlinedButton(onClick = { vm.addTemplate() }, Modifier.fillMaxWidth()) { Text("Use Push/Pull/Legs template") }
                    }
                }
                else -> Card(Modifier.fillMaxWidth()) {
                    var pickDay by remember { mutableStateOf(false) }
                    val dayIndex = split.nextDayIndex.coerceIn(0, split.days.size - 1)
                    val day = split.days[dayIndex]
                    Column(Modifier.padding(20.dp)) {
                        Text(split.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Day ${dayIndex + 1} of ${split.days.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(day.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("${day.slots.size} exercises")
                        Box {
                            TextButton(onClick = { pickDay = true }) { Text("Do a different day") }
                            DropdownMenu(expanded = pickDay, onDismissRequest = { pickDay = false }) {
                                split.days.forEachIndexed { i, d ->
                                    DropdownMenuItem(
                                        text = { Text("Day ${i + 1}: ${d.name}") },
                                        onClick = { pickDay = false; vm.upsertSplit(split.copy(nextDayIndex = i)) },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        BigButton("Start lift") {
                            vm.startWorkout(dayIndex)
                            onStartOrResume()
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onSplits, Modifier.weight(1f)) { Text("Splits") }
                OutlinedButton(onClick = onExercises, Modifier.weight(1f)) { Text("Exercises") }
                OutlinedButton(onClick = onHistory, Modifier.weight(1f)) { Text("History") }
            }

            val last = data.sessions.lastOrNull()
            if (last != null) {
                Text(
                    "Last workout: ${last.dayName}, ${relativeDay(last.startedAt)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(64.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

fun relativeDay(time: Long): String {
    val days = ((System.currentTimeMillis() - time) / com.justlift.Progression.DAY_MS).toInt()
    return when (days) {
        0 -> "today"
        1 -> "yesterday"
        else -> "$days days ago"
    }
}
