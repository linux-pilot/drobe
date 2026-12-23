package io.github.linuxpilot.drobe

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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

/** Behind photos without background: light in both themes, so white and black clothes both stand out. */
private val PhotoBackdrop = Color(0xFFE4DFEC)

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
        contentDescription = "${item.colorLabel} ${item.category.label.lowercase()}",
        contentScale = if (item.photoPath.endsWith(".webp")) ContentScale.Fit else ContentScale.Crop, // cut-outs are trimmed already
        modifier = modifier.clip(shape).background(PhotoBackdrop),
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
                            Text(item.colorLabel, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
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
    var otherPath by rememberSaveable { mutableStateOf<String?>(null) } // new item: the same photo with/without background
    var customName by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf(false) } // color chosen by the user, not detected
    var askName by rememberSaveable { mutableStateOf(false) }
    var color by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var tap by remember { mutableStateOf<Offset?>(null) } // last tapped point on the photo, in px

    LaunchedEffect(itemId) {
        if (!isNew && photoPath == null) dao.item(itemId)?.let {
            photoPath = it.photoPath; color = it.colorArgb; category = it.category; customName = it.customName
        }
    }
    LaunchedEffect(photoPath) {
        bitmap = photoPath?.let { path -> withContext(Dispatchers.IO) { runCatching { loadPhoto(path) }.getOrNull() } }
    }

    // A new item's photo is only kept if the user saves. What is missed here goes on a later start (deleteUnusedPhotos).
    fun leave() {
        if (isNew) listOfNotNull(photoPath, otherPath).forEach { File(it).delete() }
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
                    try {
                        val cut = runCatching { removeBackground(context, file) }.onFailure { Log.w("Drobe", "Background removal failed", it) } // failing here must not cost the user the photo
                        val shown = cut.getOrNull() ?: file
                        val note = when {
                            cut.isFailure -> "Could not remove the background. The first time needs internet and Google Play services."
                            cut.getOrNull() == null -> "Kept the background: no clear piece of clothing found."
                            else -> null
                        }
                        NewPhoto(shown.path, file.path.takeIf { shown != file }, detectColor(loadPhoto(shown.path)), note)
                    } catch (e: Exception) { file.delete(); throw e }
                }
            }
            if (uri == cameraUri) cameraFile.delete() // full-size original no longer needed
            busy = false
            result.onSuccess {
                listOfNotNull(photoPath, otherPath).forEach { old -> File(old).delete() } // replacing an unsaved photo
                photoPath = it.path; otherPath = it.otherPath; color = it.color; message = it.note
                tap = null; picked = false; customName = null
            }.onFailure { message = "Could not read that photo. Nothing was saved." }
        }
    }

    /** Shows the photo with or without its background. The color follows unless the user chose one. */
    fun swapPhoto() {
        val next = otherPath ?: return
        otherPath = photoPath; photoPath = next; tap = null
        if (!picked) scope.launch {
            withContext(Dispatchers.IO) { runCatching { detectColor(loadPhoto(next)) }.getOrNull() }?.let { if (photoPath == next && !picked) color = it }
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
                Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(if (bmp.hasAlpha()) PhotoBackdrop else c.surfaceContainer), contentAlignment = Alignment.Center) {
                    Box(Modifier.heightIn(max = 360.dp).aspectRatio(bmp.width.toFloat() / bmp.height)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Item photo. Tap a point to pick its color.",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().pointerInput(bmp) {
                                detectTapGestures { o ->
                                    val x = (o.x / size.width * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                                    val y = (o.y / size.height * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                                    colorAt(bmp, x, y)?.let { color = it; tap = o; picked = true; customName = null }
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
                    if (otherPath != null) Surface(
                        onClick = { swapPhoto() }, enabled = !busy, shape = CircleShape, color = c.surfaceContainerLowest,
                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp).heightIn(min = 48.dp),
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp), Alignment.Center) {
                            Text(if (bmp.hasAlpha()) "Show background" else "Hide background", style = MaterialTheme.typography.labelLarge)
                        }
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
            if (busy) Text("Removing the background… The first time can take a minute.", color = c.onSurfaceVariant)
            message?.let { Text(it, color = c.error, modifier = Modifier.semantics { contentDescription = it }) }

            if (bmp != null) Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.surfaceContainer).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(48.dp).border(2.dp, c.onSurface, CircleShape).padding(4.dp).clip(CircleShape).background(Color(color)))
                Column(Modifier.weight(1f)) {
                    Text(if (picked || customName != null) "Your color" else "Detected color", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    Text(customName ?: colorName(color), style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp))
                    if (isNeutral(hsl(color))) Text(
                        "neutral · goes with lots",
                        Modifier.padding(top = 4.dp).clip(CircleShape).background(c.tertiary).padding(horizontal = 12.dp, vertical = 6.dp),
                        color = c.onTertiary, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                TextButton(onClick = { askName = true }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text("Name it") }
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
                        if (isNew) dao.insert(Item(photoPath = path, category = cat, colorArgb = color, customName = customName))
                        else dao.item(itemId)?.let { dao.update(it.copy(category = cat, colorArgb = color, customName = customName)) }
                        otherPath?.let { File(it).delete() } // only the version shown is kept
                        onDone()
                    }
                },
            ) {
                Icon(DrobeIcons.Check, null, Modifier.size(20.dp))
                Text(if (isNew) "Save to closet" else "Save", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
            }
        }
    }

    if (askName) ColorNameDialog(
        current = color,
        onDismiss = { askName = false },
        onPick = { color = it.argb; customName = it.name; picked = true; tap = null; askName = false },
    )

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

/** A photo just added: [otherPath] is the original when the background was removed. */
private class NewPhoto(val path: String, val otherPath: String?, val color: Int, val note: String?)

/** The user types a color name; its color code is looked up. Without an exact match, they choose from look-alikes or keep [current]. */
@Composable
private fun ColorNameDialog(current: Int, onDismiss: () -> Unit, onPick: (NamedColor) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var choices by remember { mutableStateOf<List<NamedColor>>(emptyList()) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun find() {
        val typed = name.trim()
        if (typed.isEmpty() || busy) return
        busy = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { findColors(typed) } }
            busy = false
            val exact = found.getOrNull()?.firstOrNull { sameName(it.name, typed) }
            if (exact != null) { onPick(exact); return@launch }
            choices = found.getOrDefault(emptyList()).take(4) + NamedColor(typed, current)
            note = when {
                found.isFailure -> "Could not look it up. Check your connection and try again, or keep the current color."
                choices.size == 1 -> "No color has that name. Keep the current color under this name?"
                else -> "No exact match. Which one is it?"
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name this color") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40); choices = emptyList(); note = null },
                    label = { Text("Color name") },
                    placeholder = { Text("Dark olive green") },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { find() }),
                )
                Text(if (busy) "Looking it up…" else note ?: "Drobe looks up the color code for the name.")
                choices.forEachIndexed { i, choice ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button) { onPick(choice) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ColorDot(choice.argb, 28)
                        Text(if (i == choices.lastIndex) "${choice.name} (current color)" else choice.name, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank() && !busy, onClick = { find() }) { Text("Find") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** White round icon button that sits on a photo. */
@Composable
private fun RoundButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.size(48.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label) }
    }
}
