package ru.nya.nyeios

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.ui.theme.UiPreferencesManager
import kotlin.math.roundToInt

class UiPreferencesManagerTest {

    private fun channels(color: Color): IntArray {
        val argb = color.toArgb()
        return intArrayOf(
            (argb ushr 24) and 0xFF,
            (argb ushr 16) and 0xFF,
            (argb ushr 8) and 0xFF,
            argb and 0xFF
        )
    }

    @Test
    fun `border color unchanged when contrast is off`() {
        val color = Color(0xFF9A9280)
        assertEquals(color, UiPreferencesManager.emphasizedBorderColor(color, emphasized = false, darkTheme = false))
        assertEquals(color, UiPreferencesManager.emphasizedBorderColor(color, emphasized = false, darkTheme = true))
    }

    @Test
    fun `border color darkens in light themes`() {
        val color = Color(0xFF9A9280) // NierBorderLight (Regular)
        val emphasized = UiPreferencesManager.emphasizedBorderColor(color, emphasized = true, darkTheme = false)
        val before = channels(color)
        val after = channels(emphasized)

        assertEquals((before[1] * 0.55f).roundToInt(), after[1])
        assertEquals((before[2] * 0.55f).roundToInt(), after[2])
        assertEquals((before[3] * 0.55f).roundToInt(), after[3])
        assertEquals(before[0], after[0])
        assertTrue("emphasized border must be darker than the original", after[1] < before[1])
    }

    @Test
    fun `border color lightens and densifies in dark themes`() {
        val color = Color(0x1A443D32) // полупрозрачная тёмная кромка
        val emphasized = UiPreferencesManager.emphasizedBorderColor(color, emphasized = true, darkTheme = true)
        val before = channels(color)
        val after = channels(emphasized)

        assertEquals(before[1] + ((255 - before[1]) * 0.30f).roundToInt(), after[1])
        assertEquals((before[0] * 1.6f).roundToInt(), after[0])
        assertTrue("emphasized border must be lighter than the original", after[1] > before[1])
    }

    @Test
    fun `border color alpha is capped at fully opaque`() {
        val color = Color(0xE6443D32)
        val emphasized = UiPreferencesManager.emphasizedBorderColor(color, emphasized = true, darkTheme = true)

        assertEquals(255, channels(emphasized)[0])
    }
}
