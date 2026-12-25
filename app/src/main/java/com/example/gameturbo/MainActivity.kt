package com.example.gameturbo

import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.gameturbo.service.BoosterService
import com.example.gameturbo.util.PrivateDns
import com.example.gameturbo.ui.GameTurboTheme
import com.example.gameturbo.ui.HomeScreen
import com.example.gameturbo.ui.SettingsScreen
import com.example.gameturbo.ui.StatsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Jika proses sebelumnya mati saat booster aktif, kembalikan DNS yang terubah
        // Mulai otomatis dimatikan sekali untuk semua pengguna; sekarang opsional di Pengaturan
        if (com.example.gameturbo.data.Prefs.getInt(this, "auto_reset_v20", 0) == 0) {
            com.example.gameturbo.data.Prefs.putInt(this, "auto_on", 0)
            com.example.gameturbo.data.Prefs.putInt(this, "auto_reset_v20", 1)
        }
        com.example.gameturbo.service.GameWatcherService.sync(this)
        if (BoosterService.activePackage.value == null) {
            PrivateDns.restore(this)
            com.example.gameturbo.data.Prefs.restoreDnd(this)
            com.example.gameturbo.data.Prefs.restoreBrightness(this)
        }
        setContent {
            GameTurboTheme { AppRoot() }
        }
    }
}

@Composable
private fun AppRoot() {
    val activity = LocalContext.current as ComponentActivity
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }

    // Muat ulang status izin setiap kali pengguna kembali ke aplikasi
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    val items = listOf(
        "Beranda" to Icons.Default.Home, "Pengaturan" to Icons.Default.Settings,
        "Statistik" to Icons.Default.Info,
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF120B30)) {
                items.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = Color(0x558B5CF6),
                            selectedIconColor = Color.White, selectedTextColor = Color.White,
                            unselectedIconColor = Color(0xFFB9AEE6), unselectedTextColor = Color(0xFFB9AEE6),
                        ),
                    )
                }
            }
        },
    ) { padding ->
        val content = Modifier.padding(padding).statusBarsPadding()
        when (tab) {
            0 -> HomeScreen(refreshKey = refreshKey, modifier = content)
            1 -> SettingsScreen(modifier = content)
            else -> StatsScreen(modifier = content)
        }
    }
}
