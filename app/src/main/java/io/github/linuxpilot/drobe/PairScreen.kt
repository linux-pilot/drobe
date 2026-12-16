package io.github.linuxpilot.drobe

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** One small photo, or a "Deleted item" box when the item is gone (history keeps old ids). */
@Composable
fun Thumb(item: Item?, modifier: Modifier = Modifier) {
    if (item != null) ItemPhoto(item, modifier.size(88.dp))
    else Box(modifier.size(88.dp).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium), Alignment.Center) {
        Text("Deleted item", style = MaterialTheme.typography.labelSmall)
    }
}

/** Top, bottom and optional shoes side by side. */
@Composable
fun OutfitRow(top: Item?, bottom: Item?, shoes: Item?, shoesId: Long?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Thumb(top)
        Thumb(bottom)
        if (shoesId != null) Thumb(shoes)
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

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Pair", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp)) }
        for (c in Category.entries) {
            item(key = c) {
                val selectedId = when (c) { Category.TOP -> topId; Category.BOTTOM -> bottomId; Category.SHOES -> shoesId }
                Text(if (c == Category.SHOES) "Shoes (optional)" else c.label, style = MaterialTheme.typography.titleMedium)
                val ofCategory = items.filter { it.category == c }
                if (ofCategory.isEmpty()) Text("No ${c.label.lowercase()} yet. Add some in Wardrobe.")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    items(ofCategory, key = { it.id }) { item ->
                        val selected = item.id == selectedId
                        Thumb(
                            item,
                            Modifier
                                .selectable(selected = selected, role = Role.RadioButton) {
                                    val id = if (selected && c == Category.SHOES) null else item.id // shoes can be unselected
                                    when (c) { Category.TOP -> topId = id; Category.BOTTOM -> bottomId = id; Category.SHOES -> shoesId = id }
                                    savedMsg = false
                                }
                                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier),
                        )
                    }
                }
            }
        }
        item {
            if (top != null && bottom != null) {
                val (points, reason) = score(hsl(top.colorArgb), hsl(bottom.colorArgb))
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Score $points / 100", style = MaterialTheme.typography.titleLarge)
                        Text(reason)
                        ColorSwatch(top.colorArgb, prefix = "Top: ")
                        ColorSwatch(bottom.colorArgb, prefix = "Bottom: ")
                        shoes?.let { ColorSwatch(it.colorArgb, prefix = "Shoes: ") }
                        Button(enabled = !savedMsg, onClick = {
                            savedMsg = true
                            scope.launch { dao.insert(Outfit(topId = top.id, bottomId = bottom.id, shoesId = shoes?.id)) }
                        }) { Text(if (savedMsg) "Saved" else "Save outfit") }
                    }
                }
            } else {
                Text("Select a top and a bottom to see how well they match.")
            }
        }
        if (outfits.isNotEmpty()) item { Text("Saved outfits", style = MaterialTheme.typography.titleMedium) }
        items(outfits, key = { it.id }) { o ->
            OutfitRow(byId[o.topId], byId[o.bottomId], o.shoesId?.let(byId::get), o.shoesId)
        }
        item { Box(Modifier.size(8.dp)) }
    }
}
