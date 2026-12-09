package com.findmyandroid.tracker.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.util.Log

/**
 * Broadcasts a single Apple Offline-Finding advertisement. Android prepends the length/type and the
 * Apple company id (0x004C); we supply the 27-byte manufacturer payload built by FindMyCrypto.
 */
class FindMyAdvertiser(private val context: Context) {

    private val adapter =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var advertiser: BluetoothLeAdvertiser? = null
    private var callback: AdvertiseCallback? = null

    @SuppressLint("MissingPermission")
    fun start(
        manufacturerData: ByteArray,
        intervalMode: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        if (adapter == null || !adapter.isEnabled) {
            onResult(false, "Bluetooth ist aus"); return
        }
        advertiser = adapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            onResult(false, "Advertising nicht unterstützt"); return
        }
        stop()

        val mode = when (intervalMode) {
            "lowpower" -> AdvertiseSettings.ADVERTISE_MODE_LOW_POWER
            "lowlatency" -> AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
            else -> AdvertiseSettings.ADVERTISE_MODE_BALANCED
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(mode)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(false)
            .setTimeout(0)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addManufacturerData(APPLE_COMPANY_ID, manufacturerData)
            .build()

        val cb = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                Log.i(TAG, "advertising started")
                onResult(true, null)
            }
            override fun onStartFailure(errorCode: Int) {
                val msg = when (errorCode) {
                    ADVERTISE_FAILED_DATA_TOO_LARGE -> "Datenpaket zu groß"
                    ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "Zu viele Advertiser"
                    ADVERTISE_FAILED_ALREADY_STARTED -> "Läuft bereits"
                    ADVERTISE_FAILED_INTERNAL_ERROR -> "Interner Fehler"
                    ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "Funktion nicht unterstützt"
                    else -> "Fehler $errorCode"
                }
                Log.e(TAG, "advertising failed: $msg")
                onResult(false, msg)
            }
        }
        callback = cb
        try {
            advertiser?.startAdvertising(settings, data, cb)
        } catch (e: SecurityException) {
            onResult(false, "Berechtigung BLUETOOTH_ADVERTISE fehlt")
        } catch (e: Exception) {
            onResult(false, e.message)
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        callback?.let {
            try {
                advertiser?.stopAdvertising(it)
            } catch (_: Exception) {
            }
        }
        callback = null
    }

    companion object {
        private const val TAG = "FindMyAdvertiser"
        private const val APPLE_COMPANY_ID = 0x004C
    }
}
