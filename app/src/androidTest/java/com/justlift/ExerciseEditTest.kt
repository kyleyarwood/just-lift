package com.justlift

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justlift.ui.ExerciseEditScreen
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ExerciseEditTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var vm: AppViewModel

    @Before fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        File(app.filesDir, "data.json").delete()
        vm = AppViewModel(app)
    }

    /** Regression: editing the rep range of an existing exercise was silently discarded on save. */
    @Test fun editedRepRangeIsSaved() {
        vm.upsertExercise(Exercise(id = "calf", name = "Calf Raise", minReps = 1, maxReps = 20))
        compose.setContent {
            val data by vm.data.collectAsState()
            ExerciseEditScreen(data, vm, "calf", onBack = {})
        }
        compose.onNodeWithText("Min reps").performTextReplacement("10")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()

        val saved = vm.data.value.exercise("calf")!!
        assertEquals(10, saved.minReps)
        assertEquals(20, saved.maxReps)
    }

    @Test fun separateTargetsPerDayToggleIsSaved() {
        vm.upsertExercise(Exercise(id = "ohp", name = "Overhead Press"))
        compose.setContent {
            val data by vm.data.collectAsState()
            ExerciseEditScreen(data, vm, "ohp", onBack = {})
        }
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()

        assertEquals(true, vm.data.value.exercise("ohp")!!.separateTargetsPerDay)
    }
}
