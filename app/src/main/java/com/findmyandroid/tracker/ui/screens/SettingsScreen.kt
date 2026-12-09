package com.findmyandroid.tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findmyandroid.tracker.ble.RootHelper
import com.findmyandroid.tracker.ui.TrackerViewModel

@Composable
fun SettingsScreen(vm: TrackerViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Einstellungen", style = MaterialTheme.typography.headlineSmall)

        SectionCard("Darstellung in „Wo ist?“") {
            OutlinedTextField(
                value = s.deviceName,
                onValueChange = { v -> vm.update { it.copy(deviceName = v) } },
                label = { Text("Gerätename") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = s.emoji,
                onValueChange = { v -> vm.update { it.copy(emoji = v.take(2)) } },
                label = { Text("Emoji") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Name und Emoji gelten für den Desktop-/iCloud-Registrierungsweg (Schlüssel-Export). Das BLE-Beacon selbst überträgt keinen Klartextnamen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard("Rotation & Energie") {
            Text("Schlüsselrotation: alle ${s.rotationMinutes} min")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(15, 30, 60).forEachIndexed { i, min ->
                    SegmentedButton(
                        selected = s.rotationMinutes == min,
                        onClick = { vm.update { it.copy(rotationMinutes = min) } },
                        shape = SegmentedButtonDefaults.itemShape(i, 3)
                    ) { Text("$min") }
                }
            }
            Text("Sendeleistung / Intervall", modifier = Modifier.padding(top = 8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val modes = listOf("lowpower" to "Sparsam", "balanced" to "Balance", "lowlatency" to "Schnell")
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = s.advertiseIntervalMode == mode,
                        onClick = { vm.update { it.copy(advertiseIntervalMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(i, 3)
                    ) { Text(label) }
                }
            }
        }

        SectionCard("Funktionen") {
            SwitchRow("Tatsächlicher Akkustand", "Überträgt den echten Akku-Zustand als Statusbits im Beacon.", s.batteryInPayload) { v -> vm.update { it.copy(batteryInPayload = v) } }
            SwitchRow("GPS-Modus (lokal)", "Schreibt eigene GPS-Fixes lokal mit – unabhängig vom Apple-Netz. Verlässt das Gerät nicht.", s.gpsMode) { v -> vm.update { it.copy(gpsMode = v) } }
            SwitchRow("Bewegungssensor", "Senkt die Sendeleistung, wenn das Gerät länger ruhig liegt (Energiesparen).", s.motionMode) { v -> vm.update { it.copy(motionMode = v) } }
        }

        SectionCard("Experimentell") {
            val rooted = RootHelper.isRootAvailable()
            SwitchRow(
                "Root-Modus (MAC-Pinning)",
                if (rooted) "Versucht, die BLE-Adresse per HCI zu setzen – nötig für den echten Standort-Rückweg. Best-effort."
                else "Kein Root erkannt. Diese Option bleibt wirkungslos, bis ein Root-Zugang vorhanden ist.",
                s.rootMode && rooted,
                enabled = rooted
            ) { v -> vm.update { it.copy(rootMode = v) } }
        }

        Text(
            "Hinweis: Für den Hintergrundbetrieb sollte die Akku-Optimierung für diese App deaktiviert werden (Systemeinstellungen → Akku).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
