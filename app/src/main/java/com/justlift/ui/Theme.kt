package com.justlift.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppTheme(val label: String, val isLight: Boolean, val colors: ColorScheme) {
    AMBER(
        "Amber", false,
        darkColorScheme(
            primary = Color(0xFFFFB74D), onPrimary = Color(0xFF2A1800),
            primaryContainer = Color(0xFF5C3B00), onPrimaryContainer = Color(0xFFFFDDB3),
            secondaryContainer = Color(0xFF3A3530), onSecondaryContainer = Color(0xFFEDE0D4),
            background = Color(0xFF000000), surface = Color(0xFF121212),
            surfaceVariant = Color(0xFF1E1E1E), surfaceContainer = Color(0xFF1A1A1A), surfaceContainerHigh = Color(0xFF222222),
        ),
    ),
    LIGHT(
        "Light", true,
        lightColorScheme(
            primary = Color(0xFF8A4F00), onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFDDB8), onPrimaryContainer = Color(0xFF2C1600),
            secondaryContainer = Color(0xFFF1E0D0), onSecondaryContainer = Color(0xFF261A10),
            background = Color(0xFFFFFBF7), surface = Color(0xFFFFFBF7), onSurface = Color(0xFF201A15),
            surfaceVariant = Color(0xFFF0E5DA), onSurfaceVariant = Color(0xFF51443A),
            surfaceContainer = Color(0xFFF7EEE6), surfaceContainerHigh = Color(0xFFF1E7DE),
        ),
    ),
    OCEAN(
        "Ocean", false,
        darkColorScheme(
            primary = Color(0xFF4FC3F7), onPrimary = Color(0xFF00263A),
            primaryContainer = Color(0xFF004D6B), onPrimaryContainer = Color(0xFFC7E7FF),
            secondaryContainer = Color(0xFF1F3540), onSecondaryContainer = Color(0xFFD3E5EF),
            background = Color(0xFF06121A), surface = Color(0xFF0C1B24),
            surfaceVariant = Color(0xFF16262F), surfaceContainer = Color(0xFF10212A), surfaceContainerHigh = Color(0xFF182A34),
        ),
    ),
    FOREST(
        "Forest", false,
        darkColorScheme(
            primary = Color(0xFF81C784), onPrimary = Color(0xFF0B3010),
            primaryContainer = Color(0xFF1E4D24), onPrimaryContainer = Color(0xFFC8EFC8),
            secondaryContainer = Color(0xFF26352A), onSecondaryContainer = Color(0xFFD7E8D8),
            background = Color(0xFF08120A), surface = Color(0xFF0F1B11),
            surfaceVariant = Color(0xFF19261B), surfaceContainer = Color(0xFF132015), surfaceContainerHigh = Color(0xFF1B2A1D),
        ),
    ),
    GRAPE(
        "Grape", false,
        darkColorScheme(
            primary = Color(0xFFD1A3FF), onPrimary = Color(0xFF3A0A5C),
            primaryContainer = Color(0xFF55267A), onPrimaryContainer = Color(0xFFF1DBFF),
            secondaryContainer = Color(0xFF352A3E), onSecondaryContainer = Color(0xFFEBDDF2),
            background = Color(0xFF100A16), surface = Color(0xFF1A1221),
            surfaceVariant = Color(0xFF251C2E), surfaceContainer = Color(0xFF1E1626), surfaceContainerHigh = Color(0xFF281E31),
        ),
    ),
    EMBER(
        "Ember", false,
        darkColorScheme(
            primary = Color(0xFFFF8A80), onPrimary = Color(0xFF4A0B07),
            primaryContainer = Color(0xFF7A1F1A), onPrimaryContainer = Color(0xFFFFDAD5),
            secondaryContainer = Color(0xFF3D2725), onSecondaryContainer = Color(0xFFF2DEDB),
            background = Color(0xFF140909), surface = Color(0xFF1E1110),
            surfaceVariant = Color(0xFF2A1B1A), surfaceContainer = Color(0xFF231514), surfaceContainerHigh = Color(0xFF2D1D1C),
        ),
    ),
    ;

    companion object {
        /** Saved name -> theme; anything unknown (or nothing saved) falls back to the original amber. */
        fun from(name: String?): AppTheme = entries.firstOrNull { it.name == name } ?: AMBER
    }
}

@Composable
fun JustLiftTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = theme.colors.surface.toArgb()
            window.navigationBarColor = theme.colors.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = theme.isLight
                isAppearanceLightNavigationBars = theme.isLight
            }
        }
    }
    MaterialTheme(colorScheme = theme.colors, content = content)
}

/** Tapping a theme applies it immediately, so the app behind the dialog is the preview. */
@Composable
fun ThemeDialog(current: AppTheme, onPick: (AppTheme) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme") },
        text = {
            Column {
                AppTheme.entries.forEach { t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = t == current, role = Role.RadioButton, onClick = { onPick(t) })
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Swatch: the theme's background with its accent on top.
                        Box(
                            Modifier
                                .size(36.dp)
                                .background(t.colors.surface, CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(16.dp).background(t.colors.primary, CircleShape),
                            )
                        }
                        Text(
                            t.label,
                            modifier = Modifier.weight(1f).padding(start = 16.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        RadioButton(selected = t == current, onClick = null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
