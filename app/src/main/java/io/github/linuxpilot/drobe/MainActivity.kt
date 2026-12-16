package io.github.linuxpilot.drobe

import android.Manifest
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import android.os.Build

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Home),
    WARDROBE("Wardrobe", Icons.Filled.Star),
    PAIR("Pair", Icons.Filled.Favorite),
    HISTORY("History", Icons.Filled.DateRange),
    SETTINGS("Settings", Icons.Filled.Settings),
}

/** Item being edited: none, or 0 for a new item. */
private const val NO_EDIT = -1L

class MainActivity : ComponentActivity() {
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Alerts.schedule(this)
        if (savedInstanceState == null && Alerts.enabled(this) && !Alerts.canNotify(this) && Build.VERSION.SDK_INT >= 33) {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) // denied is fine: the app works without it
        }
        setContent { DrobeTheme { DrobeApp() } }
    }
}

@Composable
fun DrobeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun DrobeApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var editId by rememberSaveable { mutableLongStateOf(NO_EDIT) }

    if (editId != NO_EDIT) {
        ItemScreen(itemId = editId, onDone = { editId = NO_EDIT })
        return
    }
    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.label) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            Tab.WARDROBE -> WardrobeScreen(modifier, onAdd = { editId = 0 }, onEdit = { editId = it })
            Tab.PAIR -> PairScreen(modifier)
            Tab.TODAY -> TodayScreen(modifier, onAddClothes = { tab = Tab.WARDROBE; editId = 0 })
            Tab.HISTORY -> HistoryScreen(modifier)
            Tab.SETTINGS -> SettingsScreen(modifier)
        }
    }
}
