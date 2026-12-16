package io.github.linuxpilot.drobe

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** True when [latest] ("1.10.0") is a higher dotted version than [current] ("1.9.2"). */
fun isNewer(latest: String, current: String): Boolean {
    val a = latest.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val b = current.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

/** Finds a newer APK on GitHub Releases and hands it to the system installer, which checks it is signed with the same key. */
object Updates {
    private const val LATEST = "https://api.github.com/repos/linux-pilot/drobe/releases/latest"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    data class Release(val version: String, val notes: String, val apkUrl: String, val sha256: String?)

    private fun prefs(c: Context) = c.getSharedPreferences("updates", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("auto", true)
    fun setEnabled(c: Context, on: Boolean) = prefs(c).edit { putBoolean("auto", on) }
    fun due(c: Context) = enabled(c) && System.currentTimeMillis() - prefs(c).getLong("checked", 0) > DAY_MS
    fun installedVersion(c: Context): String = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "0"

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000
        if (responseCode != HttpURLConnection.HTTP_OK) { disconnect(); throw IOException("HTTP $responseCode") }
    }

    /** The latest release when it is newer than the installed app, else null. Throws IOException or JSONException. */
    suspend fun check(c: Context): Release? = withContext(Dispatchers.IO) {
        File(c.cacheDir, "updates").deleteRecursively() // an APK left from the last update
        val conn = open(LATEST)
        val json = try { JSONObject(conn.inputStream.bufferedReader().use { it.readText() }) } finally { conn.disconnect() }
        prefs(c).edit { putLong("checked", System.currentTimeMillis()) }
        val version = json.getString("tag_name").removePrefix("v")
        if (!isNewer(version, installedVersion(c))) return@withContext null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@withContext null
        val digest = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
        Release(version, json.optString("body").trim(), apk.getString("browser_download_url"), digest)
    }

    /** Downloads the APK to the cache and checks its SHA-256 against the one GitHub reports. */
    suspend fun download(c: Context, r: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val file = File(c.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }.resolve("drobe.apk")
        val conn = open(r.apkUrl)
        val sha = MessageDigest.getInstance("SHA-256")
        try {
            val total = conn.contentLengthLong
            var done = 0L
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n); sha.update(buf, 0, n); done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally { conn.disconnect() }
        val hex = sha.digest().joinToString("") { "%02x".format(it) }
        if (r.sha256 != null && hex != r.sha256) { file.delete(); throw IOException("Checksum mismatch") }
        file
    }

    /** Opens the system installer. It asks the user, and on first use sends them to allow installs from Drobe. */
    fun install(c: Context, apk: File) {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", apk)
        c.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
fun UpdateDialog(release: Updates.Release, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var failed by remember { mutableStateOf(false) }
    val busy = progress != null
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Drobe ${release.version} is out") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    busy -> {
                        Text("Downloading…")
                        LinearProgressIndicator(progress = { progress ?: 0f }, modifier = Modifier.fillMaxWidth())
                    }
                    failed -> Text("The download failed. Check your connection and try again.")
                    else -> Text(
                        release.notes.ifEmpty { "A new version is ready to install." },
                        Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                scope.launch {
                    progress = 0f; failed = false
                    try {
                        val apk = Updates.download(context, release) { progress = it } // Compose state is safe to write from the download thread
                        Updates.install(context, apk)
                        onDismiss()
                    } catch (_: IOException) {
                        failed = true
                    } catch (_: ActivityNotFoundException) { // no system installer on this ROM
                        failed = true
                    } finally { progress = null }
                }
            }) { Text(if (failed) "Try again" else "Update") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Later") } },
    )
}

/** Shows the update dialog once a day at most, when automatic checks are on. Errors stay silent. */
@Composable
fun AutoUpdateCheck() {
    val context = LocalContext.current
    var found by remember { mutableStateOf<Updates.Release?>(null) }
    LaunchedEffect(Unit) {
        if (Updates.due(context)) {
            found = try { Updates.check(context) } catch (_: IOException) { null } catch (_: JSONException) { null }
        }
    }
    found?.let { UpdateDialog(it) { found = null } }
}
