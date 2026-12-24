package com.sensescan.guidance.geometry

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * [mapUprightBoxToRawBuffer] must be the exact inverse of what ML Kit does internally
 * when it reports a barcode's box in upright coordinates (see [mapUprightBarcodeBox]'s
 * KDoc): rotate the raw sensor buffer's own box to the upright frame.
 *
 * There is no production function that performs that forward step on a pixel box --
 * ML Kit does it inside its own closed-source detector -- so each round-trip test below
 * derives the expected upright pixel box independently, from [normalizeDetection]
 * (already covered by `FrameGeometryTest` at every rotation), and checks that feeding it
 * back through [mapUprightBoxToRawBuffer] recovers the original raw-buffer box. Getting
 * this backwards would crop the wrong pixels for the live ZXing retry on any
 * 90/270-rotated frame, silently trying to decode blank sky or a hand instead of the
 * code.
 */
class MapUprightBoxToRawBufferTest {

    private val rawWidth = 1200
    private val rawHeight = 800

    /** Deliberately asymmetric so a swapped axis, or a transposed corner, cannot pass by coincidence. */
    private val rawBox = ImageRect(left = 100, top = 50, right = 300, bottom = 200)

    /**
     * Rotates [rawBox] the same way ML Kit does before reporting it, using
     * [normalizeDetection] as an independent forward oracle, then converts the result
     * back to the upright frame's own pixel space -- exactly what a real
     * `barcode.boundingBox` looks like at this rotation.
     */
    private fun uprightPixelBoxAt(rotationDegrees: Int): ImageRect {
        val dimensionsSwapped = rotationDegrees == 90 || rotationDegrees == 270
        val uprightWidth = if (dimensionsSwapped) rawHeight else rawWidth
        val uprightHeight = if (dimensionsSwapped) rawWidth else rawHeight
        val normalized = normalizeDetection(rawBox, rawWidth, rawHeight, rotationDegrees)
        return ImageRect(
            left = (normalized.left * uprightWidth).toInt(),
            top = (normalized.top * uprightHeight).toInt(),
            right = (normalized.right * uprightWidth).toInt(),
            bottom = (normalized.bottom * uprightHeight).toInt(),
        )
    }

    private fun assertRoundTrip(rotationDegrees: Int, tolerancePx: Int = 1) {
        val uprightBox = uprightPixelBoxAt(rotationDegrees)
        val recovered = mapUprightBoxToRawBuffer(uprightBox, rawWidth, rawHeight, rotationDegrees)

        assertTrue(abs(rawBox.left - recovered.left) <= tolerancePx, "rotation $rotationDegrees left: expected ~${rawBox.left}, got ${recovered.left}")
        assertTrue(abs(rawBox.top - recovered.top) <= tolerancePx, "rotation $rotationDegrees top: expected ~${rawBox.top}, got ${recovered.top}")
        assertTrue(abs(rawBox.right - recovered.right) <= tolerancePx, "rotation $rotationDegrees right: expected ~${rawBox.right}, got ${recovered.right}")
        assertTrue(abs(rawBox.bottom - recovered.bottom) <= tolerancePx, "rotation $rotationDegrees bottom: expected ~${rawBox.bottom}, got ${recovered.bottom}")
    }

    @Test
    fun `rotation 0 round-trips the raw box exactly`() {
        assertRoundTrip(0)
    }

    @Test
    fun `rotation 90 round-trips through the swapped upright frame`() {
        assertRoundTrip(90)
    }

    @Test
    fun `rotation 180 round-trips the raw box exactly`() {
        assertRoundTrip(180)
    }

    @Test
    fun `rotation 270 round-trips through the swapped upright frame`() {
        assertRoundTrip(270)
    }

    @Test
    fun `an unsupported rotation is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            mapUprightBoxToRawBuffer(rawBox, rawWidth, rawHeight, rotationDegrees = 45)
        }
    }

    @Test
    fun `a non-positive buffer dimension is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            mapUprightBoxToRawBuffer(rawBox, imageProxyWidth = 0, imageProxyHeight = rawHeight, rotationDegrees = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            mapUprightBoxToRawBuffer(rawBox, imageProxyWidth = rawWidth, imageProxyHeight = -1, rotationDegrees = 0)
        }
    }
}
