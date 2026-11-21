package com.justlift.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.justlift.AppData
import com.justlift.AppViewModel
import com.justlift.Planner
import com.justlift.fmt

/** Read-only look at what Start lift would give you today, without starting a workout. */
@Composable
fun PreviewScreen(data: AppData, vm: AppViewModel, dayIndex: Int, onBack: () -> Unit, onStarted: () -> Unit) {
    val split = data.currentSplit
    val plan = split?.let { Planner.planDay(data, it, dayIndex) }
    ScreenScaffold(plan?.dayName?.let { "Preview: $it" } ?: "Preview", onBack) { mod ->
        if (plan == null) {
            Text("Nothing to preview.", mod.padding(16.dp))
            return@ScreenScaffold
        }
        LazyColumn(mod.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (plan.deload) {
                item {
                    Text(
                        "Deload: half the sets, ~90% weight, stop with 3+ reps left.",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            items(plan.entries) { e ->
                val ex = data.exercise(e.exerciseId) ?: return@items
                val t = e.target
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(ex.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            (t.weight?.let { "${fmt(it)} lb" } ?: "Pick a weight") + " × " + t.planText(e.plannedSets) +
                                "  ·  ${e.plannedSets} sets",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(t.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                BigButton(if (plan.deload) "Start deload lift" else "Start lift") {
                    vm.startWorkout(dayIndex)
                    onStarted()
                }
            }
        }
    }
}
