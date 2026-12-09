package com.findmyandroid.tracker.ble

import android.util.Log
import java.io.DataOutputStream

/**
 * Optional, best-effort root helper to pin the BLE LE random address so that the first six bytes
 * of the Find My key reach nearby iPhones intact. This is the ONLY way to make the full location
 * round-trip work on Android, because the public SDK has no API to set the advertising address.
 *
 * It is genuinely best-effort: Android's own Bluetooth stack owns the controller and may override
 * the address when it (re)starts an advertising set. The method tries a raw HCI command
 * (LE_Set_Random_Address, OGF 0x08 OCF 0x0005) via `hcitool`, which is only present on some rooted
 * ROMs / BusyBox installs. The outcome is always reported honestly; nothing is faked.
 */
object RootHelper {
    private const val TAG = "RootHelper"

    @Volatile private var cachedRoot: Boolean? = null

    fun isRootAvailable(): Boolean {
        cachedRoot?.let { return it }
        val paths = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su",
            "/su/bin/su", "/magisk/.core/bin/su"
        )
        val present = paths.any { java.io.File(it).exists() } || runWhichSu()
        cachedRoot = present
        return present
    }

    private fun runWhichSu(): Boolean = try {
        val p = ProcessBuilder("which", "su").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor()
        out.isNotEmpty()
    } catch (_: Exception) {
        false
    }

    data class Result(val success: Boolean, val message: String)

    /** Attempt to set the controller LE random address to [mac] (6 bytes, little-endian on the wire). */
    fun setLeRandomAddress(mac: ByteArray, hci: Int = 0): Result {
        if (mac.size != 6) return Result(false, "MAC muss 6 Byte lang sein")
        if (!isRootAvailable()) return Result(false, "Kein Root verfügbar")
        // HCI LE_Set_Random_Address expects the address little-endian.
        val le = mac.reversed()
        val hex = le.joinToString(" ") { "0x%02x".format(it.toInt() and 0xff) }
        val cmd = "hcitool -i hci$hci cmd 0x08 0x0005 $hex"
        return try {
            val proc = ProcessBuilder("su").redirectErrorStream(true).start()
            DataOutputStream(proc.outputStream).use { os ->
                os.writeBytes("hciconfig hci$hci up 2>/dev/null\n")
                os.writeBytes("$cmd\n")
                os.writeBytes("exit\n")
                os.flush()
            }
            val output = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            Log.d(TAG, "setLeRandomAddress rc=$code out=$output")
            if (code == 0 && !output.contains("not found", true) && !output.contains("No such", true)) {
                Result(true, "HCI-Befehl ausgeführt. Hinweis: Androids BT-Stack kann die Adresse beim nächsten Advertising-Start überschreiben.")
            } else {
                Result(false, "hcitool nicht verfügbar oder Fehler: ${output.trim().take(160)}")
            }
        } catch (e: Exception) {
            Result(false, "Fehler: ${e.message}")
        }
    }
}
