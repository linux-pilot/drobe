package io.github.linuxpilot.drobe

import android.Manifest
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", DrobeIcons.Today),
    WARDROBE("Closet", DrobeIcons.Closet),
    PAIR("Pair", DrobeIcons.Pair),
    HISTORY("History", DrobeIcons.History),
    SETTINGS("Settings", DrobeIcons.Settings),
}

/** Item being edited: none, or 0 for a new item. */
private const val NO_EDIT = -1L

class MainActivity : ComponentActivity() {
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Alerts.schedule(this)
        lifecycleScope.launch(Dispatchers.IO) { deleteUnusedPhotos(applicationContext) }
        if (savedInstanceState == null && Alerts.enabled(this) && !Alerts.canNotify(this) && Build.VERSION.SDK_INT >= 33) {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) // denied is fine: the app works without it
        }
        setContent {
            val context = LocalContext.current
            var wallpaper by rememberSaveable { mutableStateOf(Look.wallpaper(context)) }
            DrobeTheme(wallpaper) {
                DrobeApp(wallpaper, onWallpaper = { Look.setWallpaper(context, it); wallpaper = it })
                AutoUpdateCheck()
            }
        }
    }
}

@Composable
fun DrobeApp(wallpaper: Boolean, onWallpaper: (Boolean) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var editId by rememberSaveable { mutableLongStateOf(NO_EDIT) }

    if (editId != NO_EDIT) {
        ItemScreen(itemId = editId, onDone = { editId = NO_EDIT })
        return
    }
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                val c = MaterialTheme.colorScheme
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = c.onPrimary, indicatorColor = c.primary,
                            selectedTextColor = c.onSurface, unselectedIconColor = c.onSurfaceVariant, unselectedTextColor = c.onSurfaceVariant,
                        ),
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
            Tab.SETTINGS -> SettingsScreen(modifier, wallpaper, onWallpaper)
        }
    }
}
