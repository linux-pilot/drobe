package io.github.linuxpilot.drobe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** One small photo, or a dashed "Deleted item" box when the item is gone (history keeps old ids). */
@Composable
fun Thumb(item: Item?, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    val radius = size * 0.3f
    if (item != null) ItemPhoto(item, modifier.size(size), RoundedCornerShape(radius))
    else Box(modifier.size(size).dashedBorder(MaterialTheme.colorScheme.outline, radius), Alignment.Center) {
        Text(
            "Deleted item", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
        )
    }
}

@Composable
fun PairScreen(modifier: Modifier) {
    val dao = DrobeDb.dao(LocalContext.current)
    val scope = rememberCoroutineScope()
    val items by remember { dao.items() }.collectAsState(initial = emptyList())
    val outfits by remember { dao.outfits() }.collectAsState(initial = emptyList())
    val byId = items.associateBy { it.id }
    var topId by rememberSaveable { mutableStateOf<Long?>(null) }
    var bottomId by rememberSaveable { mutableStateOf<Long?>(null) }
    var shoesId by rememberSaveable { mutableStateOf<Long?>(null) }
    var savedMsg by rememberSaveable { mutableStateOf(false) }
    val top = topId?.let(byId::get)
    val bottom = bottomId?.let(byId::get)
    val shoes = shoesId?.let(byId::get)
    val c = MaterialTheme.colorScheme

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ScreenTitle("mix & match", Modifier.padding(horizontal = 20.dp)) }
        for (cat in Category.entries) {
            item(key = cat) {
                val selectedId = when (cat) { Category.TOP -> topId; Category.BOTTOM -> bottomId; Category.SHOES -> shoesId }
                Column {
                    Text(
                        if (cat == Category.SHOES) "Shoes (optional)" else cat.label,
                        Modifier.padding(horizontal = 20.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    val ofCategory = items.filter { it.category == cat }
                    if (ofCategory.isEmpty()) Text(
                        "No ${cat.label.lowercase()} yet. Add some in Closet.",
                        Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = c.onSurfaceVariant,
                    )
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(ofCategory, key = { it.id }) { item ->
                            val selected = item.id == selectedId
                            Box {
                                Thumb(
                                    item, 72.dp,
                                    Modifier
                                        .selectable(selected = selected, role = Role.RadioButton) {
                                            val id = if (selected && cat == Category.SHOES) null else item.id // shoes can be unselected
                                            when (cat) { Category.TOP -> topId = id; Category.BOTTOM -> bottomId = id; Category.SHOES -> shoesId = id }
                                            savedMsg = false
                                        }
                                        .then(if (selected) Modifier.border(3.dp, c.onSurface, RoundedCornerShape(72.dp * 0.3f)) else Modifier),
                                )
                                if (selected) Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(22.dp)
                                        .clip(CircleShape).background(c.tertiary).border(2.dp, c.onTertiary, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(DrobeIcons.Check, null, Modifier.size(12.dp), tint = c.onTertiary) }
                            }
                        }
                    }
                }
            }
        }
        item {
            if (top != null && bottom != null) {
                val (points, reason) = score(hsl(top.colorArgb), hsl(bottom.colorArgb))
                val (badge, onBadge) = scoreColors(points)
                Column(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(c.inverseSurface).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ScoreBadge(points, 92.dp, badge, onBadge)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("match score", style = MaterialTheme.typography.labelMedium, color = c.inverseOnSurface.copy(alpha = 0.8f))
                            Text(reason, style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 25.sp), color = c.inverseOnSurface)
                            Text(
                                listOfNotNull(top, bottom, shoes).joinToString(" + ") { colorName(it.colorArgb) },
                                style = MaterialTheme.typography.bodySmall, color = c.inverseOnSurface.copy(alpha = 0.8f),
                            )
                        }
                    }
                    Button(
                        enabled = !savedMsg,
                        onClick = {
                            savedMsg = true
                            scope.launch { dao.insert(Outfit(topId = top.id, bottomId = bottom.id, shoesId = shoes?.id)) }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.inversePrimary, contentColor = c.inverseSurface,
                            disabledContainerColor = c.inverseOnSurface.copy(alpha = 0.16f), disabledContentColor = c.inverseOnSurface,
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) { Text(if (savedMsg) "Saved" else "Save this fit", style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp)) }
                }
            } else {
                Text(
                    "Select a top and a bottom to see how well they match.",
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.surfaceContainer).padding(18.dp),
                    color = c.onSurfaceVariant,
                )
            }
        }
        if (outfits.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.padding(horizontal = 20.dp)) {
                    Text("Saved fits", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    Text("  ${outfits.size}", style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(outfits, key = { it.id }) { o ->
                        Row(
                            Modifier.clip(MaterialTheme.shapes.medium).background(c.surfaceContainer).padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Thumb(byId[o.topId], 40.dp)
                            Thumb(byId[o.bottomId], 40.dp)
                            if (o.shoesId != null) Thumb(byId[o.shoesId], 40.dp)
                        }
                    }
                }
            }
        }
    }
}
