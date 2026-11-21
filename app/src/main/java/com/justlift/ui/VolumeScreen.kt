package com.justlift.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.justlift.AppData
import com.justlift.Muscle
import com.justlift.Volume
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Bars are scaled to this many sets; anything above runs to the end of the track. */
private const val SCALE_MAX = 25.0

@Composable
fun VolumeScreen(data: AppData, onBack: () -> Unit, onExercises: () -> Unit) {
    var weeksBack by remember { mutableIntStateOf(0) }
    val now = remember { System.currentTimeMillis() }
    val end = now - weeksBack * Volume.WEEK_MS
    val week = Volume.week(data, end)
    val muscles = Volume.relevantMuscles(data, week).sortedByDescending { week.sets[it] ?: 0.0 }
    val fmtDay = SimpleDateFormat("MMM d", Locale.US)

    ScreenScaffold("Weekly volume", onBack) { mod ->
        LazyColumn(mod.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { weeksBack++ }) { Text("‹ Earlier") }
                    Text(
                        if (weeksBack == 0) "Last 7 days" else "${fmtDay.format(Date(end - Volume.WEEK_MS))} – ${fmtDay.format(Date(end - 1))}",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(onClick = { weeksBack-- }, enabled = weeksBack > 0) { Text("Later ›") }
                }
                Text(
                    "Sets per muscle: 1 for the main muscle, ½ for each secondary. 10–20 sets a week (shaded) is a common " +
                        "guideline for growth; what you recover from is individual." + if (week.deload) " This week included a deload." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (week.untaggedSets > 0) {
                    TextButton(onClick = onExercises) {
                        Text("${week.untaggedSets} sets aren't counted: some exercises have no muscles set. Fix in Exercises ›")
                    }
                }
            }
            if (muscles.isEmpty()) {
                item { Text("No sets logged in this week.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(muscles, key = { it.name }) { m -> MuscleRow(m, week.sets[m] ?: 0.0) }

            if (weeksBack == 0) {
                val insights = muscles.map { Volume.insight(data, it, now) }.filter { it.trend != Volume.Trend.NOT_ENOUGH_DATA }
                if (insights.isNotEmpty()) {
                    item { SectionLabel("Volume vs. progress (last ${Volume.TREND_WEEKS} weeks)") }
                    items(insights, key = { "i" + it.muscle.name }) { i ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(i.muscle.label, fontWeight = FontWeight.SemiBold)
                                Text(i.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item {
                        Text(
                            "Based on estimated strength for exercises where this is the main muscle. It's a hint, not a diagnosis: " +
                                "sleep, stress and exercise order matter too.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MuscleRow(muscle: Muscle, sets: Double) {
    val level = Volume.level(sets)
    val setsText = if (sets % 1.0 == 0.0) "${sets.toInt()}" else "%.1f".format(sets)
    Column(Modifier.semantics { contentDescription = "${muscle.label}: $setsText sets, ${level.label}" }) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(muscle.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text("$setsText sets", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "  ${level.symbol} ${level.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(76.dp),
            )
        }
        // Track with the 10–20 guideline band shaded, and a single-hue bar for this week's sets.
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .height(10.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)),
        ) {
            val w = maxWidth
            Box(
                Modifier
                    .offset(x = w * (Volume.LOW_BELOW / SCALE_MAX).toFloat())
                    .width(w * ((Volume.HIGH_ABOVE - Volume.LOW_BELOW) / SCALE_MAX).toFloat())
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
            )
            Box(
                Modifier
                    .width(w * (sets / SCALE_MAX).coerceIn(0.0, 1.0).toFloat())
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
            )
        }
    }
}
