package io.github.linuxpilot.drobe

import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.pow

/** Color names people use for clothes, with a typical shade as it looks in a photo. */
private val NAMED: Map<String, Int> = mapOf(
    "Black" to 0x151515, "Charcoal" to 0x383A3D, "Dark gray" to 0x555555, "Gray" to 0x808080, "Light gray" to 0xBDBDBD,
    "White" to 0xF8F8F8, "Off-white" to 0xEFEBE0, "Cream" to 0xFBF0CF, "Beige" to 0xDCCDB0, "Khaki" to 0xBDAB83,
    "Camel" to 0xC19A6B, "Taupe" to 0x8B7E74, "Light brown" to 0x9C6B43, "Brown" to 0x6F4528, "Dark brown" to 0x42291C,
    "Rust" to 0xA8431A, "Terracotta" to 0xC8694A, "Burgundy" to 0x6D1526, "Dark red" to 0x8F1414, "Red" to 0xD21F26,
    "Coral" to 0xF7775E, "Peach" to 0xFBC9A5, "Burnt orange" to 0xC4581B, "Orange" to 0xF07F1A,
    "Mustard" to 0xD3A326, "Yellow" to 0xF7DC2F, "Pale yellow" to 0xFAF0A0,
    "Olive" to 0x808033, "Olive drab" to 0x6B8E23, "Dark olive green" to 0x556B2F, "Army green" to 0x4B5320, "Dark olive" to 0x3D3F26,
    "Sage" to 0x9CAA86, "Moss green" to 0x7C8A4E, "Gray green" to 0x6B7A66, "Lime" to 0xB5E03A, "Light green" to 0x98D68C, "Mint" to 0xB5E6CB,
    "Green" to 0x2E8B3D, "Bright green" to 0x22C03C, "Forest green" to 0x2A5A30, "Dark green" to 0x12401F, "Bottle green" to 0x0B3B2E,
    "Emerald" to 0x0E9A66, "Sea green" to 0x4E9C81,
    "Teal" to 0x117C7C, "Dark teal" to 0x0E4A50, "Turquoise" to 0x3CCFC4, "Sky blue" to 0x7CC4EE, "Light blue" to 0xB4D0E7,
    "Blue" to 0x2962C8, "Royal blue" to 0x2438B8, "Steel blue" to 0x4F81AC, "Denim blue" to 0x4A6590, "Light denim" to 0x8AA3BF,
    "Dark denim" to 0x2E3F58, "Slate" to 0x6C7886, "Navy" to 0x1B2547, "Midnight blue" to 0x10142A,
    "Purple" to 0x6B2FA0, "Dark purple" to 0x3A1F50, "Violet" to 0x8A56D6, "Lavender" to 0xC6B6E6, "Plum" to 0x6B2C56, "Mauve" to 0xA9808F,
    "Magenta" to 0xC41E8C, "Hot pink" to 0xF7519E, "Pink" to 0xF5A3BF, "Light pink" to 0xF9D5DF, "Dusty rose" to 0xB56F76,
).mapValues { 0xFF000000.toInt() or it.value }

/** OKLab: distances match what the eye sees far better than HSL. a and b are doubled so tint counts as much as lightness. */
private fun lab(argb: Int): FloatArray {
    fun linear(shift: Int): Float {
        val v = ((argb shr shift) and 0xFF) / 255f
        return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }
    val r = linear(16); val g = linear(8); val b = linear(0)
    val l = cbrt(0.41222147f * r + 0.53633254f * g + 0.05144599f * b)
    val m = cbrt(0.2119035f * r + 0.6806995f * g + 0.10739696f * b)
    val s = cbrt(0.08830246f * r + 0.28171884f * g + 0.6299787f * b)
    return floatArrayOf(
        0.21045426f * l + 0.7936178f * m - 0.004072047f * s,
        2 * (1.9779985f * l - 2.4285922f * m + 0.4505937f * s),
        2 * (0.025904037f * l + 0.78277177f * m - 0.80867577f * s),
    )
}

private fun distance2(a: FloatArray, b: FloatArray): Float {
    val x = a[0] - b[0]; val y = a[1] - b[1]; val z = a[2] - b[2]
    return x * x + y * y + z * z
}

private val NAMED_LAB = NAMED.mapValues { lab(it.value) }

/** The clothing color name that looks closest to [argb]. */
fun colorName(argb: Int): String {
    val c = lab(argb)
    return NAMED_LAB.minBy { distance2(it.value, c) }.key
}

/**
 * Main color of [pixels]: the common shade with the most look-alikes, settled on their average,
 * so folds and shadows of one fabric count together and prints or leftovers do not mix in.
 */
fun dominantColor(pixels: IntArray): Int {
    val step = max(1, pixels.size / 20_000) // enough for a stable answer, and quick on old phones
    val px = pixels.filterIndexed { i, _ -> i % step == 0 }
    val labs = px.map(::lab)
    fun mean(ids: List<Int>): Int {
        fun channel(shift: Int) = (ids.sumOf { (px[it] shr shift) and 0xFF } / ids.size) shl shift
        return 0xFF000000.toInt() or channel(16) or channel(8) or channel(0)
    }
    fun like(color: Int) = lab(color).let { center -> labs.indices.filter { distance2(labs[it], center) < 0.01f } }
    var color = px.indices.groupBy { px[it] and 0xF0F0F0 }.values.sortedByDescending { it.size }.take(8).map(::mean).maxBy { like(it).size }
    repeat(5) { color = like(color).takeIf { it.isNotEmpty() }?.let(::mean) ?: color }
    return color
}

data class NamedColor(val name: String, val argb: Int)

private fun key(name: String) = name.trim().lowercase().replace("grey", "gray").replace(Regex("[\\s-]+"), " ")

fun sameName(a: String, b: String) = key(a) == key(b)

/** The color code of [name] from our own list, or null. */
fun knownColor(name: String): NamedColor? =
    NAMED.entries.find { sameName(it.key, name) }?.let { NamedColor(it.key, it.value) }

/**
 * Colors for a typed [name]: our own list first, then the free color.pizza service (only the name is sent).
 * The service matches loosely ("dark olive green" gives a lime), so callers must check [sameName] before trusting the first one.
 * Blocking. Throws IOException when offline and JSONException on a broken answer.
 */
fun findColors(name: String): List<NamedColor> {
    knownColor(name)?.let { return listOf(it) }
    val conn = Updates.open("https://api.color.pizza/v1/names/?name=" + URLEncoder.encode(name.trim(), "UTF-8"))
    val colors = try { JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONArray("colors") } finally { conn.disconnect() }
    return (0 until colors.length()).map { colors.getJSONObject(it) }.mapNotNull { c ->
        c.getString("hex").removePrefix("#").toIntOrNull(16)?.let { NamedColor(c.getString("name"), 0xFF000000.toInt() or it) }
    }
}
