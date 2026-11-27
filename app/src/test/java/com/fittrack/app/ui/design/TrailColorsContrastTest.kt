package com.fittrack.app.ui.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailColorsContrastTest {
    private val colors = TrailColors()

    @Test
    fun mutedTextMeetsContrastOnEverySurface() {
        assertTrue("muted on background", contrast(colors.muted, colors.background) >= MINIMUM_CONTRAST)
        assertTrue("muted on surface", contrast(colors.muted, colors.surface) >= MINIMUM_CONTRAST)
    }

    @Test
    fun warningTextMeetsContrastOnEverySurface() {
        assertTrue("warning on background", contrast(colors.warning, colors.background) >= MINIMUM_CONTRAST)
        assertTrue("warning on surface", contrast(colors.warning, colors.surface) >= MINIMUM_CONTRAST)
    }

    @Test
    fun bodyTextMeetsContrastOnEverySurface() {
        assertTrue("ink on background", contrast(colors.ink, colors.background) >= MINIMUM_CONTRAST)
        assertTrue("ink on surface", contrast(colors.ink, colors.surface) >= MINIMUM_CONTRAST)
        assertTrue("inkSoft on background", contrast(colors.inkSoft, colors.background) >= MINIMUM_CONTRAST)
        assertTrue("inkSoft on surface", contrast(colors.inkSoft, colors.surface) >= MINIMUM_CONTRAST)
    }

    @Test
    fun labelOnAccentMeetsContrast() {
        assertTrue("onAccent on accent", contrast(colors.onAccent, colors.accent) >= MINIMUM_CONTRAST)
    }

    private fun contrast(foreground: Color, background: Color): Double {
        val lighter = maxOf(luminance(foreground), luminance(background))
        val darker = minOf(luminance(foreground), luminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(color: Color): Double =
        0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)

    private fun channel(value: Float): Double {
        val component = value.toDouble()
        return if (component <= 0.03928) {
            component / 12.92
        } else {
            Math.pow((component + 0.055) / 1.055, 2.4)
        }
    }

    private companion object {
        const val MINIMUM_CONTRAST = 4.5
    }
}
