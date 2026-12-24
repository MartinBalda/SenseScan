package com.sensescan.ui

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/** The core's reading, so the rule is the same one iOS uses. */
typealias BatteryReading = com.sensescan.guidance.torch.BatteryReading

/** Where the scan screen learns the battery state; a seam so tests can fake it. */
fun interface BatteryStatus {

    /** The current reading, or null when it cannot be read (then the battery is treated as fine). */
    fun read(): BatteryReading?
}

/** Reads the sticky battery broadcast. It needs no permission and nothing is logged. */
class AndroidBatteryStatus(private val context: Context) : BatteryStatus {

    override fun read(): BatteryReading? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val charging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatteryReading(levelPercent = level * 100 / scale, charging = charging)
    }
}
