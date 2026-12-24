package com.sensescan.ui

import android.app.Application
import android.content.Intent
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidBatteryStatusTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun broadcast(
        level: Int,
        scale: Int = 100,
        status: Int = BatteryManager.BATTERY_STATUS_DISCHARGING,
        plugged: Int = 0,
    ) {
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, level)
                .putExtra(BatteryManager.EXTRA_SCALE, scale)
                .putExtra(BatteryManager.EXTRA_STATUS, status)
                .putExtra(BatteryManager.EXTRA_PLUGGED, plugged),
        )
    }

    private fun read() = AndroidBatteryStatus(context).read()

    @Test
    fun `reads the level as a percentage of the scale`() {
        broadcast(level = 150, scale = 200)

        assertEquals(75, read()?.levelPercent)
    }

    @Test
    fun `a discharging phone below twenty percent is low`() {
        broadcast(level = 19)

        assertTrue(read()!!.isLow)
    }

    @Test
    fun `twenty percent is not low`() {
        broadcast(level = 20)

        assertFalse(read()!!.isLow)
    }

    @Test
    fun `a charging phone is never low`() {
        broadcast(level = 5, status = BatteryManager.BATTERY_STATUS_CHARGING)

        assertFalse(read()!!.isLow)
    }

    @Test
    fun `a plugged in phone is never low`() {
        broadcast(level = 5, plugged = BatteryManager.BATTERY_PLUGGED_USB)

        assertFalse(read()!!.isLow)
    }

    @Test
    fun `an unreadable scale gives no reading`() {
        broadcast(level = 5, scale = 0)

        assertNull(read())
    }
}
