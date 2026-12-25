package com.example.gameturbo.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.gameturbo.data.Prefs
import com.example.gameturbo.service.BoosterService
import com.example.gameturbo.util.Permissions

@Composable
fun HomeScreen(refreshKey: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var games by remember { mutableStateOf(Prefs.games(context)) }
    var showSelection by remember { mutableStateOf(false) }
    var settingsFor by remember { mutableStateOf<String?>(null) }
    var showPermissions by remember { mutableStateOf(false) }
    var localRefresh by remember { mutableIntStateOf(0) }
    val active by BoosterService.activePackage.collectAsState()

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { localRefresh++ }

    // Dibaca ulang setiap activity kembali aktif (refreshKey) atau izin notifikasi berubah
    val key = refreshKey + localRefresh
    val notifOk = remember(key) { Permissions.notificationsGranted(context) }
    val dndOk = remember(key) { Permissions.dndGranted(context) }
    val overlayOk = remember(key) { Permissions.canOverlay(context) }
    val usageOk = remember(key) { Permissions.usageGranted(context) }
    val coreGranted = (Build.VERSION.SDK_INT < 33 || notifOk) && dndOk && overlayOk

    fun startGame(pkg: String) {
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch == null) {
            Toast.makeText(context, "Game tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            return
        }
        BoosterService.start(context, pkg)
        context.startActivity(launch)
    }

    if (showSelection) {
        AppSelectionScreen(
            selected = games,
            onToggle = { pkg, checked ->
                games = if (checked) {
                    if (pkg in games) games else games + pkg
                } else {
                    games - pkg
                }
                Prefs.saveGames(context, games)
            },
            onClose = { showSelection = false },
            modifier = modifier,
        )
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        ) {
            // Judul
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(
                        "Game Turbo",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Bermain lebih fokus, tanpa gangguan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Status booster
            item(span = { GridItemSpan(maxLineSpan) }) {
                val activeLabel = active?.let { appLabel(context, it) }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (active != null) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    ),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .background(
                                        if (active != null) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.outline,
                                        CircleShape
                                    )
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (activeLabel != null) "Booster aktif" else "Siap bermain",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.padding(top = 6.dp))
                        Text(
                            if (activeLabel != null) "Mengoptimalkan $activeLabel"
                            else "Pilih game di bawah, lalu tekan Mulai.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (active != null) {
                            Spacer(Modifier.padding(top = 12.dp))
                            OutlinedButton(onClick = { BoosterService.stop(context) }) {
                                Text("Hentikan booster")
                            }
                        }
                    }
                }
            }

            // Izin
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (coreGranted && !showPermissions) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Izin utama siap", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Notifikasi, Jangan Ganggu, dan overlay sudah aktif.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { showPermissions = true }) { Text("Lihat") }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Izin yang dibutuhkan",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                if (coreGranted) {
                                    TextButton(onClick = { showPermissions = false }) { Text("Tutup") }
                                }
                            }
                            if (Build.VERSION.SDK_INT >= 33) {
                                PermissionRow(
                                    title = "Notifikasi",
                                    desc = "Menampilkan tombol Hentikan di notifikasi.",
                                    granted = notifOk,
                                ) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                            }
                            PermissionRow(
                                title = "Jangan Ganggu",
                                desc = "Memblokir notifikasi dan panggilan selama bermain.",
                                granted = dndOk,
                            ) { Permissions.openDndSettings(context) }
                            PermissionRow(
                                title = "Tampil di atas aplikasi lain",
                                desc = "Untuk overlay info dan panel cepat.",
                                granted = overlayOk,
                            ) { Permissions.openOverlaySettings(context) }
                            PermissionRow(
                                title = "Akses penggunaan (opsional)",
                                desc = "Booster berhenti otomatis saat Anda keluar dari game.",
                                granted = usageOk,
                            ) { Permissions.openUsageSettings(context) }
                        }
                    }
                }
            }

            // Header daftar game
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Game saya",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = { showSelection = true }) { Text("Pilih game") }
                }
            }

            if (games.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Belum ada game. Tekan \"Pilih game\" untuk menampilkan semua aplikasi dan menceklis yang ingin dioptimalkan.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }

            items(games, key = { it }) { pkg ->
                GameTile(
                    pkg = pkg,
                    isActive = active == pkg,
                    anyActive = active != null,
                    hasProfile = Prefs.hasCustom(context, pkg),
                    onStart = { startGame(pkg) },
                    onStop = { BoosterService.stop(context) },
                    onSettings = { settingsFor = pkg },
                    onRemove = {
                        games = games - pkg
                        Prefs.saveGames(context, games)
                    },
                )
            }
        }
    }

    settingsFor?.let { pkg ->
        GameSettingsDialog(pkg = pkg, onDismiss = { settingsFor = null })
    }
}

@Composable
private fun GameTile(
    pkg: String,
    isActive: Boolean,
    anyActive: Boolean,
    hasProfile: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSettings: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(pkg, size = 56.dp)
            Spacer(Modifier.padding(top = 10.dp))
            Text(
                appLabel(context, pkg),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                if (hasProfile) "Profil khusus" else "Pengaturan global",
                style = MaterialTheme.typography.labelSmall,
                color = if (hasProfile) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.padding(top = 10.dp))
            if (isActive) {
                OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
            } else {
                Button(
                    onClick = onStart,
                    enabled = !anyActive,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Mulai") }
            }
            Row(horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = onSettings) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Pengaturan game",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Keluarkan dari daftar",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Text("Aktif", color = MaterialTheme.colorScheme.secondary)
        } else {
            OutlinedButton(onClick = onClick) { Text("Izinkan") }
        }
    }
}
