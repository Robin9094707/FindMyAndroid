# FindMy Android — Android-Smartphone als Apple-„Wo ist?"-Tracker

Experimenteller, nativer Android-Prototyp (Kotlin + Jetpack Compose, Material 3 / Material You),
der ein Android-Telefon — getestet auf dem Ziel **Samsung Galaxy A71** — in ein
**Apple-Find-My-kompatibles BLE-Beacon** verwandelt. Die App sendet echte, protokollkonforme
Offline-Finding-Werbung (P-224, X9.63-KDF, automatische Schlüsselrotation). iPhones in der Nähe
erzeugen daraus verschlüsselte Standortberichte.

> **Das ist kein Simulator.** Das Beacon ist echt und für Apple-Geräte sichtbar. Die kryptografischen
> Schlüssel sind **byte-kompatibel** mit dem OpenHaystack-/FindMy.py-Ökosystem (durch einen
> Known-Answer-Test zwischen App und `tools/derive_keys.py` bewiesen). Wo etwas technisch **nicht**
> geht, steht es unten klar dokumentiert — mit funktionierenden Alternativen.

---

## ⚠️ Die wichtigste technische Wahrheit zuerst

Im Find-My-Protokoll stecken die **ersten 6 Bytes des Schlüssels in der BLE-Werbe-MAC-Adresse**,
die restlichen 22 Bytes im Payload. Ein iPhone baut daraus den vollen Schlüssel zusammen,
verschlüsselt seinen Standort damit und lädt ihn zu Apple.

**Android erlaubt keiner normalen App, die BLE-Werbe-Adresse zu setzen oder zu lesen** — das System
vergibt eine zufällige Adresse und rotiert sie selbst. Das sieht man auch im Referenzprojekt
*OpenFindMy*, das eine MAC berechnet, sie aber nie benutzen kann.

**Folge:** Ohne Root sind die hochgeladenen Berichte mit einem Schlüssel verschlüsselt, den du nicht
kennst, und liegen unter einem unbekannten Hash. **Der Standort-Rückweg ist ohne Root technisch
unmöglich.** Das betrifft *jedes* Android-Projekt dieser Art — es ist eine Plattform-Grenze, kein Bug.

| Ziel | Status |
|---|---|
| Echtes Find-My-Beacon senden (iPhones sehen es) | ✅ funktioniert, **ohne Root** |
| Standort entschlüsseln / anzeigen | ⚠️ nur mit **Root** (HCI-MAC-Pinning, best-effort) oder über den **Desktop-Weg** |
| Natives „Anderes Objekt hinzufügen" (Pairing in der App) | ❌ braucht **MFi-Zertifizierung** — nicht nachbildbar |
| Registrierung in „Wo ist?" über private iCloud-API | ⚠️ braucht Apples **CoreADI/Anisette-Pipeline (x86-Desktop)** — läuft nicht auf dem Handy; App exportiert die Schlüssel dafür |
| Autostart, Hintergrund, Rotation, Diagnose, Name/Emoji, Akku, GPS, Bewegung | ✅ nativ umgesetzt |

Warum nicht einfach auf dem Handy registrieren? Apples private iCloud-Registrierung (die
ESP32-Methode) braucht Apples **CoreADI**-Binaries unter x86-Emulation (Anisette-Header),
Zwei-Faktor-Login und Keychain-Recovery. Dieser Stack läuft nur auf einem Linux-/macOS-**Desktop**,
nicht sinnvoll auf Android. Deshalb trennt dieses Projekt sauber:
**Android = Beacon**, **Desktop = Registrierung + Standortabruf**.

---

## Was die App kann (nativ, umgesetzt)

- **Echtes Apple-Offline-Finding-Beacon** mit korrektem Payload (`0x12 0x19 …`), Company-ID `0x004C`.
- **Automatische Schlüsselrotation** (P-224, X9.63-KDF, Standard alle 15 min; 15/30/60 wählbar).
- **Hintergrunddienst** als Foreground-Service, läuft bei ausgeschaltetem Display weiter.
- **Automatischer Start nach Neustart** (`BootReceiver`, auch nach App-Update).
- **Energiesparmodi** (Sparsam / Balance / Schnell) für das Sendeintervall.
- **Eigener Gerätename & Emoji** (für den Registrierungsweg).
- **Tatsächlicher Akkustand** als Statusbits im Beacon (optional).
- **Optionaler GPS-Modus**: schreibt eigene GPS-Fixes **lokal** mit (`gps_log.csv`), verlässt das Gerät nie.
- **Optionaler Bewegungssensor**: senkt die Sendeleistung, wenn das Gerät ruht (Energiesparen).
- **Bluetooth-Diagnose & Kompatibilitätsprüfung** mit klarer Anzeige der MAC-Grenze.
- **Sichtbarer Status + sichere Deaktivierung** (Benachrichtigung mit Stopp-Aktion, Statusseite).
- **Schutz vor unerwünschtem Tracking**: Hinweise + jederzeit sichtbarer, deaktivierbarer Status.
- **Sichere Schlüsselablage**: Master-Schlüssel & Seed liegen **AES-GCM-verschlüsselt im Android-Keystore**.
- **Optionaler Root-Modus**: versucht per HCI (`LE_Set_Random_Address`) die MAC zu pinnen → ermöglicht
  den echten Standort-Rückweg (best-effort; Androids BT-Stack kann die Adresse überschreiben).
- **Schlüssel-Export** als JSON für den Desktop-Registrierungs-/Abrufweg.

---

## Build & Installation

Voraussetzungen: Android SDK (Platform 35, Build-Tools 35), JDK 17+.

```bash
# local.properties anlegen (wird nicht eingecheckt):
echo "sdk.dir=/pfad/zum/Android/Sdk" > local.properties
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Auf dem Galaxy A71: App öffnen → Berechtigungen (Bluetooth, Benachrichtigungen, ggf. Standort)
erlauben → **Diagnose** prüfen → **Tracker starten**. Für dauerhaften Hintergrundbetrieb die
Akku-Optimierung für die App deaktivieren (Android-Systemeinstellungen → Akku).

```bash
./gradlew :app:testDebugUnitTest   # Krypto-Tests inkl. Known-Answer-Vektor
```

---

## In „Wo ist?" registrieren (CloudKit) — der empfohlene Weg

Die **Registrierung in Apples App ist unabhängig vom Senden und braucht KEIN Root.** Sie läuft
einmalig auf einem Linux-PC mit deinem Apple-Login und schreibt die Beacon-Schlüssel per CloudKit
in dein iCloud. Danach importiert der A71 genau diese Schlüssel und sendet sie.

**Richtung:** Desktop erzeugt + registriert die Schlüssel → App **importiert** sie
(nicht umgekehrt). So sendet das Handy exakt das in „Wo ist?" registrierte Objekt.

```text
┌── Linux-PC (einmalig) ───────────────┐      ┌── Galaxy A71 ───────────────┐
│ esp32-findmy-integration             │      │ FindMy-Android-App          │
│  scripts/setup.sh                    │      │                             │
│  scripts/login.sh      (Apple-2FA)   │      │                             │
│  scripts/register.sh prepare \       │      │                             │
│     --name "A71" --emoji 📍          │      │                             │
│  scripts/register.sh apply ──────────┼─► CloudKit ─► erscheint in „Wo ist?"│
│  python host/key_header.py           │      │                             │
│  python <dein-repo>/tools/\          │      │                             │
│     header_to_app.py \               │      │                             │
│     firmware/include/device_secrets.h│      │                             │
│       > keys.json ───────────────────┼─────►│ Schlüssel → Importieren     │
└──────────────────────────────────────┘      │ → Tracker starten (sendet)  │
                                               └─────────────────────────────┘
```

Konkrete Schritte:

1. **PC-Registrierung** (ESP32-Projekt, Linux, Python 3.12, `uv`, `7z`): `setup.sh` → `login.sh`
   (Apple-Account + 2FA) → `register.sh prepare --name "A71" --emoji 📍` → `register.sh apply`.
   → Das Objekt erscheint in der „Wo ist?"-App (Name/Emoji editierbar).
2. **Schlüssel für die App exportieren**: `python host/key_header.py` erzeugt
   `firmware/include/device_secrets.h`. Dann:
   ```bash
   python3 tools/header_to_app.py /pfad/esp32/firmware/include/device_secrets.h \
       --name "A71" --emoji 📍 > keys.json
   ```
3. **In der App importieren**: Tab **Schlüssel** → *Registrierte Schlüssel importieren* → `keys.json`
   einfügen → *Importieren* → **Tracker starten**.

### Voraussetzungen & Grenzen der Registrierung (ehrlich)

- Eigener **Apple-Account mit 2FA** und ein per iCloud-Keychain **wiederherstellbares Gerät**
  (dessen **Entsperrcode** du kennst). Eine bestehende **BeaconStore-Zone** im Account ist nötig
  (durch ein echtes Apple-Gerät/AirTag-Ökosystem vorhanden). Leere/neue Accounts sind unbestätigt.
- Läuft nur auf **Desktop** (Apples CoreADI/Anisette unter x86-Emulation), nicht auf dem Handy.
- Nutzt **private Apple-Schnittstellen** — experimentell, kann sich jederzeit ändern, nur für den
  eigenen Account/eigenes Gerät.
- **Kein Root nötig für die Registrierung.** Root (bzw. korrekte Sende-MAC) ist nur für die
  **Standortanzeige** nötig — siehe unten.

### Zeigt es dann auch den Standort?

- **Sichtbar als Objekt:** ja, sobald registriert (unabhängig von Root).
- **Echter Standort:** nur, wenn die gesendete BLE-MAC zu den Schlüssel-Bytes passt. Ohne Root
  ersetzt Android die MAC → es entstehen keine entschlüsselbaren Berichte → das Objekt bleibt ohne
  Position. Mit **Root-Modus** (MAC-Pinning) oder mit echter Hardware (ESP32 für ~5 €) funktioniert
  der Standort voll.

Berichte selbst abrufen/entschlüsseln (statt in der iPhone-App): `tools/derive_keys.py keys.json`
liefert die Hashes/privaten Schlüssel je Rotation für **macless-haystack** / **FindMy.py**.

---

## Sicherheit & Recht

- Apple-Zugangsdaten, private Schlüssel und Sitzungstokens verlassen das Gerät **nie automatisch**.
  Schlüssel liegen AES-GCM-verschlüsselt im Android-Keystore; der Export ist stets manuell.
- Betreibe das Beacon nur an **eigenem Eigentum**. Das heimliche Verfolgen anderer Personen ist in
  vielen Ländern strafbar. Apples „Unerwünschtes-Tracking"-Warnungen können dieses Beacon erkennen.
- Experimenteller Prototyp, nur für eigene Geräte und Forschung. Apple kann die genutzten privaten
  Schnittstellen jederzeit ändern.

## Projektstruktur

```
app/src/main/java/com/findmyandroid/tracker/
  crypto/FindMyCrypto.kt      P-224 Rolling-Key-Schema (X9.63-KDF), Payload-Bau
  data/SecureVault.kt         AES-GCM-Verschlüsselung via Android-Keystore
  data/TrackerRepository.kt   Einstellungen, Schlüssel, Laufzeitstatus, Export
  ble/BleCapabilities.kt      Bluetooth-Diagnose inkl. MAC-Grenze
  ble/FindMyAdvertiser.kt     BLE-Advertising
  ble/RootHelper.kt           optionales HCI-MAC-Pinning (Root, best-effort)
  service/BeaconService.kt    Foreground-Service, Rotation, Akku/GPS/Bewegung
  service/BootReceiver.kt     Autostart nach Neustart
  ui/…                        Compose-Oberfläche (Status, Diagnose, Einstellungen, Schlüssel, Sicherheit)
tools/derive_keys.py          Desktop-Helfer: Schlüssel/Hashes nachrechnen (bewiesen kompatibel)
```

## Danksagung

Baut auf der Forschung von **OpenHaystack** (seemoo-lab), **FindMy.py** (malmeloo),
**macless-haystack** (dchristl), **OpenFindMy** (0x8008) und dem **ESP32-Find-My-Integration**-Projekt
(VibeCoderLab) auf. Eigener Code: MIT.
