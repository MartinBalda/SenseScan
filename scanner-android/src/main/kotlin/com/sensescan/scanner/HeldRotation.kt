package com.sensescan.scanner

import android.content.Context
import android.view.OrientationEventListener
import android.view.Surface
import com.sensescan.guidance.text.HeldQuadrant

/**
 * Turns raw device angles into the `Surface.ROTATION_*` that tells the camera how the phone is held,
 * calling [apply] only when the held quadrant changes (see [HeldQuadrant] for the hysteresis). An
 * unknown angle (the phone lies flat) changes nothing, so the last known rotation stays; before any
 * usable reading nothing is applied and the use case keeps the display rotation it was built with.
 */
internal class HeldRotation(private val apply: (Int) -> Unit) {
    private val held = HeldQuadrant()

    fun onOrientation(degrees: Int) {
        held.update(degrees)?.let { apply(surfaceRotationFor(it)) }
    }
}

/**
 * `OrientationEventListener` reports how far the phone is turned clockwise; a `Surface` rotation counts
 * the other way (the CameraX documentation maps 90 to ROTATION_270 and 270 to ROTATION_90).
 */
internal fun surfaceRotationFor(deviceDegrees: Int): Int = when (deviceDegrees) {
    90 -> Surface.ROTATION_270
    180 -> Surface.ROTATION_180
    270 -> Surface.ROTATION_90
    else -> Surface.ROTATION_0
}

/** Sensor listener feeding [HeldRotation]; enabled only while the camera runs. Needs a phone to produce events. */
internal fun heldRotationListener(context: Context, apply: (Int) -> Unit): OrientationEventListener {
    val held = HeldRotation(apply)
    return object : OrientationEventListener(context) {
        override fun onOrientationChanged(orientation: Int) = held.onOrientation(orientation)
    }
}
