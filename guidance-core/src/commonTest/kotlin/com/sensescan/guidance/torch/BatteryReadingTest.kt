package com.sensescan.guidance.torch

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BatteryReadingTest {

    @Test
    fun belowTwentyAndNotChargingIsLow() {
        assertTrue(BatteryReading(levelPercent = 19, charging = false).isLow)
    }

    @Test
    fun exactlyTwentyIsNotLowWhenTheLevelIsExact() {
        assertFalse(BatteryReading(levelPercent = 20, charging = false).isLow)
    }

    @Test
    fun exactlyTwentyIsLowWhenTheLevelIsRoundedToFivePercent() {
        assertTrue(BatteryReading(levelPercent = 20, charging = false, roundedToFivePercent = true).isLow)
    }

    @Test
    fun aboveTwentyIsNeverLow() {
        assertFalse(BatteryReading(levelPercent = 21, charging = false).isLow)
        assertFalse(BatteryReading(levelPercent = 25, charging = false, roundedToFivePercent = true).isLow)
    }

    @Test
    fun aChargingPhoneIsNeverLow() {
        assertFalse(BatteryReading(levelPercent = 5, charging = true).isLow)
        assertFalse(BatteryReading(levelPercent = 5, charging = true, roundedToFivePercent = true).isLow)
    }
}
