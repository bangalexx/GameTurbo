package com.example.gameturbo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.gameturbo.data.Prefs

/** Dialog profil pengaturan khusus untuk satu game. */
@Composable
fun GameSettingsDialog(pkg: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var custom by remember { mutableStateOf(Prefs.hasCustom(context, pkg)) }
    var s by remember { mutableStateOf(Prefs.settings(context, pkg)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appLabel(context, pkg)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Profil khusus game ini", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (custom) "Memakai pengaturan sendiri."
                            else "Memakai pengaturan global.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = custom,
                        onCheckedChange = { on ->
                            if (on) {
                                // Mulai dari salinan pengaturan global
                                val base = Prefs.settings(context, null)
                                Prefs.saveSettings(context, base, pkg)
                                Prefs.setCustom(context, pkg, true)
                                s = base
                            } else {
                                Prefs.setCustom(context, pkg, false)
                                s = Prefs.settings(context, null)
                            }
                            custom = on
                        },
                    )
                }
                if (custom) {
                    Spacer(Modifier.padding(2.dp))
                    SettingsEditor(s) {
                        s = it
                        Prefs.saveSettings(context, it, pkg)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Selesai") } },
    )
}
