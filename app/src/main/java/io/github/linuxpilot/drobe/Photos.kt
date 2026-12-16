package io.github.linuxpilot.drobe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.palette.graphics.Palette
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_SIDE = 1280

/** Decodes [uri] (camera file or picker), resizes to 1280 px long side, saves a JPEG in filesDir. Throws on decode failure. */
fun savePhoto(context: Context, uri: Uri): File {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val long = max(info.size.width, info.size.height)
        if (long > MAX_SIDE) {
            val scale = MAX_SIDE.toFloat() / long
            decoder.setTargetSize((info.size.width * scale).roundToInt(), (info.size.height * scale).roundToInt())
        }
    }
    val dir = File(context.filesDir, "photos").apply { mkdirs() }
    val file = File(dir, "${UUID.randomUUID()}.jpg")
    try {
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) { "JPEG encode failed" } }
    } catch (e: Exception) {
        file.delete()
        throw e
    }
    return file
}

/** Software bitmap of a saved photo, small enough for color work. */
fun loadPhoto(path: String): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val long = max(info.size.width, info.size.height)
        if (long > 640) decoder.setTargetSampleSize(long / 640)
    }

// ponytail: center crop, no background removal. If results are bad, add on-device segmentation.
/** Dominant color of the center 50%, Palette with filters cleared so white and black survive. */
fun detectColor(bitmap: Bitmap): Int {
    val w = bitmap.width / 2
    val h = bitmap.height / 2
    val center = Bitmap.createBitmap(bitmap, w / 2, h / 2, max(w, 1), max(h, 1))
    val palette = Palette.from(center).clearFilters().generate()
    return palette.swatches.maxByOrNull { it.population }?.rgb ?: center.getPixel(center.width / 2, center.height / 2)
}

/** Average color of a 9x9 area around (x, y), clamped to the bitmap. */
fun colorAt(bitmap: Bitmap, x: Int, y: Int): Int {
    var r = 0; var g = 0; var b = 0; var n = 0
    for (px in (x - 4).coerceAtLeast(0)..(x + 4).coerceAtMost(bitmap.width - 1)) {
        for (py in (y - 4).coerceAtLeast(0)..(y + 4).coerceAtMost(bitmap.height - 1)) {
            val c = bitmap.getPixel(px, py)
            r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
        }
    }
    return (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
}
