package com.findmyandroid.tracker.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.findmyandroid.tracker.ui.TrackerViewModel

@Composable
fun KeysScreen(vm: TrackerViewModel) {
    val context = LocalContext.current
    var exportJson by remember { mutableStateOf("") }
    var showRegen by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importResult by remember { mutableStateOf<String?>(null) }
    val hash = remember { vm.currentKeyHashHex() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Schlüssel & Export", style = MaterialTheme.typography.headlineSmall)

        InfoBanner(
            "Der Export enthält private Ortungsschlüssel. Niemals an fremde Server senden. Nutze ihn nur auf deinem eigenen PC für die Registrierung/den Standortabruf (macless-haystack · FindMy.py).",
        )

        SectionCard("Aktueller Schlüssel") {
            KeyValueRow("Kurve", "secp224r1 (P-224)")
            Text("SHA-256-Hash (Report-Lookup):", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Text(hash, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionCard("Export für Desktop-Registrierung") {
            Text(
                "Erzeugt JSON mit Master-Schlüssel, Seed und aktuellem Schlüssel. Damit kann ein PC den Eintrag in Apples „Wo ist?“ registrieren (ESP32-Methode) und Standortberichte abrufen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    exportJson = vm.exportJson()
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_SUBJECT, "findmy-android-keys.json")
                        putExtra(Intent.EXTRA_TEXT, exportJson)
                    }
                    context.startActivity(Intent.createChooser(send, "Schlüssel exportieren"))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Exportieren (Teilen)") }
            OutlinedButton(
                onClick = {
                    exportJson = vm.exportJson()
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("findmy-keys", exportJson))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("In Zwischenablage kopieren") }
            if (exportJson.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Text(exportJson, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        SectionCard("Registrierte Schlüssel importieren") {
            Text(
                "Für den CloudKit-Weg: Erst auf dem PC registrieren (ESP32-Projekt), dann die dort erzeugten Schlüssel hier einfügen. Der A71 sendet danach genau das in „Wo ist?“ registrierte Objekt. Format: JSON aus tools/header_to_app.py.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = importText,
                onValueChange = { importText = it },
                label = { Text("Schlüssel-JSON einfügen") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    importResult = vm.importFromJson(importText).fold(
                        onSuccess = { it },
                        onFailure = { "Fehler: ${it.message}" }
                    )
                },
                enabled = importText.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Importieren") }
            importResult?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }

        SectionCard("Zurücksetzen") {
            OutlinedButton(onClick = { showRegen = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Neue Schlüssel erzeugen")
            }
            Text(
                "Erzeugt ein frisches Schlüsselpaar. Ein bereits registrierter Eintrag wird damit nicht mehr auffindbar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showRegen) {
        AlertDialog(
            onDismissRequest = { showRegen = false },
            title = { Text("Neue Schlüssel?") },
            text = { Text("Dadurch werden die aktuellen Schlüssel ersetzt. Ein vorhandener Eintrag in „Wo ist?“ verliert die Verbindung.") },
            confirmButton = {
                TextButton(onClick = { vm.regenerateKeys(); showRegen = false }) { Text("Erzeugen") }
            },
            dismissButton = { TextButton(onClick = { showRegen = false }) { Text("Abbrechen") } }
        )
    }
}
