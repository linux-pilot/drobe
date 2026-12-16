package io.github.linuxpilot.drobe

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

val Category.label get() = name.lowercase().replaceFirstChar { it.uppercase() }

fun hsl(argb: Int) = FloatArray(3).also { ColorUtils.colorToHSL(argb, it) }

fun colorName(argb: Int) = colorName(hsl(argb))

const val PHOTO_TIP = "Tip: take photos in daylight, on a plain background."

/** Color dot plus its name, so color is never the only signal. */
@Composable
fun ColorSwatch(argb: Int, modifier: Modifier = Modifier, prefix: String = "") {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(18.dp).clip(CircleShape).background(Color(argb))
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
        Spacer(Modifier.size(6.dp))
        Text(prefix + colorName(argb), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Square photo of an item with a text description for screen readers. */
@Composable
fun ItemPhoto(item: Item, modifier: Modifier = Modifier) {
    AsyncImage(
        model = File(item.photoPath),
        contentDescription = "${colorName(item.colorArgb)} ${item.category.label.lowercase()}",
        contentScale = ContentScale.Crop,
        modifier = modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium),
    )
}

@Composable
fun WardrobeScreen(modifier: Modifier, onAdd: () -> Unit, onEdit: (Long) -> Unit) {
    val dao = DrobeDb.dao(LocalContext.current)
    val items by remember { dao.items() }.collectAsState(initial = null)
    var filter by rememberSaveable { mutableStateOf<Category?>(null) }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") })
                Category.entries.forEach { c ->
                    FilterChip(selected = filter == c, onClick = { filter = c }, label = { Text(c.label) })
                }
            }
            val shown = items?.filter { filter == null || it.category == filter } ?: return@Column
            if (shown.isEmpty()) {
                Text(
                    if (items!!.isEmpty()) "Your wardrobe is empty. Add your first item.\n\n$PHOTO_TIP" else "No items here yet.",
                    Modifier.padding(16.dp),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown, key = { it.id }) { item ->
                    Card(Modifier.clickable(onClickLabel = "Edit") { onEdit(item.id) }) {
                        ItemPhoto(item)
                        ColorSwatch(item.colorArgb, Modifier.padding(6.dp))
                        Text(item.category.label, Modifier.padding(start = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAdd,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Add item") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

/** Add (itemId == 0) or edit an item: photo, detected color (tap to re-pick), category, save, delete. */
@Composable
fun ItemScreen(itemId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    val dao = DrobeDb.dao(context)
    val scope = rememberCoroutineScope()
    val isNew = itemId == 0L

    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var color by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(itemId) {
        if (!isNew && photoPath == null) dao.item(itemId)?.let {
            photoPath = it.photoPath; color = it.colorArgb; category = it.category
        }
    }
    LaunchedEffect(photoPath) {
        bitmap = photoPath?.let { path -> withContext(Dispatchers.IO) { runCatching { loadPhoto(path) }.getOrNull() } }
    }

    // A new item's photo is only kept if the user saves.
    // ponytail: if the process dies before Save, the photo file is orphaned. Upgrade: on start, delete photos/ files no Item references.
    fun leave() {
        if (isNew) photoPath?.let { File(it).delete() }
        onDone()
    }
    BackHandler { leave() }

    val cameraFile = remember { File(context.cacheDir, "camera/shot.jpg") }
    val cameraUri = remember {
        cameraFile.parentFile?.mkdirs()
        FileProvider.getUriForFile(context, "${context.packageName}.files", cameraFile)
    }
    fun usePhoto(uri: Uri) {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val file = savePhoto(context, uri)
                    val c = try { detectColor(loadPhoto(file.path)) } catch (e: Exception) { file.delete(); throw e }
                    file.path to c
                }
            }
            if (uri == cameraUri) cameraFile.delete() // full-size original no longer needed
            busy = false
            result.onSuccess { (path, c) ->
                photoPath?.let { File(it).delete() } // replacing an unsaved photo
                photoPath = path; color = c; message = null
            }.onFailure { message = "Could not read that photo. Nothing was saved." }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) usePhoto(cameraUri) else { cameraFile.delete(); message = "No photo taken." }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) usePhoto(uri) else message = "No photo picked."
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (isNew) "Add item" else "Edit item", style = MaterialTheme.typography.headlineSmall)
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Item photo. Tap a point to pick its color.",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height)
                    .clip(MaterialTheme.shapes.medium)
                    .pointerInput(bmp) {
                        detectTapGestures { o ->
                            val x = (o.x / size.width * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                            val y = (o.y / size.height * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                            color = colorAt(bmp, x, y)
                        }
                    },
            )
            ColorSwatch(color, prefix = "Color: ")
            Text("Wrong color? Tap the clothing in the photo.", style = MaterialTheme.typography.bodySmall)
        } else if (isNew) {
            Text(PHOTO_TIP)
        }
        if (isNew) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = { camera.launch(cameraUri) }) { Text("Take photo") }
                OutlinedButton(enabled = !busy, onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Pick photo") }
            }
        }
        if (busy) Text("Reading photo…")
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = it }) }

        Text("Category", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Category.entries.forEach { c ->
                FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = photoPath != null && category != null && !busy,
                onClick = {
                    val path = photoPath ?: return@Button
                    val cat = category ?: return@Button
                    busy = true // blocks a second tap from inserting a duplicate row sharing this photo
                    scope.launch {
                        if (isNew) dao.insert(Item(photoPath = path, category = cat, colorArgb = color))
                        else dao.item(itemId)?.let { dao.update(it.copy(category = cat, colorArgb = color)) }
                        onDone()
                    }
                },
            ) { Text("Save") }
            TextButton(onClick = { leave() }) { Text("Cancel") }
            if (!isNew) TextButton(onClick = { askDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        }
    }

    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Delete this item?") },
            text = { Text("Its photo and the saved outfits that use it are deleted. History is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    scope.launch {
                        dao.item(itemId)?.let { deleteItem(context, it) }
                        onDone()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancel") } },
        )
    }
}
