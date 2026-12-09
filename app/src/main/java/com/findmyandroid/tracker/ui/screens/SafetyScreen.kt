package com.findmyandroid.tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SafetyScreen() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Sicherheit & Transparenz", style = MaterialTheme.typography.headlineSmall)

        SectionCard("Was diese App wirklich kann") {
            Para("Die App sendet ein echtes, protokollkonformes Apple-Offline-Finding-Beacon (P-224, X9.63-KDF, Rotation). iPhones in der Nähe erkennen es und erzeugen verschlüsselte Standortberichte.")
        }

        SectionCard("Die zentrale Grenze (ohne Root)") {
            Para("Die ersten 6 Bytes des Find-My-Schlüssels stecken im Protokoll in der BLE-Werbe-Adresse. Android erlaubt keiner App, diese Adresse zu setzen oder zu lesen – das System vergibt eine zufällige Adresse. Folge: Die von iPhones hochgeladenen Berichte sind mit einem Schlüssel verschlüsselt, den du nicht kennst, und liegen unter einem unbekannten Hash. Der Standort-Rückweg ist ohne Root deshalb technisch unmöglich – das betrifft jedes Android-Projekt dieser Art.")
        }

        SectionCard("Wege zum funktionierenden Standort") {
            Para("1) Root-Modus: Mit Root kann die BLE-Adresse per HCI auf die ersten 6 Schlüssel-Bytes gesetzt werden (best-effort, da Androids BT-Stack sie überschreiben kann).")
            Para("2) Desktop-Weg: Exportiere die Schlüssel (Tab „Schlüssel“) und registriere/frage sie auf einem PC mit macless-haystack oder FindMy.py ab. Die Registrierung in Apples App nutzt private iCloud-Schnittstellen und braucht Apples CoreADI/Anisette-Pipeline, die nur auf dem Desktop läuft.")
        }

        SectionCard("Nicht möglich") {
            Para("Der native Kopplungsweg „Anderes Objekt hinzufügen“ in der „Wo ist?“-App setzt eine MFi-Zertifizierung und einen signierten Accessory-Handshake voraus. Das lässt sich ohne Apple-Zertifikat nicht nachbilden – auch das ESP32-Projekt registriert über iCloud, nicht über diesen Kopplungsweg.")
        }

        SectionCard("Schutz vor unerwünschtem Tracking") {
            Para("Dieses Gerät sendet ein auffindbares Beacon. Betreibe es nur an deinem eigenen Eigentum und nicht, um andere Personen ohne deren Wissen zu verfolgen – das ist in vielen Ländern strafbar.")
            Para("Der Tracker-Status ist jederzeit sichtbar (Benachrichtigung + Statusseite) und lässt sich mit einem Tippen sicher deaktivieren. Apples eigene „Unerwünschtes-Tracking“-Warnungen können dieses Beacon erkennen.")
        }

        SectionCard("Datenschutz") {
            Para("Apple-Zugangsdaten, private Schlüssel und Sitzungstokens verlassen das Gerät nie automatisch. Schlüssel liegen AES-GCM-verschlüsselt im Android-Keystore. Der Export wird nur manuell und von dir ausgelöst.")
        }

        Text(
            "Experimenteller Prototyp – nur für eigene Geräte und zu Forschungszwecken.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun Para(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
