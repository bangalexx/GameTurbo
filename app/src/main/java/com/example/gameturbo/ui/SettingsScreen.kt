package com.example.gameturbo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gameturbo.data.BoosterSettings
import com.example.gameturbo.data.Prefs
import com.example.gameturbo.util.PrivateDns

@Composable
fun SettingsScreen(modifier: Modifier = Modifier, header: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    var s by remember { mutableStateOf(Prefs.settings(context)) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        header()
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(
                "Pengaturan",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Berlaku untuk semua game, kecuali game yang punya profil khusus (ikon roda gigi di Beranda).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsEditor(s) {
            s = it
            Prefs.saveSettings(context, it)
        }
        SectionCard("Tema warna") {
            val tctx = androidx.compose.ui.platform.LocalContext.current
            val current = ThemeState.get(tctx)
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
                ThemeState.DOTS.forEachIndexed { i, color ->
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { ThemeState.set(tctx, i) },
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.padding(2.dp).size(36.dp)
                                .background(color, androidx.compose.foundation.shape.CircleShape)
                                .border(
                                    if (i == current) 3.dp else 0.dp, androidx.compose.ui.graphics.Color.White,
                                    androidx.compose.foundation.shape.CircleShape,
                                )
                        )
                        Text(ThemeState.NAMES[i], style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text(
                "Warna panel melayang tidak ikut berubah.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard("Uji kecepatan DNS") {
            val result = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
            Text(
                "Menguji waktu sambung ke tiap penyedia DNS dari jaringanmu saat ini. Pilih yang paling cepat.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.material3.Button(
                onClick = {
                    result.value = "Menguji..."
                    Thread {
                        val lines = PrivateDns.presets.values.filter { it.second.isNotEmpty() }.map { p ->
                            val times = (1..3).mapNotNull {
                                runCatching {
                                    val t = System.nanoTime()
                                    java.net.Socket().use { s ->
                                        s.connect(java.net.InetSocketAddress(p.second, 853), 2000)
                                    }
                                    (System.nanoTime() - t) / 1_000_000
                                }.getOrNull()
                            }
                            p.first to (if (times.isEmpty()) null else times.average().toInt())
                        }.sortedBy { it.second ?: Int.MAX_VALUE }
                        val text = lines.joinToString("\n") { "${it.first}: ${it.second?.let { ms -> "$ms ms" } ?: "gagal"}" }
                        android.os.Handler(android.os.Looper.getMainLooper()).post { result.value = text }
                    }.start()
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Mulai uji") }
            if (result.value.isNotEmpty()) Text(result.value, modifier = Modifier.padding(top = 8.dp))
        }
        SectionCard("Bagikan aplikasi") {
            Text(
                "Kirim file aplikasi ini ke teman lewat Bluetooth, WhatsApp, Nearby Share, atau aplikasi lain.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.material3.Button(
                onClick = { com.example.gameturbo.util.ShareApp.share(context) },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Bagikan aplikasi") }
        }
        Spacer(Modifier.padding(8.dp))
    }
}

/** Editor pengaturan yang dipakai oleh layar global maupun profil per game. */
@Composable
fun SettingsEditor(
    s: BoosterSettings,
    onChange: (BoosterSettings) -> Unit,
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Fokus") {
            SwitchRow(
                "Blokir notifikasi (DND)",
                "Aktifkan mode Jangan Ganggu selama bermain, lalu pulihkan setelah selesai.",
                s.enableDnd,
            ) { onChange(s.copy(enableDnd = it)) }
            SwitchRow(
                "DND ketat",
                "Blokir semuanya kecuali alarm. Jika mati, pengecualian prioritas bawaan sistem tetap berlaku (mis. telepon favorit).",
                s.strictDnd,
            ) { onChange(s.copy(strictDnd = it)) }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val auto = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(Prefs.getInt(ctx, "auto_on", 0) == 1)
            }
            SwitchRow(
                "Mulai otomatis dari luar aplikasi",
                "Opsional, mati secara bawaan. Booster biasa hanya aktif saat game dibuka dari Game Turbo. Nyalakan ini kalau mau booster menyala juga saat game dibuka langsung dari layar utama (perlu izin akses penggunaan).",
                auto.value,
            ) {
                auto.value = it
                Prefs.putInt(ctx, "auto_on", if (it) 1 else 0)
                if (it && !com.example.gameturbo.util.Permissions.usageGranted(ctx))
                    com.example.gameturbo.util.Permissions.openUsageSettings(ctx)
                com.example.gameturbo.service.GameWatcherService.sync(ctx)
            }
        }

        SectionCard("Performa") {
            if (android.os.Build.VERSION.SDK_INT < 34) SwitchRow(
                "Tutup aplikasi latar belakang",
                "Menghentikan proses latar belakang aplikasi lain saat game dimulai.",
                s.killBackground,
            ) { onChange(s.copy(killBackground = it)) }
            SwitchRow(
                "Layar tetap menyala",
                "Mencegah layar mati saat bermain (membutuhkan overlay aktif).",
                s.keepScreenOn,
            ) { onChange(s.copy(keepScreenOn = it)) }
            SwitchRow(
                "Berhenti otomatis",
                "Matikan booster saat Anda keluar dari game (butuh izin Akses penggunaan).",
                s.autoStop,
            ) { onChange(s.copy(autoStop = it)) }
        }

        SectionCard("Tampilan di game") {
            SwitchRow(
                "Overlay info performa",
                "Tampilkan ping, RAM, suhu, dan baterai di atas game.",
                s.showOverlay,
            ) { onChange(s.copy(showOverlay = it)) }
            SwitchRow(
                "Panel cepat",
                "Ikon melayang untuk screenshot, rekam layar, dan stop booster. Menyelip ke tepi layar saat tidak dipakai; geser atau ketuk untuk memunculkannya lagi.",
                s.quickPanel,
            ) { onChange(s.copy(quickPanel = it)) }
        }

        SectionCard("Jaringan") {
            Text("DNS cepat (Private DNS)", style = MaterialTheme.typography.titleSmall)
            Text(
                "Mengganti DNS sistem selama bermain, lalu mengembalikannya. Bisa mempercepat " +
                    "resolusi nama server, tetapi tidak menurunkan ping ke server game.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrivateDns.presets.forEach { (code, pair) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onChange(s.copy(dnsMode = code)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = s.dnsMode == code, onClick = null)
                    Spacer(Modifier.width(10.dp))
                    Text(pair.first)
                }
            }
            if (s.dnsMode != "off" && !PrivateDns.canWrite(context)) {
                Text(
                    "Izin khusus belum diberikan. Sambungkan HP ke komputer (USB debugging) " +
                        "dan jalankan perintah berikut sekali saja:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                SelectionContainer {
                    Text(
                        PrivateDns.adbCommand(context),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
