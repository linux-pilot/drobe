package io.github.linuxpilot.drobe

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(modifier: Modifier) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(Alerts.enabled(context)) }
    var time by remember { mutableStateOf(Alerts.time(context)) }
    var canNotify by remember { mutableStateOf(Alerts.canNotify(context)) }
    var picking by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    fun update(newOn: Boolean, newTime: LocalTime) {
        on = newOn; time = newTime
        Alerts.save(context, newOn, newTime)
        if (newOn && !canNotify && Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Row(
            Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch) { update(it, time) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Morning alert", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = on, onCheckedChange = null)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Alert time", Modifier.weight(1f))
            OutlinedButton(enabled = on, onClick = { picking = true }) {
                Text(time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
            }
        }
        if (on && !canNotify) {
            Text("Notifications are off for Drobe, so the alert can't show. The app still works.", color = MaterialTheme.colorScheme.error)
        }
        Text("The alert may come a few minutes late to save battery.", style = MaterialTheme.typography.bodySmall)
        Text(PHOTO_TIP, style = MaterialTheme.typography.bodySmall)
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
