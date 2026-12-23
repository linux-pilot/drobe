package io.github.linuxpilot.drobe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun TodayScreen(modifier: Modifier, onAddClothes: () -> Unit) {
    val dao = DrobeDb.dao(LocalContext.current)
    val scope = rememberCoroutineScope()
    val items by remember { dao.items() }.collectAsState(initial = null)
    val logs by remember { dao.wearLogs() }.collectAsState(initial = null)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var pick by rememberSaveable { mutableIntStateOf(0) } // which of the shown picks is the big one
    // Reading the lifecycle state redraws on every resume, so the date is fresh after a night in the background.
    LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
    val today = LocalDate.now().toEpochDay()
    val all = items ?: return
    val history = logs ?: return
    val list = remember(all, history, today) { suggest(all, history, today, ::hsl) }
    val worn = history.find { it.date == today }
    fun isWorn(s: Suggestion) = worn?.topId == s.top.id && worn.bottomId == s.bottom.id
    val showOthers = { page++; pick = 0 }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item { TodayHeader(LocalDate.ofEpochDay(today), all.size) }
        if (list.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.primaryContainer).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("No fits yet", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Add at least one top and one bottom to get outfit ideas.", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Button(onClick = onAddClothes, modifier = Modifier.heightIn(min = 52.dp)) { Text("Add clothes") }
                }
            }
            return@LazyColumn
        }
        val start = (page * 3) % list.size
        val shown = (list + list).subList(start, start + minOf(3, list.size))
        val heroIndex = pick.coerceIn(shown.indices)
        val hero = shown[heroIndex]
        item(key = "hero") {
            HeroCard(
                hero, isWorn(hero),
                onWear = {
                    val date = LocalDate.now().toEpochDay() // never the cached day: that would overwrite yesterday's log
                    scope.launch { dao.insert(WearLog(topId = hero.top.id, bottomId = hero.bottom.id, shoesId = hero.shoes?.id, date = date)) }
                },
                onShowOthers = if (list.size > 3) showOthers else null,
            )
        }
        val others = shown.indices.filter { it != heroIndex }
        if (others.isNotEmpty()) item(key = "more") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("More picks", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    if (list.size > 3) OutlinedButton(onClick = showOthers, modifier = Modifier.heightIn(min = 40.dp)) {
                        Text("Show others", style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
                    }
                }
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val c = MaterialTheme.colorScheme
                    others.forEachIndexed { n, i ->
                        val (bg, fg) = if (n == 0) c.secondaryContainer to c.onSecondaryContainer else c.tertiaryContainer to c.onTertiaryContainer
                        MiniPick(shown[i], isWorn(shown[i]), bg, fg, onClick = { pick = i }, Modifier.weight(1f).fillMaxHeight())
                    }
                    if (others.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TodayHeader(date: LocalDate, pieces: Int) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(CircleShape).background(c.primaryContainer).padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(DrobeIcons.Today, null, Modifier.size(14.dp), tint = c.onPrimaryContainer)
                Text(date.format(DateTimeFormatter.ofPattern("EEE, MMM d")), style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp), color = c.onPrimaryContainer)
            }
            Text(if (pieces == 1) "1 piece" else "$pieces pieces", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScreenTitle("today's fit")
            Sparkle()
        }
        Text("Skipping what you wore this week.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
    }
}

private val sparklePath = PathParser().parsePathString("M12 1c.8 5.6 4.4 9.2 10 10-5.6.8-9.2 4.4-10 10-.8-5.6-4.4-9.2-10-10 5.6-.8 9.2-4.4 10-10Z").toPath()

@Composable
private fun Sparkle() {
    val fill = MaterialTheme.colorScheme.tertiary
    val line = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(30.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(sparklePath, fill)
            drawPath(sparklePath, line, style = Stroke(1.6f))
        }
    }
}

@Composable
private fun HeroCard(s: Suggestion, worn: Boolean, onWear: () -> Unit, onShowOthers: (() -> Unit)?) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.padding(top = 10.dp)) {
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.primaryContainer).padding(16.dp)) {
            Row(Modifier.height(168.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ItemPhoto(s.top, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ItemPhoto(s.bottom, Modifier.fillMaxWidth().weight(1f))
                    s.shoes?.let { ItemPhoto(it, Modifier.fillMaxWidth().weight(1f)) }
                }
            }
            Text(s.reason, Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, color = c.onPrimaryContainer)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOfNotNull(s.top, s.bottom, s.shoes).forEach { ColorChip(it) }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (worn) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 56.dp).clip(CircleShape).background(c.tertiary).border(2.dp, c.onTertiary, CircleShape),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(DrobeIcons.Check, null, Modifier.size(20.dp), tint = c.onTertiary)
                        Text("Worn today", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), color = c.onTertiary)
                    }
                } else {
                    Button(onClick = onWear, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Text("Wear this", style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
                    }
                }
                if (onShowOthers != null) Surface(
                    onClick = onShowOthers,
                    shape = RoundedCornerShape(20.dp),
                    color = c.surfaceContainerLowest,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(DrobeIcons.Shuffle, "Show other picks") }
                }
            }
        }
        ScoreBadge(s.score, 76.dp, c.tertiary, c.onTertiary, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-12).dp), outline = c.onTertiary)
    }
}

/** Color dot plus name in a small pill. */
@Composable
private fun ColorChip(item: Item) {
    Row(
        Modifier.heightIn(min = 28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ColorDot(item.colorArgb, 16)
        Text(item.colorLabel, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
    }
}

@Composable
private fun MiniPick(s: Suggestion, worn: Boolean, bg: Color, fg: Color, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(26.dp)).background(bg).clickable(onClickLabel = "Show this pick", onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOfNotNull(s.top, s.bottom, s.shoes).forEach {
                ItemPhoto(it, Modifier.weight(1f).aspectRatio(1f), RoundedCornerShape(14.dp))
            }
            if (s.shoes == null) Spacer(Modifier.weight(1f)) // same tile size with or without shoes
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${s.score}", color = fg, fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 28.sp)
            Text(" / 100", Modifier.padding(bottom = 3.dp), color = fg, style = MaterialTheme.typography.labelSmall)
        }
        Text(s.reason, color = fg, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
        if (worn) Text("Worn today", color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun HistoryScreen(modifier: Modifier) {
    val dao = DrobeDb.dao(LocalContext.current)
    val items by remember { dao.items() }.collectAsState(initial = null)
    val logs by remember { dao.wearLogs() }.collectAsState(initial = null)
    LocalLifecycleOwner.current.lifecycle.currentStateAsState().value // fresh "today" after resume
    val byId = items?.associateBy { it.id } ?: return // wait for items, else every row flashes "Deleted item"
    val list = logs ?: return
    val today = LocalDate.now()
    val thisMonth = YearMonth.from(today)
    val months = remember(list) { list.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.date)) } }
    val monthFormat = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenTitle("fit history", Modifier.padding(bottom = 6.dp)) }
        item { WeekCard(today, list, Modifier.padding(bottom = 6.dp)) }
        if (list.isEmpty()) item { Text("Nothing worn yet. Tap \"Wear this\" on the Today tab.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        months.forEach { (month, monthLogs) ->
            if (month != thisMonth) item(key = "m$month") {
                Text(month.atDay(1).format(monthFormat), Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(monthLogs, key = { it.id }) { log ->
                LogRow(LocalDate.ofEpochDay(log.date), today, byId[log.topId], byId[log.bottomId], log.shoesId?.let(byId::get), log.shoesId)
            }
        }
    }
}

@Composable
private fun WeekCard(today: LocalDate, logs: List<WearLog>, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val start = today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1)
    val days = (0L..6L).map { start.plusDays(it) }
    val wornDays = logs.map { it.date }.toSet()
    val count = days.count { it.toEpochDay() in wornDays }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.primaryContainer).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("This week", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), color = c.onPrimaryContainer)
            Text(if (count == 1) "1 fit logged" else "$count fits logged", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.onPrimaryContainer)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEach { d ->
                val worn = d.toEpochDay() in wornDays
                val status = when {
                    worn -> "outfit logged"
                    d.isAfter(today) -> "coming up"
                    else -> "nothing logged"
                }
                val name = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) + if (d == today) ", today" else ""
                Column(
                    Modifier.clearAndSetSemantics { contentDescription = "$name: $status" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.onPrimaryContainer)
                    val dot = Modifier.size(34.dp)
                    Box(
                        when {
                            worn -> dot.clip(CircleShape).background(c.primary)
                            d == today -> dot.border(2.dp, c.onSurface, CircleShape)
                            d.isAfter(today) -> dot.dashedBorder(c.outline, 17.dp)
                            else -> dot.clip(CircleShape).background(c.surfaceContainerLowest)
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (worn) Icon(DrobeIcons.Check, null, Modifier.size(16.dp), tint = c.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LogRow(date: LocalDate, today: LocalDate, top: Item?, bottom: Item?, shoes: Item?, shoesId: Long?) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.surfaceContainer).padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.width(50.dp).clearAndSetSemantics { contentDescription = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("${date.dayOfMonth}", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 28.sp)
            Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Thumb(top)
            Thumb(bottom)
            if (shoesId != null) Thumb(shoes)
        }
        if (date == today) {
            Spacer(Modifier.weight(1f))
            Text(
                "today",
                Modifier.clip(CircleShape).background(c.tertiary).padding(horizontal = 10.dp, vertical = 4.dp),
                color = c.onTertiary, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}
