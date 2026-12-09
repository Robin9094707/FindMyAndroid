package com.findmyandroid.tracker.data

import android.content.Context
import android.util.Base64
import com.findmyandroid.tracker.crypto.FindMyCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TrackerSettings(
    val deviceName: String = "Galaxy A71 Tracker",
    val emoji: String = "📍", // 📍
    val batteryInPayload: Boolean = true,
    val gpsMode: Boolean = false,
    val motionMode: Boolean = false,
    val rootMode: Boolean = false,
    val rotationMinutes: Int = 15,
    val advertiseIntervalMode: String = "balanced", // lowpower | balanced | lowlatency
)

data class TrackerRuntime(
    val desiredRunning: Boolean = false,
    val actuallyAdvertising: Boolean = false,
    val rotationIndex: Int = 0,
    val currentKeyHashHex: String = "",
    val reportsLastCount: Int = 0,
    val lastRotationAt: Long = 0L,
    val lastError: String? = null,
)

/**
 * Single source of truth for settings, secrets and live runtime status.
 * Settings live in plaintext prefs; the master key/seed live encrypted in [SecureVault].
 */
class TrackerRepository private constructor(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val vault = SecureVault(app)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<TrackerSettings> = _settings.asStateFlow()

    private val _runtime = MutableStateFlow(
        TrackerRuntime(
            desiredRunning = prefs.getBoolean("desiredRunning", false),
            rotationIndex = prefs.getInt("rotationIndex", 0),
        )
    )
    val runtime: StateFlow<TrackerRuntime> = _runtime.asStateFlow()

    // ---- master material -------------------------------------------------

    fun hasKeys(): Boolean = vault.has(K_MASTER)

    fun ensureKeys(): FindMyCrypto.MasterMaterial {
        if (!vault.has(K_MASTER)) {
            val m = FindMyCrypto.generateMaster()
            vault.put(K_MASTER, m.masterPrivate)
            vault.put(K_INIT_SEED, m.seed)
            vault.put(K_CUR_SEED, m.seed)
            setRotationIndex(0)
        }
        return master()
    }

    fun master(): FindMyCrypto.MasterMaterial =
        FindMyCrypto.MasterMaterial(vault.get(K_MASTER)!!, vault.get(K_INIT_SEED)!!)

    fun currentSeed(): ByteArray = vault.get(K_CUR_SEED) ?: vault.get(K_INIT_SEED)!!

    /** Compute the key for the current rotation without advancing. */
    fun currentRollingKey(): FindMyCrypto.RollingKey {
        val m = master()
        return FindMyCrypto.deriveRollingKey(m, currentSeed(), _runtime.value.rotationIndex)
    }

    /** Advance one rotation and return the new key. */
    fun rotate(): FindMyCrypto.RollingKey {
        val next = FindMyCrypto.advanceSeed(currentSeed())
        vault.put(K_CUR_SEED, next)
        val idx = _runtime.value.rotationIndex + 1
        setRotationIndex(idx)
        val m = master()
        return FindMyCrypto.deriveRollingKey(m, next, idx)
    }

    fun regenerateKeys() {
        vault.clear()
        ensureKeys()
        _runtime.value = _runtime.value.copy(rotationIndex = 0, currentKeyHashHex = "")
    }

    /**
     * Import master material that was generated AND registered in CloudKit on the desktop
     * (ESP32 project). After this the phone broadcasts exactly the keys registered in Find My.
     * [seed] must already be advanced to [index] (as key_header.py emits INITIAL_SEED/INITIAL_INDEX).
     */
    fun importMaster(master: ByteArray, seed: ByteArray, index: Int, name: String?, emoji: String?) {
        require(master.size == FindMyCrypto.KEY_LEN) { "Master-Schlüssel muss 28 Byte sein (ist ${master.size})" }
        require(seed.size == FindMyCrypto.SEED_LEN) { "Seed muss 32 Byte sein (ist ${seed.size})" }
        vault.put(K_MASTER, master)
        vault.put(K_INIT_SEED, seed)
        vault.put(K_CUR_SEED, seed)
        prefs.edit().putInt("rotationIndex", index.coerceAtLeast(0)).apply()
        _runtime.value = _runtime.value.copy(rotationIndex = index.coerceAtLeast(0), currentKeyHashHex = "")
        if (!name.isNullOrBlank() || !emoji.isNullOrBlank()) {
            updateSettings {
                it.copy(
                    deviceName = name?.ifBlank { it.deviceName } ?: it.deviceName,
                    emoji = emoji?.ifBlank { it.emoji } ?: it.emoji,
                )
            }
        }
    }

    /** Parse the app export / ESP32-converter JSON and import it. Returns a short status string. */
    fun importFromJson(json: String): String {
        val o = org.json.JSONObject(json)
        val master = Base64.decode(o.getString("masterPrivateKey"), Base64.NO_WRAP)
        val seed = Base64.decode(o.getString("initialSeed"), Base64.NO_WRAP)
        val index = o.optInt("currentIndex", 0)
        importMaster(master, seed, index, o.optString("name"), o.optString("emoji"))
        val hash = currentRollingKey().hashedKey.joinToString("") { "%02x".format(it) }
        return "Importiert · Index $index · Hash ${hash.take(16)}…"
    }

    // ---- runtime mutations ----------------------------------------------

    fun setDesiredRunning(on: Boolean) {
        prefs.edit().putBoolean("desiredRunning", on).apply()
        _runtime.value = _runtime.value.copy(desiredRunning = on)
    }

    fun setAdvertising(on: Boolean, keyHashHex: String? = null, error: String? = null) {
        _runtime.value = _runtime.value.copy(
            actuallyAdvertising = on,
            currentKeyHashHex = keyHashHex ?: _runtime.value.currentKeyHashHex,
            lastRotationAt = if (on) System.currentTimeMillis() else _runtime.value.lastRotationAt,
            lastError = error,
        )
    }

    private fun setRotationIndex(idx: Int) {
        prefs.edit().putInt("rotationIndex", idx).apply()
        _runtime.value = _runtime.value.copy(rotationIndex = idx, lastRotationAt = System.currentTimeMillis())
    }

    // ---- settings --------------------------------------------------------

    fun updateSettings(transform: (TrackerSettings) -> TrackerSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit()
            .putString("deviceName", s.deviceName)
            .putString("emoji", s.emoji)
            .putBoolean("batteryInPayload", s.batteryInPayload)
            .putBoolean("gpsMode", s.gpsMode)
            .putBoolean("motionMode", s.motionMode)
            .putBoolean("rootMode", s.rootMode)
            .putInt("rotationMinutes", s.rotationMinutes)
            .putString("advInterval", s.advertiseIntervalMode)
            .apply()
    }

    private fun loadSettings() = TrackerSettings(
        deviceName = prefs.getString("deviceName", "Galaxy A71 Tracker")!!,
        emoji = prefs.getString("emoji", "📍")!!,
        batteryInPayload = prefs.getBoolean("batteryInPayload", true),
        gpsMode = prefs.getBoolean("gpsMode", false),
        motionMode = prefs.getBoolean("motionMode", false),
        rootMode = prefs.getBoolean("rootMode", false),
        rotationMinutes = prefs.getInt("rotationMinutes", 15),
        advertiseIntervalMode = prefs.getString("advInterval", "balanced")!!,
    )

    /** Build the macless-haystack / FindMy.py compatible export JSON. */
    fun buildExportJson(): String {
        val m = master()
        val s = _settings.value
        val b64 = { b: ByteArray -> Base64.encodeToString(b, Base64.NO_WRAP) }
        val cur = currentRollingKey()
        return buildString {
            append("{\n")
            append("  \"schema\": \"findmy-android-export-v1\",\n")
            append("  \"name\": ${s.deviceName.jsonQuote()},\n")
            append("  \"emoji\": ${s.emoji.jsonQuote()},\n")
            append("  \"curve\": \"secp224r1\",\n")
            append("  \"masterPrivateKey\": \"${b64(m.masterPrivate)}\",\n")
            append("  \"initialSeed\": \"${b64(m.seed)}\",\n")
            append("  \"rotationMinutes\": ${s.rotationMinutes},\n")
            append("  \"currentIndex\": ${_runtime.value.rotationIndex},\n")
            append("  \"currentPrivateKey\": \"${b64(cur.privateScalar)}\",\n")
            append("  \"currentAdvertisementKey\": \"${b64(cur.advertisementKey)}\",\n")
            append("  \"currentHashedKey\": \"${b64(cur.hashedKey)}\",\n")
            append("  \"note\": \"Derive each rotation with X9.63-KDF(seed,'update',32) starting from initialSeed; private scalar = (u*d+v) mod n. Compatible with OpenHaystack/FindMy.py.\"\n")
            append("}\n")
        }
    }

    companion object {
        private const val K_MASTER = "master"
        private const val K_INIT_SEED = "initSeed"
        private const val K_CUR_SEED = "curSeed"

        @Volatile private var INSTANCE: TrackerRepository? = null
        fun get(context: Context): TrackerRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: TrackerRepository(context).also { INSTANCE = it }
            }
    }
}

private fun String.jsonQuote(): String {
    val sb = StringBuilder("\"")
    for (c in this) when (c) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
    }
    return sb.append("\"").toString()
}
