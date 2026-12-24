package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [wifiJoinPlan] is the pure decision behind [ContentActions.wifiAddNetworkIntent]'s
 * critical rule: a WPA-labelled network whose password could not actually be extracted
 * from the raw scanned text must never be offered to the system as an open network. A
 * suggestion is only ever built for the two cases that are genuinely safe to build one
 * for; everything else falls back to plain Wi-Fi settings, where the user picks the
 * network by name and the system asks for the password itself, or joins an open network
 * with no lie about its security. The password itself never enters this function -- only
 * whether one was extracted -- so it can never leak here.
 */
class WifiJoinPlanTest {

    @Test
    fun `an open network with no password suggests an open network`() {
        assertEquals(
            WifiJoinPlan.SUGGEST_OPEN,
            wifiJoinPlan(ScannedContent.WifiSecurity.OPEN, hasPassword = false, passwordPresent = false),
        )
    }

    @Test
    fun `a wpa network whose password was extracted suggests a wpa network`() {
        assertEquals(
            WifiJoinPlan.SUGGEST_WPA,
            wifiJoinPlan(ScannedContent.WifiSecurity.WPA, hasPassword = true, passwordPresent = true),
        )
    }

    @Test
    fun `a wpa network whose password could not be extracted falls back to settings - never an open suggestion`() {
        assertEquals(
            WifiJoinPlan.OPEN_SETTINGS,
            wifiJoinPlan(ScannedContent.WifiSecurity.WPA, hasPassword = true, passwordPresent = false),
        )
    }

    @Test
    fun `wep falls back to settings - suggestions cannot express it`() {
        assertEquals(
            WifiJoinPlan.OPEN_SETTINGS,
            wifiJoinPlan(ScannedContent.WifiSecurity.WEP, hasPassword = true, passwordPresent = true),
        )
    }

    @Test
    fun `unknown security falls back to settings rather than guessing`() {
        assertEquals(
            WifiJoinPlan.OPEN_SETTINGS,
            wifiJoinPlan(ScannedContent.WifiSecurity.UNKNOWN, hasPassword = false, passwordPresent = false),
        )
    }

    @Test
    fun `an open network reported as having a password falls back to settings - never suggested as open`() {
        assertEquals(
            WifiJoinPlan.OPEN_SETTINGS,
            wifiJoinPlan(ScannedContent.WifiSecurity.OPEN, hasPassword = true, passwordPresent = false),
        )
    }
}
