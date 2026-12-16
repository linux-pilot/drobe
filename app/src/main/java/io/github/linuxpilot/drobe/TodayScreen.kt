package io.github.linuxpilot.drobe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun TodayScreen(modifier: Modifier, onAddClothes: () -> Unit) {
    val dao = DrobeDb.dao(LocalContext.current)
    val scope = rememberCoroutineScope()
    val items by remember { dao.items() }.collectAsState(initial = null)
    val logs by remember { dao.wearLogs() }.collectAsState(initial = null)
    var page by rememberSaveable { mutableIntStateOf(0) }
    // Reading the lifecycle state redraws on every resume, so the date is fresh after a night in the background.
    LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
    val today = LocalDate.now().toEpochDay()
    val all = items ?: return
    val history = logs ?: return
    val list = remember(all, history, today) { suggest(all, history, today, ::hsl) }
    val worn = history.find { it.date == today }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Today", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp)) }
        if (list.isEmpty()) {
            item {
                Text("Add at least one top and one bottom to get outfit ideas.")
                Button(onClick = onAddClothes, modifier = Modifier.padding(top = 8.dp)) { Text("Add clothes") }
            }
            return@LazyColumn
        }
        val start = (page * 3) % list.size
        val shown = (list + list).subList(start, start + minOf(3, list.size))
        items(shown, key = { "${it.top.id}-${it.bottom.id}" }) { s ->
            val isWorn = worn?.topId == s.top.id && worn.bottomId == s.bottom.id
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutfitRow(s.top, s.bottom, s.shoes, s.shoes?.id)
                    Text("Score ${s.score} / 100 · ${s.reason}", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ColorSwatch(s.top.colorArgb)
                        ColorSwatch(s.bottom.colorArgb)
                        s.shoes?.let { ColorSwatch(it.colorArgb) }
                    }
                    if (isWorn) Text("Worn today", color = MaterialTheme.colorScheme.primary)
                    else Button(onClick = {
                        val date = LocalDate.now().toEpochDay() // never the cached day: that would overwrite yesterday's log
                        scope.launch { dao.insert(WearLog(topId = s.top.id, bottomId = s.bottom.id, shoesId = s.shoes?.id, date = date)) }
                    }) { Text("Wear this") }
                }
            }
        }
        if (list.size > 3) item {
            OutlinedButton(onClick = { page++ }, modifier = Modifier.fillMaxWidth()) { Text("Show others") }
        }
    }
}

@Composable
fun HistoryScreen(modifier: Modifier) {
    val dao = DrobeDb.dao(LocalContext.current)
    val items by remember { dao.items() }.collectAsState(initial = null)
    val logs by remember { dao.wearLogs() }.collectAsState(initial = null)
    val byId = items?.associateBy { it.id } ?: return // wait for items, else every row flashes "Deleted item"
    val format = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("History", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp)) }
        if (logs?.isEmpty() == true) item { Text("Nothing worn yet. Tap \"Wear this\" on the Today tab.") }
        items(logs.orEmpty(), key = { it.id }) { log ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(LocalDate.ofEpochDay(log.date).format(format), style = MaterialTheme.typography.titleMedium)
                OutfitRow(byId[log.topId], byId[log.bottomId], log.shoesId?.let(byId::get), log.shoesId)
            }
        }
    }
}
