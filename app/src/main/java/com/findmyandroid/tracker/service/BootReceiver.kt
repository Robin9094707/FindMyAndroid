package com.findmyandroid.tracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.findmyandroid.tracker.data.TrackerRepository

/** Restarts the beacon after a reboot or app update if the user had it running. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val repo = TrackerRepository.get(context)
            if (repo.runtime.value.desiredRunning && repo.hasKeys()) {
                BeaconService.start(context)
            }
        }
    }
}
