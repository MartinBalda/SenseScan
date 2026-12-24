package com.sensescan.scanner

import java.util.Locale

/**
 * Averages the per-frame analysis time and reports it once every [framesPerReport] frames, so
 * the cost of the analysis resolution can be read in logcat on a low-end phone without a
 * line per frame (see [PERF_LOG_TAG]).
 *
 * A report line holds only the analysed frame's size, the average time in milliseconds and the
 * frame count. It never carries anything read from a code. A change of frame size starts a
 * new window, so one report never averages two sizes. If the size kept switching before a window
 * filled, no line would be logged at all; CameraX keeps one analysis size per session, so that
 * is not expected. Not thread-safe: [CodeScanner] calls
 * it from its main executor only.
 */
class FramePerfMeter(private val framesPerReport: Int = DEFAULT_FRAMES_PER_REPORT) {

    init {
        require(framesPerReport >= 1) { "framesPerReport must be at least 1, was $framesPerReport" }
    }

    private var frames = 0
    private var totalNanos = 0L
    private var windowWidth = 0
    private var windowHeight = 0

    /**
     * Records one analysed frame of [width] x [height] that took [analysisNanos]. Returns the
     * line to log when this frame completes a report, otherwise null.
     */
    fun record(width: Int, height: Int, analysisNanos: Long): String? {
        if (width != windowWidth || height != windowHeight) {
            // A new size has a different cost; averaging it with the old one would mislead.
            frames = 0
            totalNanos = 0L
            windowWidth = width
            windowHeight = height
        }
        frames++
        totalNanos += analysisNanos
        if (frames < framesPerReport) return null
        val averageMillis = totalNanos.toDouble() / frames / NANOS_PER_MILLI
        val line = String.format(Locale.US, "analysis %dx%d avgMs=%.1f frames=%d", width, height, averageMillis, frames)
        frames = 0
        totalNanos = 0L
        return line
    }

    companion object {
        const val DEFAULT_FRAMES_PER_REPORT = 30
        private const val NANOS_PER_MILLI = 1_000_000.0
    }
}

/** The logcat tag of [FramePerfMeter]'s lines (debug level). */
const val PERF_LOG_TAG = "SenseScanPerf"
