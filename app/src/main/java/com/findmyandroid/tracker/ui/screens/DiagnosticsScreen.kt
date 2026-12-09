package com.findmyandroid.tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.findmyandroid.tracker.ble.CapabilityItem
import com.findmyandroid.tracker.ui.TrackerViewModel

@Composable
fun DiagnosticsScreen(vm: TrackerViewModel) {
    val items = remember { vm.capabilities() }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Bluetooth-Diagnose", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Prüft, ob der Controller des Geräts die für ein Find-My-Beacon nötigen BLE-Funktionen beherrscht.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SectionCard("Kompatibilität") {
            items.forEach { CapabilityRow(it) }
        }
        InfoBanner(
            "Die Zeile „Kontrolle über BLE-Adresse“ ist der Knackpunkt: Sie entscheidet, ob der Standort-Rückweg funktioniert.",
            tone = BannerTone.Neutral
        )
    }
}

@Composable
private fun CapabilityRow(item: CapabilityItem) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        val (icon, tint) = when {
            item.warning -> Icons.Filled.Info to MaterialTheme.colorScheme.tertiary
            item.ok -> Icons.Filled.CheckCircle to MaterialTheme.colorScheme.primary
            else -> Icons.Filled.Error to MaterialTheme.colorScheme.error
        }
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Column {
            Text(item.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                item.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
