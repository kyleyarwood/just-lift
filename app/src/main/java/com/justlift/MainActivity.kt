package com.justlift

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.justlift.ui.ExerciseEditScreen
import com.justlift.ui.ExercisesScreen
import com.justlift.ui.HistoryScreen
import com.justlift.ui.HomeScreen
import com.justlift.ui.AppTheme
import com.justlift.ui.JustLiftTheme
import com.justlift.ui.PreviewScreen
import com.justlift.ui.VolumeScreen
import com.justlift.ui.SessionDetailScreen
import com.justlift.ui.SplitEditScreen
import com.justlift.ui.SplitsScreen
import com.justlift.ui.WorkoutScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface Screen {
    data object Home : Screen
    data object Splits : Screen
    data class SplitEdit(val id: String?) : Screen
    data object Exercises : Screen
    data class ExerciseEdit(val id: String?) : Screen
    data object Workout : Screen
    data class Preview(val dayIndex: Int) : Screen
    data object History : Screen
    data object Volume : Screen
    data class SessionDetail(val id: String) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: AppViewModel = viewModel()
            val data by vm.data.collectAsState()
            JustLiftTheme(AppTheme.from(data.theme)) {
                Surface(Modifier.fillMaxSize()) { App(vm) }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun App(vm: AppViewModel) {
    val data by vm.data.collectAsState()
    val context = LocalContext.current
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    fun go(s: Screen) = stack.add(s)
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    BackHandler(enabled = stack.size > 1) { back() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)!!.use { it.write(vm.exportJson().toByteArray()) }
            }.onSuccess { Toast.makeText(context, "Exported", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
            text.mapCatching { vm.importJson(it).getOrThrow() }
                .onSuccess { Toast.makeText(context, "Imported", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    when (val screen = stack.last()) {
        Screen.Home -> HomeScreen(
            data = data,
            vm = vm,
            onStartOrResume = { go(Screen.Workout) },
            onPreview = { go(Screen.Preview(it)) },
            onSplits = { go(Screen.Splits) },
            onExercises = { go(Screen.Exercises) },
            onHistory = { go(Screen.History) },
            onVolume = { go(Screen.Volume) },
            onExport = {
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportLauncher.launch("justlift-backup-$stamp.json")
            },
            onImport = { importLauncher.launch(arrayOf("application/json", "*/*")) },
        )
        Screen.Splits -> SplitsScreen(data, vm, onBack = ::back, onEdit = { go(Screen.SplitEdit(it)) })
        is Screen.SplitEdit -> SplitEditScreen(data, vm, screen.id, onBack = ::back)
        Screen.Exercises -> ExercisesScreen(data, vm, onBack = ::back, onEdit = { go(Screen.ExerciseEdit(it)) })
        is Screen.ExerciseEdit -> ExerciseEditScreen(data, vm, screen.id, onBack = ::back)
        Screen.Workout -> WorkoutScreen(data, vm, onBack = ::back)
        is Screen.Preview -> PreviewScreen(data, vm, screen.dayIndex, onBack = ::back, onStarted = {
            back()
            go(Screen.Workout)
        })
        Screen.Volume -> VolumeScreen(data, onBack = ::back, onExercises = { go(Screen.Exercises) })
        Screen.History -> HistoryScreen(data, onBack = ::back, onOpen = { go(Screen.SessionDetail(it)) })
        is Screen.SessionDetail -> SessionDetailScreen(data, vm, screen.id, onBack = ::back)
    }
}
