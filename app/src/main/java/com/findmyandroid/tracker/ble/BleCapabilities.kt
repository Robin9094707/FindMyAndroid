package com.findmyandroid.tracker.ble

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

data class CapabilityItem(
    val label: String,
    val ok: Boolean,
    val detail: String,
    /** true = informational/limitation rather than pass/fail */
    val warning: Boolean = false,
)

object BleCapabilities {

    fun inspect(context: Context): List<CapabilityItem> {
        val items = mutableListOf<CapabilityItem>()
        val pm = context.packageManager
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter

        items += CapabilityItem(
            "Bluetooth Low Energy",
            pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE),
            if (pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) "unterstützt" else "nicht vorhanden"
        )
        items += CapabilityItem(
            "Bluetooth aktiv",
            adapter?.isEnabled == true,
            if (adapter?.isEnabled == true) "eingeschaltet" else "ausgeschaltet"
        )
        val multi = adapter?.isMultipleAdvertisementSupported == true
        items += CapabilityItem(
            "BLE-Advertising (Peripheral)",
            multi,
            if (multi) "Controller kann als Beacon senden" else "kein Advertising möglich – Tracker funktioniert nicht"
        )
        items += CapabilityItem(
            "Extended Advertising (LE 5.0)",
            adapter?.isLeExtendedAdvertisingSupported == true,
            if (adapter?.isLeExtendedAdvertisingSupported == true) "verfügbar" else "Legacy-Advertising wird genutzt",
            warning = adapter?.isLeExtendedAdvertisingSupported != true
        )
        items += CapabilityItem(
            "2M PHY / Codiertes PHY",
            adapter?.isLe2MPhySupported == true,
            "2M=${adapter?.isLe2MPhySupported == true}, Coded=${adapter?.isLeCodedPhySupported == true}",
            warning = true
        )
        val maxLen = adapter?.leMaximumAdvertisingDataLength ?: 0
        items += CapabilityItem(
            "Max. Advertising-Datenlänge",
            maxLen >= 31,
            "$maxLen Byte (Find My braucht 29)",
        )
        items += CapabilityItem(
            "Gerät",
            true,
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
        // The decisive limitation.
        items += CapabilityItem(
            "Kontrolle über BLE-Adresse",
            RootHelper.isRootAvailable(),
            if (RootHelper.isRootAvailable())
                "Root erkannt – MAC-Pinning kann versucht werden (Standort-Rückweg möglich)"
            else
                "Android erlaubt keiner App, die Werbe-MAC zu setzen. Ohne Root ist der Standort-Rückweg technisch unmöglich; das Beacon ist für iPhones aber sichtbar.",
            warning = true
        )
        return items
    }

    /** Overall verdict for the big status chip. */
    fun canBroadcast(context: Context): Boolean {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return bm?.adapter?.isMultipleAdvertisementSupported == true
    }
}
