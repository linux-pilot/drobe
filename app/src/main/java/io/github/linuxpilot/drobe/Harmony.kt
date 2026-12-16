package io.github.linuxpilot.drobe

import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

// HSL as the platform gives it (ColorUtils.colorToHSL): [H 0..360, S 0..1, L 0..1].

fun isNeutral(c: FloatArray): Boolean {
    val (h, s, l) = c
    return l < 0.18f || l > 0.85f || s < 0.15f ||
        (h in 200f..250f && l < 0.35f) ||        // navy
        (h in 200f..230f && s < 0.55f) ||        // denim
        (h in 25f..55f && s < 0.50f && l > 0.50f) // beige / khaki
}

/** Shortest distance on the hue circle, 0..180. */
fun hueDistance(a: Float, b: Float): Float {
    val d = abs(a - b) % 360f
    return min(d, 360f - d)
}

/** Harmony score of a top and a bottom, with the reason shown to the user. First matching rule wins. */
fun score(top: FloatArray, bottom: FloatArray): Pair<Int, String> {
    val nTop = isNeutral(top)
    val nBottom = isNeutral(bottom)
    val d = hueDistance(top[0], bottom[0])
    val dL = abs(top[2] - bottom[2])
    return when {
        nTop && nBottom && dL >= 0.30f -> 95 to "Classic contrast"
        nTop && nBottom -> 70 to "Soft neutral"
        (nTop || nBottom) && dL >= 0.30f -> 90 to "Neutral base, strong contrast"
        nTop || nBottom -> 80 to "Neutral base"
        d <= 15f && dL >= 0.20f -> 85 to "One color, two shades"
        d <= 15f -> 50 to "Too similar"
        d <= 45f -> 75 to "Neighbor colors"
        d >= 150f -> 70 to "Opposite colors"
        d >= 105f -> 60 to "Bold mix"
        else -> 35 to "Colors can clash"
    }
}

/** Plain color name shown next to every swatch. */
fun colorName(c: FloatArray): String {
    val (h, s, l) = c
    return when {
        l < 0.15f -> "Black"
        l > 0.88f -> "White"
        s < 0.12f -> if (l < 0.4f) "Dark gray" else "Gray"
        h in 200f..250f && l < 0.35f -> "Navy"
        h in 25f..55f && s < 0.50f && l > 0.50f -> "Beige"
        h in 200f..230f && s < 0.55f -> "Denim"
        h in 10f..45f && l < 0.40f -> "Brown"
        h < 15f || h >= 335f -> if (l > 0.70f) "Pink" else "Red"
        h < 40f -> "Orange"
        h < 65f -> "Yellow"
        h < 165f -> "Green"
        h < 195f -> "Teal"
        h < 255f -> "Blue"
        h < 290f -> "Purple"
        else -> "Pink"
    }
}

data class Suggestion(val top: Item, val bottom: Item, val shoes: Item?, val score: Int, val reason: String)

/**
 * Ranked outfits for [today] (epoch day). Pairs worn in the last 7 days are skipped unless nothing is left,
 * items worn yesterday lose 10 each, and ties are shuffled with the date as seed so the list holds all day.
 * Empty when there is no top or no bottom.
 */
fun suggest(items: List<Item>, logs: List<WearLog>, today: Long, hsl: (Int) -> FloatArray): List<Suggestion> {
    val tops = items.filter { it.category == Category.TOP }
    val bottoms = items.filter { it.category == Category.BOTTOM }
    val shoes = items.filter { it.category == Category.SHOES }
    val all = tops.flatMap { t -> bottoms.map { b -> t to b } }
    val recent = logs.filter { it.date in today - 7 until today }.map { it.topId to it.bottomId }.toSet()
    val bestShoes = bottoms.associateWith { b -> shoes.maxByOrNull { score(hsl(it.colorArgb), hsl(b.colorArgb)).first } }
    val yesterday = logs.find { it.date == today - 1 }?.let { setOfNotNull(it.topId, it.bottomId, it.shoesId) }.orEmpty()
    return all.filter { (t, b) -> t.id to b.id !in recent }.ifEmpty { all }
        .map { (t, b) ->
            val (points, reason) = score(hsl(t.colorArgb), hsl(b.colorArgb))
            val penalty = 10 * listOf(t.id, b.id).count { it in yesterday }
            Suggestion(t, b, bestShoes[b], points - penalty, reason)
        }
        .shuffled(Random(today))
        .sortedByDescending { it.score } // stable sort keeps the date-seeded order for ties
}
