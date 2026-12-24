package com.sensescan.scanner

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * [rotateLuminance] in isolation, on a small deliberately-asymmetric 3x2 array
 * (`0 1 2 / 3 4 5`, row-major) so a transposed axis or a mirrored edge cannot pass by
 * coincidence -- the same spirit as `MapUprightBarcodeBoxTest`'s asymmetric box.
 *
 * `PlanarYUVLuminanceSource.isRotateSupported()` is false in ZXing 3.5.3 (checked
 * directly against `core-3.5.3.jar`), so ZXing's own TRY_HARDER 90-degree retry never
 * runs for a live crop -- this function is what makes a 1D code held upright actually
 * appear upright to ZXing's row-scanning readers before decoding, instead of relying on
 * a retry that silently never fires.
 */
class RotateLuminanceTest {

    /** `0 1 2 / 3 4 5`: width 3, height 2. */
    private val source = byteArrayOf(0, 1, 2, 3, 4, 5)

    @Test
    fun `rotation 0 returns the same pixels and dimensions`() {
        val (width, height, out) = rotateLuminance(source, width = 3, height = 2, rotationDegrees = 0)

        assertTrue(width == 3 && height == 2)
        assertTrue(source.contentEquals(out))
    }

    @Test
    fun `rotation 90 clockwise swaps dimensions and rotates the pixels`() {
        // Visually: "0 1 2 / 3 4 5" rotated 90 clockwise becomes "3 0 / 4 1 / 5 2".
        val (width, height, out) = rotateLuminance(source, width = 3, height = 2, rotationDegrees = 90)

        assertTrue(width == 2 && height == 3)
        assertTrue(byteArrayOf(3, 0, 4, 1, 5, 2).contentEquals(out))
    }

    @Test
    fun `rotation 180 reverses both axes, dimensions unchanged`() {
        // "0 1 2 / 3 4 5" rotated 180 becomes "5 4 3 / 2 1 0".
        val (width, height, out) = rotateLuminance(source, width = 3, height = 2, rotationDegrees = 180)

        assertTrue(width == 3 && height == 2)
        assertTrue(byteArrayOf(5, 4, 3, 2, 1, 0).contentEquals(out))
    }

    @Test
    fun `rotation 270 clockwise swaps dimensions and rotates the other way`() {
        // "0 1 2 / 3 4 5" rotated 270 clockwise (90 counter-clockwise) becomes "2 5 / 1 4 / 0 3".
        val (width, height, out) = rotateLuminance(source, width = 3, height = 2, rotationDegrees = 270)

        assertTrue(width == 2 && height == 3)
        assertTrue(byteArrayOf(2, 5, 1, 4, 0, 3).contentEquals(out))
    }

    @Test
    fun `90 and 270 are inverses of each other`() {
        val (w90, h90, rotated90) = rotateLuminance(source, width = 3, height = 2, rotationDegrees = 90)
        val (wBack, hBack, rotatedBack) = rotateLuminance(rotated90, width = w90, height = h90, rotationDegrees = 270)

        assertTrue(wBack == 3 && hBack == 2)
        assertTrue(source.contentEquals(rotatedBack))
    }

    @Test
    fun `an unsupported rotation is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            rotateLuminance(source, width = 3, height = 2, rotationDegrees = 45)
        }
    }

    @Test
    fun `non-positive dimensions are rejected`() {
        assertFailsWith<IllegalArgumentException> {
            rotateLuminance(source, width = 0, height = 2, rotationDegrees = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            rotateLuminance(source, width = 3, height = -1, rotationDegrees = 0)
        }
    }
}
