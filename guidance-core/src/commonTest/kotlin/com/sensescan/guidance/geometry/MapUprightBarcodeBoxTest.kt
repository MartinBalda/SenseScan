package com.sensescan.guidance.geometry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Contract for mapping an ML Kit barcode bounding box into the guidance core's upright,
 * user-facing frame.
 *
 * [mapUprightBarcodeBox] is the one place that decides how a detector's box, which ML
 * Kit already reports in upright coordinates (see its KDoc), relates to the camera's
 * rotation. Getting the frame-dimension swap backwards -- or re-applying the rotation
 * to a box that is already upright -- silently inverts left/right guidance for a user
 * who cannot see the preview to notice (acceptance criterion 2). Every test below is
 * built against a deliberately non-square raw buffer (1200x800) so that a width/height
 * mixup cannot hide behind a square frame's symmetry.
 */
class MapUprightBarcodeBoxTest {

    private val tolerance = 1e-5f

    /** Deliberately asymmetric so a swapped axis cannot pass by coincidence. */
    private val box = ImageRect(left = 100, top = 50, right = 300, bottom = 200)

    /** A landscape sensor buffer: never swaps in itself, only the upright frame does. */
    private val rawWidth = 1200
    private val rawHeight = 800

    private fun assertRect(expected: NormalizedRect, actual: NormalizedRect, message: String) {
        assertEquals(expected.left, actual.left, tolerance, "$message left")
        assertEquals(expected.top, actual.top, tolerance, "$message top")
        assertEquals(expected.right, actual.right, tolerance, "$message right")
        assertEquals(expected.bottom, actual.bottom, tolerance, "$message bottom")
    }

    // ---------------------------------------------------------------------
    // Frame-dimension swap
    // ---------------------------------------------------------------------

    @Test
    fun `rotation 0 leaves the upright frame dimensions unswapped`() {
        val expected = normalizeDetection(box, rawWidth, rawHeight, rotationDegrees = 0, mirrored = false)
        val actual = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 0)
        assertRect(expected, actual, "rotation 0")
    }

    @Test
    fun `rotation 180 leaves the upright frame dimensions unswapped`() {
        // 180 must behave exactly like 0: neither swaps the frame's width and height.
        val resultAt0 = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 0)
        val resultAt180 = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 180)
        assertRect(resultAt0, resultAt180, "rotation 180 vs rotation 0")
    }

    @Test
    fun `rotation 90 swaps the upright width and height relative to the raw buffer`() {
        val expected = normalizeDetection(box, imageWidth = rawHeight, imageHeight = rawWidth, rotationDegrees = 0, mirrored = false)
        val actual = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 90)
        assertRect(expected, actual, "rotation 90")
    }

    @Test
    fun `rotation 270 swaps the upright width and height relative to the raw buffer`() {
        // 270 must behave exactly like 90: both swap the frame's width and height.
        val resultAt90 = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 90)
        val resultAt270 = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 270)
        assertRect(resultAt90, resultAt270, "rotation 270 vs rotation 90")
    }

    @Test
    fun `the dimension swap actually changes the mapped box`() {
        // Guards against a swap condition that silently never fires: 0 and 90 must map
        // this asymmetric box differently once the frame dimensions swap.
        val resultAt0 = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 0)
        val resultAt90 = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotationDegrees = 90)
        assertNotEquals(resultAt0, resultAt90)
    }

    // ---------------------------------------------------------------------
    // The box itself is never re-rotated
    // ---------------------------------------------------------------------

    @Test
    fun `the already-upright box is never rotated again - only the frame dimensions adapt`() {
        // If this function forwarded the real rotationDegrees to normalizeDetection
        // instead of hardcoding 0, an already-upright box would be rotated a second
        // time, and this exact-value check against rotationDegrees = 0 would fail.
        for (rotation in listOf(0, 90, 180, 270)) {
            val dimensionsSwapped = rotation == 90 || rotation == 270
            val expected = normalizeDetection(
                box = box,
                imageWidth = if (dimensionsSwapped) rawHeight else rawWidth,
                imageHeight = if (dimensionsSwapped) rawWidth else rawHeight,
                rotationDegrees = 0,
                mirrored = false,
            )
            val actual = mapUprightBarcodeBox(box, rawWidth, rawHeight, rotation)
            assertRect(expected, actual, "rotation $rotation")
        }
    }

    // ---------------------------------------------------------------------
    // Acceptance criterion 2: left/right is never inverted
    // ---------------------------------------------------------------------

    @Test
    fun `a code on the left of the frame reports a centre left of middle at every rotation`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val dimensionsSwapped = rotation == 90 || rotation == 270
            // Box coordinates live in the upright frame's own space (ML Kit already
            // rotated), so the usable x-range depends on which dimension is upright.
            val leftBox = if (dimensionsSwapped) {
                ImageRect(left = 50, top = 300, right = 150, bottom = 900)
            } else {
                ImageRect(left = 50, top = 300, right = 150, bottom = 500)
            }
            val result = mapUprightBarcodeBox(leftBox, rawWidth, rawHeight, rotation)
            assertTrue(
                result.centerX < 0.5f,
                "rotation $rotation put a left-hand code at centerX ${result.centerX}",
            )
        }
    }

    @Test
    fun `a code on the right of the frame reports a centre right of middle at every rotation`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val dimensionsSwapped = rotation == 90 || rotation == 270
            val rightBox = if (dimensionsSwapped) {
                ImageRect(left = 650, top = 300, right = 750, bottom = 900)
            } else {
                ImageRect(left = 1050, top = 300, right = 1150, bottom = 500)
            }
            val result = mapUprightBarcodeBox(rightBox, rawWidth, rawHeight, rotation)
            assertTrue(
                result.centerX > 0.5f,
                "rotation $rotation put a right-hand code at centerX ${result.centerX}",
            )
        }
    }
}
