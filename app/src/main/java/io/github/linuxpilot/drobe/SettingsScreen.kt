package io.github.linuxpilot.drobe

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import org.json.JSONException
import java.io.IOException
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(modifier: Modifier, wallpaper: Boolean, onWallpaper: (Boolean) -> Unit) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(Alerts.enabled(context)) }
    var time by remember { mutableStateOf(Alerts.time(context)) }
    var canNotify by remember { mutableStateOf(Alerts.canNotify(context)) }
    var picking by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    // Coming back from system settings may have changed the permission.
    LifecycleResumeEffect(Unit) { canNotify = Alerts.canNotify(context); onPauseOrDispose { } }
    val c = MaterialTheme.colorScheme

    fun update(newOn: Boolean, newTime: LocalTime) {
        on = newOn; time = newTime
        Alerts.save(context, newOn, newTime)
        if (newOn && !canNotify && Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenTitle("settings")

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(c.inverseSurface).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch) { update(it, time) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Morning nudge", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = c.inverseOnSurface)
                Switch(
                    checked = on, onCheckedChange = null,
                    thumbContent = if (on) { { Icon(DrobeIcons.Check, null, Modifier.size(SwitchDefaults.IconSize)) } } else null,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = c.inversePrimary, checkedThumbColor = c.inverseSurface, checkedIconColor = c.inversePrimary,
                        uncheckedTrackColor = c.inverseSurface, uncheckedThumbColor = c.inverseOnSurface.copy(alpha = 0.7f),
                        uncheckedBorderColor = c.inverseOnSurface.copy(alpha = 0.7f),
                    ),
                )
            }
            val label = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
            val parts = Regex("""^(.*\d)(\D+)$""").find(label) // "7:30" + " AM": the suffix is drawn smaller
            Text(
                buildAnnotatedString {
                    if (parts == null) append(label)
                    else {
                        append(parts.groupValues[1])
                        withStyle(SpanStyle(fontSize = 24.sp, letterSpacing = 0.sp)) { append(parts.groupValues[2]) }
                    }
                },
                Modifier.alpha(if (on) 1f else 0.45f),
                style = MaterialTheme.typography.displaySmall, color = c.inversePrimary,
            )
            Text(
                "Your fit ideas, every morning. May come a few minutes late to save battery.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = c.inverseOnSurface.copy(alpha = 0.85f),
            )
            OutlinedButton(
                enabled = on, onClick = { picking = true },
                border = BorderStroke(1.5.dp, c.inverseOnSurface.copy(alpha = if (on) 0.7f else 0.3f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inverseOnSurface, disabledContentColor = c.inverseOnSurface.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp),
            ) { Text("Change time") }
        }

        if (on && !canNotify) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.secondaryContainer).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(DrobeIcons.BellOff, null, tint = c.onSecondaryContainer)
                Text(
                    "Notifications are off for Drobe, so the nudge can't show. The app still works.",
                    Modifier.weight(1f).padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = c.onSecondaryContainer,
                )
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text("Turn on", color = c.onSecondaryContainer) }
            }
        }

        if (Build.VERSION.SDK_INT >= 31) {
            val wall = remember(context) { dynamicLightColorScheme(context) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.surfaceContainer).padding(14.dp).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("App colors", Modifier.padding(start = 4.dp, bottom = 2.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp))
                ThemeOption("Drobe lilac", listOf(Color(0xFF5B3FD6), Color(0xFFD9F56B), Color(0xFFFFD8EC)), !wallpaper) { onWallpaper(false) }
                ThemeOption("Match my wallpaper", listOf(wall.primary, wall.primaryContainer, wall.tertiaryContainer), wallpaper) { onWallpaper(true) }
            }
        }

        UpdatesCard()

        Text(
            "No account, no ads. Your photos stay on your phone. Drobe goes online for app updates, to download the background remover, and to look up color names you type.\nTip: $PHOTO_TIP",
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
    }

    if (picking) {
        val state = rememberTimePickerState(time.hour, time.minute)
        AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { picking = false; update(on, LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
}

@Composable
private fun UpdatesCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var auto by remember { mutableStateOf(Updates.enabled(context)) }
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Updates.Release?>(null) }
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.surfaceContainer).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().toggleable(value = auto, role = Role.Switch) { auto = it; Updates.setEnabled(context, it) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Check for updates", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp))
            Switch(checked = auto, onCheckedChange = null)
        }
        Text(
            "Once a day, looks for a new version on GitHub and offers to install it. You have version ${Updates.installedVersion(context)}.",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = c.onSurfaceVariant,
        )
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)) }
        OutlinedButton(
            enabled = !checking,
            onClick = {
                scope.launch {
                    checking = true; status = "Checking…"
                    status = try {
                        found = Updates.check(context)
                        if (found == null) "You have the latest version." else null
                    } catch (_: IOException) { "Couldn't reach GitHub. Check your connection." }
                    catch (_: JSONException) { "GitHub sent an answer Drobe can't read. Try again later." }
                    checking = false
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Check now") }
    }
    found?.let { UpdateDialog(it) { found = null } }
}

@Composable
private fun ThemeOption(label: String, dots: List<Color>, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(c.surfaceContainerLowest)
            .border(2.dp, if (selected) c.onSurface else Color.Transparent, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 48.dp, height = 20.dp)) {
            dots.forEachIndexed { i, color ->
                Box(Modifier.offset(x = (i * 14).dp).size(20.dp).border(2.dp, c.surfaceContainerLowest, CircleShape).clip(CircleShape).background(color))
            }
        }
        Text(label, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.onSurface))
    }
}
