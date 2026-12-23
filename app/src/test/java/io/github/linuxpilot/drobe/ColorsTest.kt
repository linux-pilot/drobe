package io.github.linuxpilot.drobe

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorsTest {
    private fun argb(rgb: Int) = 0xFF000000.toInt() or rgb

    @Test
    fun shadesGetTheirOwnNames() {
        mapOf(
            0x556B2F to "Dark olive green", 0x50652E to "Dark olive green", 0x4A5422 to "Army green",
            0x2F8F40 to "Green", 0x103C1E to "Dark green", 0xA0AD8A to "Sage",
            0x3A3C3E to "Charcoal", 0x585858 to "Dark gray", 0x7E8082 to "Gray", 0xC0C0C0 to "Light gray",
            0x000000 to "Black", 0xFFFFFF to "White", 0x1A2446 to "Navy", 0xD01818 to "Red",
        ).forEach { (rgb, name) -> assertEquals(Integer.toHexString(rgb), name, colorName(argb(rgb))) }
    }

    @Test
    fun dominantColorMergesFoldsAndIgnoresPrints() {
        // One fabric in 3 light levels (none a majority alone), with a big white print.
        val fabric = listOf(0x556B2F, 0x4C612A, 0x5F7536).flatMap { c -> List(250) { argb(c) } }
        val print = List(280) { argb(0xFFFFFF) }
        assertEquals("Dark olive green", colorName(dominantColor((fabric + print).toIntArray())))
        assertEquals(argb(0x123456), dominantColor(intArrayOf(argb(0x123456))))
    }

    @Test
    fun typedNamesMatchDespiteSpelling() {
        assertEquals("Dark olive green", knownColor("  dark OLIVE-green ")?.name)
        assertEquals("Light gray", knownColor("light grey")?.name)
        assertNull(knownColor("dark lime green"))
    }

    @Test
    fun cutOutKeepsSubjectAndDropsTheRest() {
        // 100x100, subject at x 30..59, y 20..69; faint halo everywhere else.
        val confidence = FloatArray(100 * 100) { if (it % 100 in 30..59 && it / 100 in 20..69) 0.95f else 0.2f }
        val pixels = IntArray(100 * 100) { argb(0x336699) }
        assertArrayEquals(intArrayOf(28, 18, 62, 72), cutOut(pixels, confidence, 100, 100))
        assertEquals(argb(0x336699), pixels[40 * 100 + 40])
        assertTrue(pixels[0] ushr 24 == 0)
        assertNull(cutOut(IntArray(100 * 100), FloatArray(100 * 100), 100, 100))
    }
}
