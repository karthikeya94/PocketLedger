package com.tallyra.ledger

import com.tallyra.ledger.domain.model.AppColorPalette
import com.tallyra.ledger.ui.theme.chartPaletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class ChartPaletteContrastTest {

    private fun hueOf(r: Float, g: Float, b: Float): Float {
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin
        if (delta == 0f) return 0f
        val h = when (cMax) {
            r -> ((g - b) / delta) % 6f
            g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        } * 60f
        return if (h < 0f) h + 360f else h
    }

    @Test
    fun `every app color palette provides 10 distinct hues with strong contrast between adjacent slices`() {
        for (palette in AppColorPalette.entries) {
            val colors = chartPaletteFor(palette)
            assertEquals("Expected 10 colors for $palette", 10, colors.size)
            assertEquals("Colors should be unique for $palette", 10, colors.toSet().size)

            val hues = colors.map { c -> hueOf(c.red, c.green, c.blue) }

            // First 6 slices should have strongly separated hues (circular distance >= 45°)
            for (i in 0 until 5) {
                val diff = abs(hues[i] - hues[i + 1])
                val circularDiff = min(diff, 360f - diff)
                assertTrue(
                    "Adjacent slices $i and ${i + 1} in $palette are too close (hue diff=$circularDiff°)",
                    circularDiff >= 45f
                )
            }
        }
    }
}
