package com.sensescan.scanner

import com.sensescan.guidance.content.warmUpPublicSuffixList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Starts parsing the Public Suffix List on a low-priority daemon thread, once per
 * process, so the first link decoded does not pay for it on the main thread (see
 * [warmUpPublicSuffixList]). Called by [CodeScanner] and [ImageCodeReader] on construction.
 */
internal object PublicSuffixWarmUp {
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        Thread({ warmUpPublicSuffixList() }, "SenseScanPslWarmUp").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }
}
