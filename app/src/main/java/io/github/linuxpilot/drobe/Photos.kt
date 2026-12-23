package io.github.linuxpilot.drobe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import android.net.Uri
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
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
    return writePhoto(context, bitmap, Bitmap.CompressFormat.JPEG, "jpg")
}

fun photoDir(context: Context) = File(context.filesDir, "photos")

private fun writePhoto(context: Context, bitmap: Bitmap, format: Bitmap.CompressFormat, extension: String): File {
    val file = File(photoDir(context).apply { mkdirs() }, "${UUID.randomUUID()}.$extension")
    try {
        file.outputStream().use { check(bitmap.compress(format, 90, it)) { "Photo encode failed" } }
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

/** Main color: of the garment when the background is gone, else of the center 50% of the photo. */
fun detectColor(bitmap: Bitmap): Int {
    val w = bitmap.width
    val h = bitmap.height
    if (bitmap.hasAlpha()) {
        val garment = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }.filter { it ushr 24 == 0xFF }
        if (garment.isNotEmpty()) return dominantColor(garment.toIntArray())
    }
    val cw = max(w / 2, 1)
    val ch = max(h / 2, 1)
    return dominantColor(IntArray(cw * ch).also { bitmap.getPixels(it, 0, cw, w / 4, h / 4, cw, ch) })
}

/**
 * Makes everything transparent that the model is not sure belongs to the subject ([confidence], 0..1 per pixel), with soft edges.
 * Returns the box around the subject as [left, top, right, bottom), with a small margin, or null when there is no clear subject.
 */
fun cutOut(pixels: IntArray, confidence: FloatArray, w: Int, h: Int): IntArray? {
    var left = w; var top = h; var right = 0; var bottom = 0; var count = 0
    for (i in pixels.indices) {
        // Starts at 0.5 so the thin halo of background around the edge is dropped.
        val alpha = ((confidence[i] - 0.5f) / 0.4f).coerceIn(0f, 1f)
        pixels[i] = ((alpha * 255).roundToInt() shl 24) or (pixels[i] and 0xFFFFFF)
        if (alpha > 0.5f) {
            count++
            left = min(left, i % w); right = max(right, i % w + 1); top = min(top, i / w); bottom = max(bottom, i / w + 1)
        }
    }
    if (count < pixels.size / 50) return null
    val margin = max(right - left, bottom - top) / 25
    return intArrayOf(max(left - margin, 0), max(top - margin, 0), min(right + margin, w), min(bottom + margin, h))
}

/**
 * Saves a copy of [photo] with a transparent background, trimmed to the garment. Runs on the phone (ML Kit); the photo is not uploaded.
 * Null when no clear subject was found. Blocking; throws when the model cannot be downloaded (first use) or fails.
 */
fun removeBackground(context: Context, photo: File): File? {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(photo)) { d, _, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
    val w = bitmap.width
    val h = bitmap.height
    val confidence = FloatArray(w * h)
    SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build()).use { segmenter ->
        installModel(context, segmenter)
        val result = Tasks.await(segmenter.process(InputImage.fromBitmap(bitmap, 0)), 30, TimeUnit.SECONDS)
        (result.foregroundConfidenceMask ?: return null).get(confidence)
    }
    val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
    val (left, top, right, bottom) = cutOut(pixels, confidence, w, h) ?: return null
    val cut = Bitmap.createBitmap(pixels, top * w + left, w, right - left, bottom - top, Bitmap.Config.ARGB_8888)
    // WebP keeps transparency at JPEG-like size; PNG would be several times bigger.
    @Suppress("DEPRECATION") // WEBP_LOSSY needs API 30; below quality 100 this is the same thing
    return writePhoto(context, cut, Bitmap.CompressFormat.WEBP, "webp")
}

/** Asks Google Play services for the segmentation model. Drobe is not installed from the Play Store, so nothing fetches it for us. */
private fun installModel(context: Context, segmenter: SubjectSegmenter) {
    val client = ModuleInstall.getClient(context)
    if (Tasks.await(client.areModulesAvailable(segmenter), 15, TimeUnit.SECONDS).areModulesAvailable()) return
    if (context.getSystemService(ConnectivityManager::class.java).activeNetwork == null) throw IOException("Offline") // do not make the user wait for nothing
    val done = CompletableFuture<Unit>()
    val listener = InstallStatusListener { update ->
        when (update.installState) {
            InstallState.STATE_COMPLETED -> done.complete(Unit)
            InstallState.STATE_FAILED, InstallState.STATE_CANCELED -> done.completeExceptionally(IOException("Model install failed: ${update.errorCode}"))
        }
    }
    val request = ModuleInstallRequest.newBuilder().addApi(segmenter).setListener(listener).build()
    try {
        if (!Tasks.await(client.installModules(request), 15, TimeUnit.SECONDS).areModulesAlreadyInstalled()) done.get(90, TimeUnit.SECONDS)
    } finally { client.unregisterListener(listener) }
}

/** Average color of a 9x9 area around (x, y), clamped to the bitmap. Null on the removed background. */
fun colorAt(bitmap: Bitmap, x: Int, y: Int): Int? {
    var r = 0; var g = 0; var b = 0; var n = 0
    for (px in (x - 4).coerceAtLeast(0)..(x + 4).coerceAtMost(bitmap.width - 1)) {
        for (py in (y - 4).coerceAtLeast(0)..(y + 4).coerceAtMost(bitmap.height - 1)) {
            val c = bitmap.getPixel(px, py)
            if (c ushr 24 < 0x80) continue
            r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
        }
    }
    if (n == 0) return null
    return (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
}
