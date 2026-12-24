package com.sensescan.guidance.content

/**
 * What Android's own Wi-Fi add-network dialog
 * ([android.provider.Settings.ACTION_WIFI_ADD_NETWORKS]) did with the network
 * "Connect" suggested, read back from the activity result. The launch
 * itself needed a real request code (see `ScanActivity.performWifiAddNetworkAction`'s
 * KDoc), but that alone was not enough -- when the network is already saved on the
 * phone, the dialog shows nothing at all and finishes at once, and without reading its
 * result the app said nothing either, so "Connect" looked like it did nothing.
 *
 * [ADDED] and [CANCELLED] are deliberately silent: Android's own dialog already told a
 * sighted user by showing (or not showing) itself, and for [ADDED] there is nothing
 * more useful to add. Only [ALREADY_SAVED] and [FAILED] are ever spoken or shown --
 * those are the two outcomes the dialog can reach with **no visible UI at all**.
 */
enum class WifiAddOutcome { ADDED, ALREADY_SAVED, FAILED, CANCELLED }

/**
 * [resultCode] is the activity result code
 * ([android.app.Activity.RESULT_OK] = -1, [android.app.Activity.RESULT_CANCELED] = 0,
 * passed as a plain [Int] so this module stays free of the Android SDK); [codes] is
 * [android.provider.Settings.EXTRA_WIFI_NETWORK_RESULT_LIST], one
 * [android.provider.Settings.ADD_WIFI_RESULT_SUCCESS]-shaped code per suggested
 * network. "Connect" only ever suggests the one network the code was scanned as, so
 * this reads [codes] as describing that single network, even though the list itself
 * could in principle carry more.
 *
 * Every branch here fails toward [CANCELLED] (silence), never a guessed announcement,
 * per the feature's "announce first, act never" rule extended to a result this
 * function cannot make sense of:
 * - [resultCode] is not `RESULT_OK`, or [codes] is null or empty: [CANCELLED].
 *   `RESULT_CANCELED` with no codes is the ordinary "user backed out of the dialog"
 *   case; a `RESULT_OK` with no codes is not known to happen on any documented
 *   platform version, but nothing rules it out, so it is treated exactly like a
 *   genuine cancel rather than guessed at either way; codes present alongside a
 *   non-`RESULT_OK` code are likewise never trusted.
 * - Otherwise, any code equal to
 *   [android.provider.Settings.ADD_WIFI_RESULT_ALREADY_EXISTS]: [ALREADY_SAVED],
 *   checked first so it takes priority over a [FAILED] code that might also be
 *   present for some other requested network.
 * - Otherwise, any code equal to
 *   [android.provider.Settings.ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED]: [FAILED].
 * - Otherwise, when every code equals
 *   [android.provider.Settings.ADD_WIFI_RESULT_SUCCESS]: [ADDED].
 * - Any other code (a future platform value this function does not know): [CANCELLED],
 *   the same fail-safe-to-silence rule as the empty-list case, rather than assuming
 *   success or failure for a code it cannot identify.
 */
fun wifiAddOutcomeOf(resultCode: Int, codes: List<Int>?): WifiAddOutcome {
    if (resultCode != RESULT_OK || codes.isNullOrEmpty()) return WifiAddOutcome.CANCELLED
    return when {
        codes.any { it == ADD_WIFI_RESULT_ALREADY_EXISTS } -> WifiAddOutcome.ALREADY_SAVED
        codes.any { it == ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED } -> WifiAddOutcome.FAILED
        codes.all { it == ADD_WIFI_RESULT_SUCCESS } -> WifiAddOutcome.ADDED
        else -> WifiAddOutcome.CANCELLED
    }
}

// Mirrors android.app.Activity.RESULT_OK and android.provider.Settings' int constants
// (verified against the compileSdk 36 android.jar with `javap -constants`: SUCCESS=0,
// ADD_OR_UPDATE_FAILED=1, ALREADY_EXISTS=2) so this pure function needs no Android import.
private const val RESULT_OK = -1
private const val ADD_WIFI_RESULT_SUCCESS = 0
private const val ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED = 1
private const val ADD_WIFI_RESULT_ALREADY_EXISTS = 2
