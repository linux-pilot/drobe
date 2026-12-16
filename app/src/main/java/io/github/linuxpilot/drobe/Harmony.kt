package io.github.linuxpilot.drobe

import kotlin.math.abs
import kotlin.math.min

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
