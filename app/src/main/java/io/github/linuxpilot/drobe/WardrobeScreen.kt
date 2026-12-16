package io.github.linuxpilot.drobe

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

const val PHOTO_TIP = "Shoot in daylight, on a plain background."

/** Color dot with an outline, so white and black dots stay visible. Always shown next to the color's name. */
@Composable
fun ColorDot(argb: Int, size: Int, modifier: Modifier = Modifier) {
    val ring = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.size(size.dp)) {
        val w = 1.5.dp.toPx()
        drawCircle(Color(argb))
        drawCircle(ring, radius = (this.size.minDimension - w) / 2, style = Stroke(w))
    }
}

/** Photo of an item with a text description for screen readers. Callers set the size. */
@Composable
fun ItemPhoto(item: Item, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.large) {
    AsyncImage(
        model = File(item.photoPath),
        contentDescription = "${colorName(item.colorArgb)} ${item.category.label.lowercase()}",
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLowest),
    )
}

@Composable
fun WardrobeScreen(modifier: Modifier, onAdd: () -> Unit, onEdit: (Long) -> Unit) {
    val dao = DrobeDb.dao(LocalContext.current)
    val items by remember { dao.items() }.collectAsState(initial = null)
    var filter by rememberSaveable { mutableStateOf<Category?>(null) }
    val c = MaterialTheme.colorScheme

    Box(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Column(Modifier.padding(top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ScreenTitle("your closet")
                Text("Tap a piece to fix its color or category.", color = c.onSurfaceVariant)
            }
            val all = items ?: return@Column
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf(null) + Category.entries).forEach { cat ->
                    FilterChip(
                        selected = filter == cat,
                        onClick = { filter = cat },
                        label = {
                            Text(cat?.let { it.label + if (it == Category.SHOES) "" else "s" } ?: "All")
                            Text("${all.count { cat == null || it.category == cat }}", Modifier.padding(start = 6.dp).alpha(0.75f), style = MaterialTheme.typography.labelMedium)
                        },
                        shape = RoundedCornerShape(20.dp),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = c.surfaceContainer, labelColor = c.onSurface,
                            selectedContainerColor = c.primary, selectedLabelColor = c.onPrimary,
                        ),
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
            }
            val shown = all.filter { filter == null || it.category == filter }
            if (shown.isEmpty()) {
                Text(
                    if (all.isEmpty()) "Your closet is empty. Add your first piece.\n\nTip: $PHOTO_TIP" else "No pieces here yet.",
                    color = c.onSurfaceVariant,
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(100.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 100.dp), // keep the last row clear of the add button
            ) {
                items(shown, key = { it.id }) { item ->
                    Column(
                        Modifier.clip(RoundedCornerShape(24.dp, 24.dp, 8.dp, 8.dp)).clickable(onClickLabel = "Edit") { onEdit(item.id) }, // small bottom corners keep the dot uncut
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ItemPhoto(item, Modifier.fillMaxWidth().aspectRatio(1f))
                        Row(Modifier.padding(start = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(item.colorArgb, 12)
                            Text(colorName(item.colorArgb), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
                        }
                    }
                }
            }
        }
        val fab = RoundedCornerShape(22.dp)
        ExtendedFloatingActionButton(
            onClick = onAdd,
            icon = { Icon(DrobeIcons.Plus, contentDescription = null) },
            text = { Text("Add piece", style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp)) },
            shape = fab,
            containerColor = c.tertiary,
            contentColor = c.onTertiary,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).hardShadow(c.onTertiary, 22.dp).border(2.dp, c.onTertiary, fab),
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
    var tap by remember { mutableStateOf<Offset?>(null) } // last tapped point on the photo, in px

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
                photoPath = path; color = c; message = null; tap = null
            }.onFailure { message = "Could not read that photo. Nothing was saved." }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) usePhoto(cameraUri) else { cameraFile.delete(); message = "No photo taken." }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) usePhoto(uri) else message = "No photo picked."
    }

    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(c.surface).statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = { leave() }, shape = CircleShape, color = c.surfaceContainer, modifier = Modifier.size(48.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(DrobeIcons.Close, "Close") }
                }
                Text(
                    if (isNew) "add a piece" else "edit piece",
                    Modifier.padding(start = 12.dp).weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (!isNew) IconButton(onClick = { askDelete = true }) { Icon(Icons.Filled.Delete, "Delete item", tint = c.error) }
            }

            val bmp = bitmap
            if (bmp != null) {
                Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainer), contentAlignment = Alignment.Center) {
                    Box(Modifier.heightIn(max = 360.dp).aspectRatio(bmp.width.toFloat() / bmp.height)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Item photo. Tap a point to pick its color.",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().pointerInput(bmp) {
                                detectTapGestures { o ->
                                    val x = (o.x / size.width * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                                    val y = (o.y / size.height * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                                    color = colorAt(bmp, x, y)
                                    tap = o
                                }
                            },
                        )
                        tap?.let { o ->
                            Box(
                                Modifier.offset { IntOffset((o.x - 17.dp.toPx()).toInt(), (o.y - 17.dp.toPx()).toInt()) }
                                    .size(34.dp).border(2.dp, Color.Black, CircleShape).padding(2.dp).border(3.dp, Color.White, CircleShape)
                            )
                        }
                    }
                    Row(
                        Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape).background(Color(0xD11C1A24)).padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(DrobeIcons.Target, null, Modifier.size(14.dp), tint = Color.White)
                        Text("Wrong color? Tap the clothes", Modifier.padding(start = 6.dp), color = Color.White, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
                    }
                    if (isNew) Row(Modifier.align(Alignment.BottomEnd).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoundButton(DrobeIcons.Camera, "Retake photo", enabled = !busy) { camera.launch(cameraUri) }
                        RoundButton(DrobeIcons.Gallery, "Pick from gallery", enabled = !busy) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
                }
            } else if (isNew) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 300.dp).clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainer).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                ) {
                    Icon(DrobeIcons.Camera, null, Modifier.size(40.dp), tint = c.onSurfaceVariant)
                    Text("Snap or pick a photo of one piece.", color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !busy, onClick = { camera.launch(cameraUri) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Take photo") }
                        OutlinedButton(enabled = !busy, modifier = Modifier.heightIn(min = 48.dp), onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("Pick photo") }
                    }
                }
            }
            if (busy) Text("Reading photo…", color = c.onSurfaceVariant)
            message?.let { Text(it, color = c.error, modifier = Modifier.semantics { contentDescription = it }) }

            if (bmp != null) Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.surfaceContainer).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(48.dp).border(2.dp, c.onSurface, CircleShape).padding(4.dp).clip(CircleShape).background(Color(color)))
                Column(Modifier.weight(1f)) {
                    Text(if (tap == null) "Detected color" else "Picked color", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    Text(colorName(color), style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp))
                }
                if (isNeutral(hsl(color))) Text(
                    "neutral · goes with lots",
                    Modifier.clip(CircleShape).background(c.tertiary).padding(horizontal = 12.dp, vertical = 6.dp),
                    color = c.onTertiary, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
            }

            Text("What is it?", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp))
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { cat ->
                    val selected = category == cat
                    val fg = if (selected) c.onPrimary else c.onSurface
                    Row(
                        Modifier.weight(1f).heightIn(min = 56.dp).clip(MaterialTheme.shapes.medium)
                            .background(if (selected) c.primary else c.surfaceContainer)
                            .selectable(selected = selected, role = Role.RadioButton) { category = cat },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(cat.icon, null, Modifier.size(22.dp), tint = fg)
                        Text(cat.label, Modifier.padding(start = 6.dp), color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
            if (isNew) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.tertiaryContainer.copy(alpha = 0.45f)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(DrobeIcons.Today, null, Modifier.size(22.dp))
                Text(PHOTO_TIP, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { leave() }, modifier = Modifier.heightIn(min = 56.dp)) { Text("Cancel", style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp)) }
            Button(
                enabled = photoPath != null && category != null && !busy,
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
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
            ) {
                Icon(DrobeIcons.Check, null, Modifier.size(20.dp))
                Text(if (isNew) "Save to closet" else "Save", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
            }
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

/** White round icon button that sits on a photo. */
@Composable
private fun RoundButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.size(48.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label) }
    }
}
