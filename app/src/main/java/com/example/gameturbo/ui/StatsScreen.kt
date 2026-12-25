package com.example.gameturbo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gameturbo.data.Prefs

@Composable
fun StatsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val rows = remember {
        Prefs.games(context).map { it to Prefs.stats(context, it) }
            .sortedByDescending { it.second.seconds }
    }
    val totalSeconds = rows.sumOf { it.second.seconds }
    val totalSessions = rows.sumOf { it.second.sessions }
    val maxSeconds = rows.maxOfOrNull { it.second.seconds }?.coerceAtLeast(1L) ?: 1L

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(top = 8.dp)) {
                Text(
                    "Statistik",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Ringkasan sesi bermain Anda.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            val pings = rows.mapNotNull { it.second.avgPing?.toDouble() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("$totalSessions", "Total Sesi", listOf(Color(0xFF6D3FE0), Color(0xFF3B2A99)), Modifier.weight(1f))
                SummaryCard(formatDuration(totalSeconds), "Total Playtime", listOf(Color(0xFF0E7490), Color(0xFF1D4ED8)), Modifier.weight(1f))
                SummaryCard(
                    if (pings.isEmpty()) "-" else "${pings.average().toInt()} ms", "Ping Rata-rata",
                    listOf(Color(0xFF15803D), Color(0xFF166534)), Modifier.weight(1f),
                )
            }
        }
        item { LagCard() }
        if (totalSeconds > 0) {
            item { DonutCard(rows.filter { it.second.seconds > 0 }, totalSeconds) }
        }
        if (rows.isEmpty()) {
            item {
                Text(
                    "Belum ada data. Tambahkan game di tab Beranda lalu mulai bermain.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(rows, key = { it.first }) { (pkg, st) ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(pkg)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(appLabel(context, pkg), style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${st.sessions} sesi · ping rata-rata ${st.avgPing?.let { "$it ms" } ?: "-"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            hoursText(st.seconds),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { st.seconds.toFloat() / maxSeconds },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
        }
    }
}

/** "2,5 jam" atau "40 menit" bila belum satu jam. */
private fun hoursText(seconds: Long): String =
    if (seconds < 3600) "${seconds / 60} menit"
    else String.format(java.util.Locale("id", "ID"), "%.1f jam", seconds / 3600.0)

private val SliceColors = listOf(
    Color(0xFFFF3D81), Color(0xFF00E5FF), Color(0xFFC6FF00), Color(0xFFFFB300), Color(0xFFFFFFFF),
)
private val OtherColor = Color(0xFF8A84B8)

/** Diagram lingkaran porsi waktu bermain per game, lengkap dengan logo dan durasi. */
@Composable
private fun DonutCard(rows: List<Pair<String, com.example.gameturbo.data.GameStats>>, total: Long) {
    val context = LocalContext.current
    val top = rows.take(5)
    val otherSeconds = rows.drop(5).sumOf { it.second.seconds }
    val slices = top.mapIndexed { i, r -> Triple(r.first, r.second.seconds, SliceColors[i]) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Porsi waktu per game", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth())
            Box(Modifier.padding(vertical = 16.dp).size(190.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(190.dp)) {
                    val stroke = 30.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    var start = -90f
                    val all = slices.map { it.second to it.third } +
                        (if (otherSeconds > 0) listOf(otherSeconds to OtherColor) else emptyList())
                    all.forEach { (sec, color) ->
                        val sweep = 360f * sec / total
                        drawArc(
                            color = color,
                            startAngle = start,
                            sweepAngle = (sweep - if (all.size > 1) 2f else 0f).coerceAtLeast(0.5f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke),
                        )
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatDuration(total), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text("total", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val legend = slices.map { Triple(it.first, it.second, it.third) }
            legend.forEach { (pkg, sec, color) ->
                LegendRow(color, sec, total) {
                    AppIcon(pkg, size = 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(appLabel(context, pkg), modifier = Modifier.weight(1f), maxLines = 1,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (otherSeconds > 0) {
                LegendRow(OtherColor, otherSeconds, total) {
                    Text("Lainnya", modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun LegendRow(
    color: Color, seconds: Long, total: Long,
    label: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        label()
        Text(
            "${formatDuration(seconds)} · ${(seconds * 100 / total)}%",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Kartu ringkasan berwarna gradasi di bagian atas Statistik. */
@Composable
private fun SummaryCard(value: String, label: String, colors: List<Color>, modifier: Modifier) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(Brush.linearGradient(colors))
            .padding(horizontal = 12.dp, vertical = 14.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color(0xCCFFFFFF),
            modifier = Modifier.padding(top = 2.dp))
    }
}

/** Ringkasan lonjakan ping: jaringan dan jam yang paling sering bermasalah. */
@Composable
private fun LagCard() {
    val context = LocalContext.current
    val parts = androidx.compose.runtime.remember {
        Prefs.lagLog(context).map { it.split("|") }.filter { it.size == 3 }
    }
    if (parts.isEmpty()) return
    val byNet = parts.groupingBy { it[1] }.eachCount().entries.sortedByDescending { it.value }
    val byHour = parts.groupingBy { it[0].takeLast(2) }.eachCount().maxByOrNull { it.value }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Riwayat lag", style = MaterialTheme.typography.titleSmall)
            Text(
                "${parts.size} lonjakan ping (150 ms ke atas atau timeout)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            byNet.take(3).forEach { Text("${it.key}: ${it.value}x") }
            byHour?.let { Text("Paling sering sekitar jam ${it.key}:00", modifier = Modifier.padding(top = 6.dp)) }
        }
    }
}
