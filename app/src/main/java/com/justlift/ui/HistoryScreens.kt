package com.justlift.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.justlift.Deload
import com.justlift.Exercise
import com.justlift.Progression
import com.justlift.fmt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("EEE MMM d, h:mm a", Locale.US)

@Composable
fun HistoryScreen(data: AppData, onBack: () -> Unit, onOpen: (String) -> Unit) {
    ScreenScaffold("History", onBack) { mod ->
        if (data.sessions.isEmpty()) {
            Text("No workouts yet.", mod.padding(16.dp))
            return@ScreenScaffold
        }
        LazyColumn(mod.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(data.sessions.reversed(), key = { it.id }) { s ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(s.id) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(s.dayName + if (s.deload) " · Deload" else "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(dateFmt.format(Date(s.startedAt)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val names = s.entries.filter { !it.skipped }.mapNotNull { data.exercise(it.exerciseId)?.name }
                        Text(names.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun SessionDetailScreen(data: AppData, vm: AppViewModel, id: String, onBack: () -> Unit) {
    val s = data.sessions.firstOrNull { it.id == id }
    var confirm by remember { mutableStateOf(false) }
    ScreenScaffold(
        s?.dayName ?: "Workout",
        onBack,
        actions = { IconButton(onClick = { confirm = true }) { Icon(Icons.Default.Delete, "Delete workout") } },
    ) { mod ->
        if (s == null) return@ScreenScaffold
        val deload = data.split(s.splitId)?.let { Deload.status(data, it) !is Deload.Status.Training } ?: false
        LazyColumn(mod.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val mins = s.endedAt?.let { (it - s.startedAt) / 60000 }
                Text(dateFmt.format(Date(s.startedAt)) + (mins?.let { " · $it min" } ?: ""), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(s.entries) { e ->
                Column {
                    val name = data.exercise(e.exerciseId)?.name ?: "(deleted exercise)"
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    e.replacedExerciseId?.let { data.exercise(it) }?.let {
                        Text("instead of ${it.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (e.skipped) {
                        Text("Skipped", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(
                            "Target ${e.target.weight?.let { fmt(it) } ?: "?"} × ${e.target.planText(e.plannedSets)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(e.sets.joinToString("   ") { "${fmt(it.weight)}×${it.reps}" + (it.rir?.let { r -> " @$r" } ?: "") })
                    }
                    data.exercise(e.exerciseId)?.let { ex -> NextTime(data, ex, e.slotId, deload) }
                }
            }
        }
    }
    if (confirm && s != null) {
        ConfirmDialog(
            "Delete this workout?", "It will no longer count toward progression.", "Delete",
            onConfirm = { vm.deleteSession(s.id); onBack() },
            onDismiss = { confirm = false },
        )
    }
}

/**
 * Target for the next time this exercise comes up, on any day or split.
 * Progression is per exercise, so this reflects the most recent session of it, not necessarily this one.
 */
@Composable
private fun NextTime(data: AppData, ex: Exercise, slotId: String, deload: Boolean) {
    val t = Progression.target(data, ex, slotId)
    val last = Progression.historyFor(data, ex, slotId).lastOrNull()
    Column(Modifier.padding(top = 6.dp)) {
        Text(
            "Next time: " + (t.weight?.let { "${fmt(it)} lb × ${t.planText(t.setReps.size.coerceAtLeast(1))}" } ?: "you pick the weight (${t.reps} reps)"),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Text(t.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (last != null) {
            Text(
                "Based on your latest ${ex.name}: ${dateFmt.format(Date(last.time))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (deload) {
            val d = Deload.deloadTarget(ex, t)
            Text(
                "Deload week: " + (d.weight?.let { "${fmt(it)} lb × ${d.reps}" } ?: "${d.reps} reps") + ", half the sets",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
