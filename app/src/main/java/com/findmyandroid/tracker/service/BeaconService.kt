package com.findmyandroid.tracker.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.findmyandroid.tracker.R
import com.findmyandroid.tracker.TrackerApplication
import com.findmyandroid.tracker.ble.FindMyAdvertiser
import com.findmyandroid.tracker.ble.RootHelper
import com.findmyandroid.tracker.crypto.FindMyCrypto
import com.findmyandroid.tracker.data.TrackerRepository
import com.findmyandroid.tracker.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class BeaconService : Service() {

    private val scope = CoroutineScope(SupervisorJob())
    private lateinit var repo: TrackerRepository
    private lateinit var advertiser: FindMyAdvertiser
    private var loop: Job? = null

    private var sensorManager: SensorManager? = null
    private var moving = true
    private var locationManager: LocationManager? = null
    private var lastFix: Location? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        repo = TrackerRepository.get(this)
        advertiser = FindMyAdvertiser(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                repo.setDesiredRunning(false)
                stopEverything()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                repo.setDesiredRunning(true)
                startForeground(NOTIF_ID, buildNotification("Starte …"))
                startEverything()
            }
        }
        return START_STICKY
    }

    private fun startEverything() {
        repo.ensureKeys()
        if (loop?.isActive == true) return
        maybeStartSensors()
        maybeStartGps()
        loop = scope.launch {
            try {
                runLoop()
            } catch (_: CancellationException) {
            } catch (e: Exception) {
                repo.setAdvertising(false, error = e.message)
            }
        }
    }

    private suspend fun runLoop() {
        while (true) {
            val settings = repo.settings.value
            val key = repo.currentRollingKey()
            broadcast(key, settings)
            updateNotification(key)
            // Optional best-effort root MAC pinning.
            if (settings.rootMode && RootHelper.isRootAvailable()) {
                RootHelper.setLeRandomAddress(FindMyCrypto.intendedMac(key.advertisementKey))
            }
            val periodMs = settings.rotationMinutes.coerceIn(1, 1440) * 60_000L
            delay(periodMs)
            repo.rotate()
        }
    }

    @SuppressLint("MissingPermission")
    private fun broadcast(key: FindMyCrypto.RollingKey, settings: com.findmyandroid.tracker.data.TrackerSettings) {
        val status = if (settings.batteryInPayload) batteryStatusBits() else 0x00
        val payload = FindMyCrypto.buildManufacturerData(key.advertisementKey, status)
        val mode = effectiveIntervalMode(settings)
        advertiser.stop()
        advertiser.start(payload, mode) { ok, err ->
            repo.setAdvertising(ok, key.hashedKey.toHex(), err)
        }
    }

    private fun effectiveIntervalMode(settings: com.findmyandroid.tracker.data.TrackerSettings): String {
        if (settings.motionMode && !moving) return "lowpower"
        return settings.advertiseIntervalMode
    }

    // ---- battery ----
    private fun batteryStatusBits(): Int {
        val level = batteryLevel()
        val code = when {
            level >= 70 -> 0 // full
            level >= 40 -> 1 // medium
            level >= 15 -> 2 // low
            else -> 3        // critical
        }
        return (code shl 6) and 0xC0
    }

    private fun batteryLevel(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
    }

    // ---- motion ----
    private fun maybeStartSensors() {
        if (!repo.settings.value.motionMode) return
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensorManager?.registerListener(sensorListener, accel, SensorManager.SENSOR_DELAY_NORMAL)
    }

    private val sensorListener = object : SensorEventListener {
        private var last = FloatArray(3)
        private var lastMotionTs = System.currentTimeMillis()
        override fun onSensorChanged(event: SensorEvent) {
            val dx = event.values[0] - last[0]
            val dy = event.values[1] - last[1]
            val dz = event.values[2] - last[2]
            last = event.values.clone()
            val magnitude = Math.sqrt((dx * dx + dy * dy + dz * dz).toDouble())
            if (magnitude > 0.6) {
                moving = true
                lastMotionTs = System.currentTimeMillis()
            } else if (System.currentTimeMillis() - lastMotionTs > 120_000) {
                moving = false
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    // ---- gps (local, optional) ----
    @SuppressLint("MissingPermission")
    private fun maybeStartGps() {
        if (!repo.settings.value.gpsMode) return
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        try {
            locationManager?.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 60_000L, 25f, gpsListener
            )
        } catch (_: Exception) {
        }
    }

    private val gpsListener = LocationListener { loc ->
        lastFix = loc
        try {
            File(filesDir, "gps_log.csv").appendText(
                "${System.currentTimeMillis()},${loc.latitude},${loc.longitude},${loc.accuracy}\n"
            )
        } catch (_: Exception) {
        }
    }

    // ---- notification ----
    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, BeaconService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, TrackerApplication.CHANNEL_ID)
            .setContentTitle(repo.settings.value.deviceName)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stoppen", stopIntent)
            .build()
    }

    private fun updateNotification(key: FindMyCrypto.RollingKey) {
        val mgr = getSystemService(NotificationManager::class.java)
        val txt = "Sendet · Schlüssel #${repo.runtime.value.rotationIndex} · ${batteryLevel()}%"
        mgr.notify(NOTIF_ID, buildNotification(txt))
    }

    private fun stopEverything() {
        loop?.cancel()
        loop = null
        advertiser.stop()
        sensorManager?.unregisterListener(sensorListener)
        try {
            locationManager?.removeUpdates(gpsListener)
        } catch (_: Exception) {
        }
        repo.setAdvertising(false)
    }

    override fun onDestroy() {
        stopEverything()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.findmyandroid.STOP"
        private const val NOTIF_ID = 1001

        fun start(context: Context) {
            val i = Intent(context, BeaconService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, BeaconService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
private typealias NotificationManager = android.app.NotificationManager
