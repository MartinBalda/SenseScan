package com.sensescan.ui

import android.os.Handler
import android.os.Looper

/**
 * G6: the announcement of a decoded number that waits for the product lookup, on both scan
 * screens. It is said after [LOOKUP_ANNOUNCE_WAIT_MILLIS] unless a lookup answer settles it first,
 * and it is cancelled with the scan it belongs to.
 */
internal class HeldAnnouncement {

    /** Runs the timeout; a view would queue it until attached, a handler never does. */
    private val handler = Handler(Looper.getMainLooper())
    private var held: Runnable? = null

    val isHeld: Boolean get() = held != null

    fun hold(announce: () -> Unit) {
        val release = Runnable {
            held = null
            announce()
        }
        held = release
        handler.postDelayed(release, LOOKUP_ANNOUNCE_WAIT_MILLIS)
    }

    /** Drops it without saying it: the scan it belonged to is gone. */
    fun cancel() {
        held?.let(handler::removeCallbacks)
        held = null
    }

    /** Says it now. */
    fun release() {
        val release = held ?: return
        handler.removeCallbacks(release)
        release.run()
    }
}
