package io.github.linuxpilot.drobe

import org.junit.Assert.assertEquals
import org.junit.Test

class HarmonyTest {
    private fun hsl(h: Float, s: Float, l: Float) = floatArrayOf(h, s, l)
    private val white = hsl(0f, 0f, 0.97f)
    private val navy = hsl(220f, 0.6f, 0.2f)
    private val red = hsl(0f, 0.8f, 0.5f)
    private val green = hsl(120f, 0.8f, 0.5f)

    @Test
    fun specTable() {
        assertEquals(95, score(white, navy).first)
        assertEquals(90, score(white, red).first)
        assertEquals(70, score(white, white).first)
        assertEquals(75, score(hsl(350f, 0.8f, 0.5f), hsl(20f, 0.8f, 0.5f)).first)
        assertEquals(60, score(red, green).first)
        assertEquals(35, score(red, hsl(90f, 0.8f, 0.5f)).first)
    }

    @Test
    fun hueDistanceWraps() {
        assertEquals(30f, hueDistance(350f, 20f), 0.001f)
        assertEquals(180f, hueDistance(0f, 180f), 0.001f)
    }
}
