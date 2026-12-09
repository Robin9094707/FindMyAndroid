package com.findmyandroid.tracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.findmyandroid.tracker.ble.BleCapabilities
import com.findmyandroid.tracker.data.TrackerRepository
import com.findmyandroid.tracker.data.TrackerSettings
import com.findmyandroid.tracker.service.BeaconService

class TrackerViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = TrackerRepository.get(app)

    val settings = repo.settings
    val runtime = repo.runtime

    fun capabilities() = BleCapabilities.inspect(getApplication())
    fun canBroadcast() = BleCapabilities.canBroadcast(getApplication())

    fun start() = BeaconService.start(getApplication())
    fun stop() = BeaconService.stop(getApplication())

    fun update(block: (TrackerSettings) -> TrackerSettings) = repo.updateSettings(block)

    fun exportJson(): String {
        repo.ensureKeys()
        return repo.buildExportJson()
    }

    fun regenerateKeys() = repo.regenerateKeys()

    fun importFromJson(json: String): Result<String> =
        runCatching { repo.importFromJson(json) }

    fun currentKeyHashHex(): String {
        repo.ensureKeys()
        return repo.currentRollingKey().hashedKey.joinToString("") { "%02x".format(it) }
    }
}
