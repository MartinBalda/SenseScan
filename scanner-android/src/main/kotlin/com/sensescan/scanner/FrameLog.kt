package com.sensescan.scanner

import android.os.SystemClock
import android.util.Log
import com.sensescan.guidance.geometry.ImageRect
import com.sensescan.guidance.geometry.NormalizedRect

/** The diagnostic line of each frame [CodeScanner] analyses. What a code says is never logged. */
internal class FrameLog {

    private var lastDiagnosticLogMillis: Long = 0L

    /**
     * Logs rotation, buffer size and the selected target's raw and normalised box. This
     * is the trail the parent uses to confirm on-device that left/right is never
     * inverted (acceptance criterion 2).
     *
     * A frame that has a target is logged every time, unconditionally: rate-limiting it
     * is exactly what let 143 consecutive "no target" lines hide the frames that
     * actually carried a code during the tester's first device run, and left/right
     * could not be verified from the log at all. Only the "no target" case -- which
     * fires on essentially every frame while nothing is in view -- stays rate-limited,
     * so continuous scanning does not flood logcat.
     */
    fun log(
        rotationDegrees: Int,
        width: Int,
        height: Int,
        rawBox: ImageRect?,
        normalized: NormalizedRect?,
        decoded: Boolean,
        format: Int?,
        readValue: String?,
        readValueType: Int?,
        luma: Int,
        boxes: List<FrameBox>,
    ) {
        if (normalized == null) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastDiagnosticLogMillis < DIAGNOSTIC_LOG_INTERVAL_MILLIS) return
            lastDiagnosticLogMillis = now
            Log.d(TAG, "rotationDegrees=$rotationDegrees imageSize=${width}x$height no target luma=$luma")
            return
        }

        val formatName = format?.let { barcodeFormatNameFor(it) } ?: BarcodeFormatName.UNKNOWN
        // `decoded` is the confirmed outcome; `read` is this frame's raw read. The value
        // itself is never logged, since it may be a payment link or personal data; a hash
        // and a length are enough to tell whether successive reads agree.
        val readSummary = readValue?.let { " read=true ${valueDiagnostic(it, readValueType)}" }
            ?: " read=false"
        Log.d(
            TAG,
            "rotationDegrees=$rotationDegrees imageSize=${width}x$height rawBox=$rawBox " +
                "centerX=${normalized.centerX} centerY=${normalized.centerY} " +
                "decoded=$decoded format=$formatName$readSummary luma=$luma ${frameBoxesDiagnostic(boxes)}",
        )
    }

    private companion object {
        const val TAG = "SenseScanDiag"
        const val DIAGNOSTIC_LOG_INTERVAL_MILLIS = 500L
    }
}
