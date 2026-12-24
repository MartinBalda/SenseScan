package com.sensescan.ui.lookup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Whether the device has a working internet connection right now: an active network that
 * offers internet and that the system has validated (so a Wi-Fi without internet counts
 * as offline). Used only to word a failed lookup -- offline versus "the service did not
 * answer" -- never to decide whether to try.
 *
 * When the answer cannot be had (no [ConnectivityManager], or a missing permission) it
 * says `true`: not knowing must never be worded as "you are offline".
 */
internal fun isDeviceOnline(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    return try {
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork ?: return false) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (denied: SecurityException) {
        true
    }
}
