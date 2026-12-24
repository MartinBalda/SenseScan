package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [wifiAddOutcomeOf] is the pure read-back behind the reopened bug: Android's own
 * add-network dialog ([android.provider.Settings.ACTION_WIFI_ADD_NETWORKS]) shows
 * nothing at all and finishes at once when the network is already saved, so without
 * reading its result the app said nothing either -- to the tester, "Connect" did
 * nothing. `RESULT_OK` = -1 and `RESULT_CANCELED` = 0
 * ([android.app.Activity]'s own values, mirrored here as plain ints so this module
 * stays free of the Android SDK); the codes are
 * [android.provider.Settings.ADD_WIFI_RESULT_SUCCESS] = 0,
 * [android.provider.Settings.ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED] = 1 and
 * [android.provider.Settings.ADD_WIFI_RESULT_ALREADY_EXISTS] = 2, verified against the
 * compileSdk 36 `android.jar` with `javap -constants`.
 */
class WifiAddOutcomeTest {

    private val resultOk = -1
    private val resultCanceled = 0

    @Test
    fun `a success code is added`() {
        assertEquals(WifiAddOutcome.ADDED, wifiAddOutcomeOf(resultOk, listOf(0)))
    }

    @Test
    fun `an already-exists code is already saved`() {
        assertEquals(WifiAddOutcome.ALREADY_SAVED, wifiAddOutcomeOf(resultOk, listOf(2)))
    }

    @Test
    fun `a failed code is failed`() {
        assertEquals(WifiAddOutcome.FAILED, wifiAddOutcomeOf(resultOk, listOf(1)))
    }

    @Test
    fun `RESULT_CANCELED with no codes is cancelled - said nothing`() {
        assertEquals(WifiAddOutcome.CANCELLED, wifiAddOutcomeOf(resultCanceled, null))
    }

    @Test
    fun `RESULT_CANCELED with an empty list is cancelled`() {
        assertEquals(WifiAddOutcome.CANCELLED, wifiAddOutcomeOf(resultCanceled, emptyList()))
    }

    @Test
    fun `RESULT_OK with a missing list is cancelled - never guessed at either way`() {
        assertEquals(WifiAddOutcome.CANCELLED, wifiAddOutcomeOf(resultOk, null))
    }

    @Test
    fun `RESULT_OK with an empty list is cancelled`() {
        assertEquals(WifiAddOutcome.CANCELLED, wifiAddOutcomeOf(resultOk, emptyList()))
    }

    @Test
    fun `a non-OK result code is cancelled even if codes are somehow present`() {
        assertEquals(WifiAddOutcome.CANCELLED, wifiAddOutcomeOf(resultCanceled, listOf(2)))
    }

    @Test
    fun `an unrecognised code fails toward silence - never a guessed announcement`() {
        assertEquals(WifiAddOutcome.CANCELLED, wifiAddOutcomeOf(resultOk, listOf(99)))
    }

    @Test
    fun `already-exists takes priority over a failed code for our single suggested network`() {
        assertEquals(WifiAddOutcome.ALREADY_SAVED, wifiAddOutcomeOf(resultOk, listOf(1, 2)))
    }
}
