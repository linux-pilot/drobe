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

    // Suggestions: colorArgb is only a key into this fake HSL table.
    private val table = mapOf(1 to white, 2 to navy, 3 to red, 4 to green)
    private fun item(id: Long, c: Category, color: Int) = Item(id, "", c, color, 0)
    private val day = 20_000L

    @Test
    fun wornPairDoesNotComeBackNextDay() {
        val items = listOf(item(1, Category.TOP, 2), item(2, Category.TOP, 3), item(3, Category.BOTTOM, 1))
        val logs = listOf(WearLog(1, topId = 1, bottomId = 3, shoesId = null, date = day))
        val next = suggest(items, logs, day + 1, table::getValue)
        assertEquals(listOf(2L), next.map { it.top.id })
        assertEquals(90 - 10, next.single().score) // red + white, white worn yesterday
    }

    @Test
    fun filterIsIgnoredWhenNothingIsLeftAndPenaltyApplies() {
        val items = listOf(item(1, Category.TOP, 1), item(3, Category.BOTTOM, 2))
        val logs = listOf(WearLog(1, topId = 1, bottomId = 3, shoesId = null, date = day))
        assertEquals(95 - 20, suggest(items, logs, day + 1, table::getValue).single().score)
        assertEquals(95, suggest(items, logs, day + 8, table::getValue).single().score) // 8 days later: no filter, no penalty
    }

    @Test
    fun bestShoesAgainstBottomAndStableForTheDay() {
        val items = listOf(
            item(1, Category.TOP, 1), item(2, Category.TOP, 1), item(3, Category.BOTTOM, 3),
            item(4, Category.SHOES, 1), item(5, Category.SHOES, 4),
        )
        val list = suggest(items, emptyList(), day, table::getValue)
        assertEquals(4L, list.first().shoes?.id) // white (90) beats green (60) against red
        assertEquals(list, suggest(items, emptyList(), day, table::getValue))
    }

    @Test
    fun noBottomMeansNoSuggestion() {
        assertEquals(emptyList<Suggestion>(), suggest(listOf(item(1, Category.TOP, 1)), emptyList(), day, table::getValue))
    }
}
