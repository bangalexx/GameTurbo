package com.example.gameturbo.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gameturbo.data.GameStats
import com.example.gameturbo.data.Prefs
import com.example.gameturbo.service.BoosterService

private val Violet = Color(0xFF8B5CF6)
private val Cyan = Color(0xFF22D3EE)
private val Green = Color(0xFF22C55E)
private val Gold = Color(0xFFFFC107)

@Composable
private fun GradCard(colors: List<Color>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.clip(shape).background(Brush.linearGradient(colors)).border(1.dp, Color(0x338B5CF6), shape)
    ) { content() }
}

private class Totals(val seconds: Long, val sessions: Long, val ping: Int?, val rows: List<Pair<String, GameStats>>)

private fun loadTotals(c: Context): Totals {
    val rows = Prefs.games(c).map { it to Prefs.stats(c, it) }.sortedByDescending { it.second.seconds }
    val pings = rows.mapNotNull { it.second.avgPing?.toDouble() }
    return Totals(
        rows.sumOf { it.second.seconds }, rows.sumOf { it.second.sessions.toLong() },
        if (pings.isEmpty()) null else pings.average().toInt(), rows,
    )
}

/** Level naik tiap 5 jam bermain. Mengembalikan level dan kemajuan menuju level berikut (0..1). */
private fun levelOf(seconds: Long): Pair<Int, Float> {
    val hours = seconds / 3600.0
    return (1 + (hours / 5).toInt()) to ((hours % 5) / 5).toFloat()
}

@Composable
fun DashboardScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val t = remember { loadTotals(context) }
    val active by BoosterService.activePackage.collectAsState()
    val (level, progress) = levelOf(t.seconds)
    val nick = Prefs.getString(context, "nick", "Gamer")

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    buildAnnotatedString {
                        append("Game"); withStyle(SpanStyle(color = Cyan)) { append("Turbo") }
                    },
                    fontSize = 28.sp, fontWeight = FontWeight.Bold,
                )
                Text("Boost \u2022 Monitor \u2022 Optimize", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            if (active != null) {
                Text(
                    "\u25CF Booster aktif", color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Green.copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        GradCard(listOf(Color(0xFF2A1A6E), Color(0xFF160F3C)), Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(nick, 64)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(nick, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Lv.$level", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50))
                            .background(Violet).padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                    LinearProgressIndicator(
                        progress = { progress }, color = Cyan, trackColor = Color(0x33FFFFFF),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                    Text("Menuju Lv.${level + 1}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("${t.sessions}", "Total Sesi", listOf(Color(0xFF6D3FE0), Color(0xFF3B2A99)), Modifier.weight(1f))
            StatCard(formatDuration(t.seconds), "Total Playtime", listOf(Color(0xFF0E7490), Color(0xFF1D4ED8)), Modifier.weight(1f))
            StatCard(t.ping?.let { "$it ms" } ?: "-", "Ping Rata-rata", listOf(Color(0xFF15803D), Color(0xFF166534)), Modifier.weight(1f))
        }

        Text("\u2605 Game Favorit", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        val top = t.rows.filter { it.second.seconds > 0 }.take(4)
        if (top.isEmpty()) {
            Text("Belum ada riwayat. Tambahkan game di tab Game, lalu mulai bermain.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                top.forEach { (pkg, st) ->
                    GradCard(listOf(Color(0xFF241A56), Color(0xFF160F38)), Modifier.weight(1f)) {
                        Column(Modifier.padding(10.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            AppIcon(pkg, size = 52.dp)
                            Text(appLabel(LocalContext.current, pkg), fontSize = 12.sp, maxLines = 1,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                            Text(formatDuration(st.seconds), fontSize = 11.sp, color = Cyan)
                        }
                    }
                }
                repeat(4 - top.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.padding(8.dp))
    }
}

@Composable
private fun StatCard(value: String, label: String, colors: List<Color>, modifier: Modifier) {
    GradCard(colors, modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, fontSize = 11.sp, color = Color(0xCCFFFFFF), modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun Avatar(name: String, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Violet, Cyan))),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.firstOrNull()?.uppercase() ?: "G", fontSize = (size / 2).sp, fontWeight = FontWeight.Bold)
    }
}

private class Ach(val title: String, val desc: String, val progress: Long, val target: Long)

@Composable
fun AchievementsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val t = remember { loadTotals(context) }
    val hours = t.seconds / 3600
    val best = (t.rows.maxOfOrNull { it.second.seconds } ?: 0L) / 3600
    val list = listOf(
        Ach("Pemanasan", "Bermain total 1 jam", hours, 1),
        Ach("Gamer Rajin", "Bermain total 10 jam", hours, 10),
        Ach("Veteran", "Bermain total 50 jam", hours, 50),
        Ach("Legenda", "Bermain total 100 jam", hours, 100),
        Ach("Sesi Pertama", "Selesaikan 1 sesi booster", t.sessions, 1),
        Ach("Rutin", "Selesaikan 25 sesi", t.sessions, 25),
        Ach("Konsisten", "Selesaikan 100 sesi", t.sessions, 100),
        Ach("Kolektor", "Daftarkan 3 game", t.rows.size.toLong(), 3),
        Ach("Setia", "10 jam di satu game", best, 10),
    )
    val done = list.count { it.progress >= it.target }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Pencapaian", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("$done dari ${list.size} terbuka", color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.forEach { a ->
            val ok = a.progress >= a.target
            GradCard(listOf(Color(0xFF241A56), Color(0xFF160F38)), Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(if (ok) Gold.copy(alpha = 0.2f) else Color(0x22FFFFFF)),
                        contentAlignment = Alignment.Center,
                    ) { Text("\u2605", fontSize = 22.sp, color = if (ok) Gold else Color(0x55FFFFFF)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.title, fontWeight = FontWeight.SemiBold)
                        Text(a.desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LinearProgressIndicator(
                            progress = { (a.progress.toFloat() / a.target).coerceIn(0f, 1f) },
                            color = if (ok) Gold else Violet, trackColor = Color(0x33FFFFFF),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    Text(
                        "${minOf(a.progress, a.target)}/${a.target}", fontSize = 12.sp,
                        modifier = Modifier.padding(start = 10.dp), color = if (ok) Gold else Color(0xFFB9AEE6),
                    )
                }
            }
        }
        Spacer(Modifier.padding(8.dp))
    }
}

/** Kartu profil di bagian atas tab Profil (di atas pengaturan). */
@Composable
fun ProfileHeader() {
    val context = LocalContext.current
    val t = remember { loadTotals(context) }
    var nick by remember { mutableStateOf(Prefs.getString(context, "nick", "Gamer")) }
    val (level, progress) = levelOf(t.seconds)
    GradCard(listOf(Color(0xFF2A1A6E), Color(0xFF160F3C)), Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(nick, 56)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Lv.$level", color = Cyan, fontWeight = FontWeight.Bold)
                    Text("${formatDuration(t.seconds)} bermain \u00B7 ${t.sessions} sesi", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LinearProgressIndicator(
                progress = { progress }, color = Cyan, trackColor = Color(0x33FFFFFF),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            OutlinedTextField(
                value = nick,
                onValueChange = { nick = it.take(20); Prefs.putString(context, "nick", nick) },
                label = { Text("Nama panggilan") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}
