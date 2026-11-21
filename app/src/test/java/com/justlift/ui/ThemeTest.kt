package com.justlift.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Every text/background pair the app actually uses must meet WCAG AA (4.5:1) in every theme. */
    @Test fun allThemesHaveReadableText() {
        val failures = AppTheme.entries.flatMap { t ->
            val c = t.colors
            listOf(
                "onSurface/surface" to contrast(c.onSurface, c.surface),
                "onSurfaceVariant/surface" to contrast(c.onSurfaceVariant, c.surface),
                "onSurface/surfaceContainerHigh" to contrast(c.onSurface, c.surfaceContainerHigh),
                "primary/background (text buttons)" to contrast(c.primary, c.background),
                "primary/surface (labels)" to contrast(c.primary, c.surface),
                "onPrimary/primary (buttons)" to contrast(c.onPrimary, c.primary),
                "onPrimaryContainer/primaryContainer (target card)" to contrast(c.onPrimaryContainer, c.primaryContainer),
                "onSecondaryContainer/secondaryContainer (banners)" to contrast(c.onSecondaryContainer, c.secondaryContainer),
            ).filter { it.second < 4.5 }.map { "${t.label} ${it.first}: %.2f".format(it.second) }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun unknownOrMissingThemeFallsBackToAmber() {
        assertEquals(AppTheme.AMBER, AppTheme.from(null))
        assertEquals(AppTheme.AMBER, AppTheme.from("NOT_A_THEME"))
        assertEquals(AppTheme.OCEAN, AppTheme.from("OCEAN"))
    }
}
