package com.justlift.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.justlift.AppData
import com.justlift.AppViewModel
import com.justlift.EquipmentGuess

/** "📍 My gym ▾" on the home screen: switch, add or rename gyms. */
@Composable
fun GymPicker(data: AppData, vm: AppViewModel) {
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }) {
            Icon(Icons.Default.Place, null)
            Text(" ${data.currentGym.name} ▾")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            data.gymList.forEach { g ->
                DropdownMenuItem(
                    text = { Text((if (g.id == data.currentGym.id) "✓ " else "    ") + g.name) },
                    onClick = { menu = false; vm.switchGym(g.id) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Add a gym…") }, onClick = { menu = false; adding = true })
            DropdownMenuItem(text = { Text("Rename ${data.currentGym.name}…") }, onClick = { menu = false; renaming = true })
        }
    }
    if (adding) AddGymDialog(data, onAdd = { name, machines -> vm.addGym(name, machines); adding = false }, onDismiss = { adding = false })
    if (renaming) {
        var name by remember { mutableStateOf(data.currentGym.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename gym") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { vm.renameGym(data.currentGym.id, name.trim()); renaming = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AddGymDialog(data: AppData, onAdd: (String, Set<String>) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var machines by remember {
        mutableStateOf(data.exercises.filter { it.equipmentVaries || EquipmentGuess.varies(it.name) }.map { it.id }.toSet())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a gym") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Gym name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(
                    "Which exercises use machines or cables? Their weights won't carry over, so the first time at the new gym " +
                        "you'll find the weight by feel. Free weights keep progressing as normal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(data.exercises.sortedBy { it.name.lowercase() }, key = { it.id }) { ex ->
                        val checked = ex.id in machines
                        Row(
                            Modifier.fillMaxWidth().clickable { machines = if (checked) machines - ex.id else machines + ex.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { machines = if (checked) machines - ex.id else machines + ex.id })
                            Text(ex.name)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onAdd(name.trim(), machines) }) { Text("Add & switch") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
