package com.findmyandroid.tracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findmyandroid.tracker.ui.TrackerViewModel

@Composable
fun HomeScreen(vm: TrackerViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val runtime by vm.runtime.collectAsStateWithLifecycle()
    val canBroadcast = vm.canBroadcast()
    val active = runtime.actuallyAdvertising && runtime.desiredRunning

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "FindMy Android",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp)
        )

        val ring = if (active) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant
        Box(
            Modifier
                .size(180.dp)
                .clip(CircleShape)
                .background(ring),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(settings.emoji, fontSize = 56.sp)
                Text(
                    if (active) "Sendet" else "Inaktiv",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(settings.deviceName, style = MaterialTheme.typography.titleLarge)

        if (!canBroadcast) {
            InfoBanner("Dieses Gerät meldet keine BLE-Advertising-Unterstützung. Der Tracker kann nicht senden. Details unter Diagnose.")
        }

        if (active) {
            OutlinedButton(
                onClick = { vm.stop() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Tracker sicher deaktivieren") }
        } else {
            Button(
                onClick = { vm.start() },
                enabled = canBroadcast,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors()
            ) { Text("Tracker starten") }
        }

        SectionCard("Status") {
            KeyValueRow("Senden", if (active) "aktiv" else "aus")
            KeyValueRow("Schlüsselrotation", "#${runtime.rotationIndex}  ·  alle ${settings.rotationMinutes} min")
            val hash = runtime.currentKeyHashHex.ifEmpty { vm.currentKeyHashHex() }
            KeyValueRow("Schlüssel-Hash", hash.take(16) + "…")
            runtime.lastError?.let {
                KeyValueRow("Fehler", it, valueColor = MaterialTheme.colorScheme.error)
            }
        }

        InfoBanner(
            "Standort-Hinweis: Ohne Root kann Android die BLE-Adresse nicht setzen. iPhones in der Nähe sehen dieses Beacon, aber die Standortberichte lassen sich nicht entschlüsseln. Für den vollen Standort-Rückweg Root-Modus (Einstellungen) oder den Desktop-Weg (Schlüssel-Export) nutzen.",
            tone = BannerTone.Neutral
        )
    }
}
