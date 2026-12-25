package com.example.gameturbo.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Palet gelap ungu dengan aksen cyan dan hijau, mengikuti desain GameStats.
private val TurboColors = darkColorScheme(
    primary = Color(0xFF8B5CF6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF3B1C8C),
    onPrimaryContainer = Color(0xFFEDE4FF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF04222B),
    secondaryContainer = Color(0xFF0E4A5C),
    onSecondaryContainer = Color(0xFFCFF6FF),
    tertiary = Color(0xFF22C55E),
    background = Color(0xFF0B0720),
    onBackground = Color(0xFFEAEAFB),
    surface = Color(0xFF160F38),
    onSurface = Color(0xFFEAEAFB),
    surfaceVariant = Color(0xFF241A56),
    onSurfaceVariant = Color(0xFFB9AEE6),
    outline = Color(0xFF4B3A99),
    outlineVariant = Color(0xFF30226A),
    error = Color(0xFFFF6B6B),
)
private val TurboShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

/** Pilihan tema: 0 ungu, 1 biru, 2 hijau, 3 pink. */
object ThemeState {
    val NAMES = listOf("Ungu", "Biru", "Hijau", "Pink")
    val DOTS = listOf(0xFF8B5CF6, 0xFF3B82F6, 0xFF22C55E, 0xFFEC4899).map { Color(it) }
    private val state = androidx.compose.runtime.mutableStateOf(-1)

    fun get(c: android.content.Context): Int {
        if (state.value < 0) state.value = com.example.gameturbo.data.Prefs.getInt(c, "theme", 0)
        return state.value
    }

    fun set(c: android.content.Context, i: Int) {
        com.example.gameturbo.data.Prefs.putInt(c, "theme", i)
        state.value = i
    }
}

private fun schemeFor(i: Int) = when (i) {
    1 -> TurboColors.copy(
        primary = Color(0xFF3B82F6), primaryContainer = Color(0xFF1E3A8A), secondary = Color(0xFF22D3EE),
        background = Color(0xFF06122B), surface = Color(0xFF0E2250), surfaceVariant = Color(0xFF15306E),
        outline = Color(0xFF2D4F9E), outlineVariant = Color(0xFF1F3A7D),
    )
    2 -> TurboColors.copy(
        primary = Color(0xFF22C55E), primaryContainer = Color(0xFF14532D), secondary = Color(0xFFA3E635),
        onPrimary = Color(0xFF04150E), background = Color(0xFF04150E), surface = Color(0xFF0B2A1D),
        surfaceVariant = Color(0xFF123D2A), outline = Color(0xFF2F7A52), outlineVariant = Color(0xFF1C4D35),
    )
    3 -> TurboColors.copy(
        primary = Color(0xFFEC4899), primaryContainer = Color(0xFF831843), secondary = Color(0xFFFBBF24),
        background = Color(0xFF1A0614), surface = Color(0xFF2E0C27), surfaceVariant = Color(0xFF45103A),
        outline = Color(0xFF9D2B76), outlineVariant = Color(0xFF6B1B52),
    )
    else -> TurboColors
}

@Composable
fun GameTurboTheme(content: @Composable () -> Unit) {
    val index = ThemeState.get(androidx.compose.ui.platform.LocalContext.current)
    MaterialTheme(colorScheme = schemeFor(index), shapes = TurboShapes, content = content)
}
