package com.sensescan.scanner

import com.sensescan.guidance.geometry.ImageRect
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [computeLiveZxingCrop] and [copyYPlaneCrop] in isolation: no Android types, no camera,
 * just [ImageRect]s and [ByteBuffer]s, mirroring the style of `FrameBrightnessTest`
 * (row-stride padding) and `MapUprightBarcodeBoxTest` (asymmetric boxes so a swapped
 * axis cannot pass by coincidence).
 */
class LiveZxingCropTest {

    // ---------------------------------------------------------------------
    // computeLiveZxingCrop
    // ---------------------------------------------------------------------

    @Test
    fun `expands the box by the margin ratio of its larger side`() {
        // box is 100x40, larger side 100, so a 15% margin is 15px on every edge.
        val box = ImageRect(left = 200, top = 200, right = 300, bottom = 240)

        val crop = computeLiveZxingCrop(box, planeWidth = 2000, planeHeight = 2000, marginRatio = 0.15, minMarginPx = 1)

        assertEquals(ImageRect(left = 185, top = 185, right = 315, bottom = 255), crop?.rect)
    }

    @Test
    fun `a very small box still gets the margin floor`() {
        // box is 4x4, 15% of that rounds to 1px -- far below any useful quiet zone.
        val box = ImageRect(left = 500, top = 500, right = 504, bottom = 504)

        val crop = computeLiveZxingCrop(box, planeWidth = 2000, planeHeight = 2000, marginRatio = 0.15, minMarginPx = 8)

        assertEquals(ImageRect(left = 492, top = 492, right = 512, bottom = 512), crop?.rect)
    }

    @Test
    fun `the crop is clamped to the plane's own edges`() {
        val box = ImageRect(left = 5, top = 5, right = 50, bottom = 45)

        val crop = computeLiveZxingCrop(box, planeWidth = 640, planeHeight = 480, marginRatio = 0.15, minMarginPx = 10)

        assertEquals(0, crop?.rect?.left)
        assertEquals(0, crop?.rect?.top)
    }

    @Test
    fun `a box entirely outside the plane, even after margin, yields no crop`() {
        // 50x50 box, margin ~8px -- its right/bottom edge (plus margin) still never
        // reaches the plane's zero edge.
        val box = ImageRect(left = -200, top = -200, right = -150, bottom = -150)

        val crop = computeLiveZxingCrop(box, planeWidth = 640, planeHeight = 480)

        assertNull(crop)
    }

    @Test
    fun `a degenerate box is rejected before any margin math`() {
        val zeroWidth = ImageRect(left = 100, top = 100, right = 100, bottom = 200)
        val negativeHeight = ImageRect(left = 100, top = 200, right = 200, bottom = 100)

        assertNull(computeLiveZxingCrop(zeroWidth, planeWidth = 640, planeHeight = 480))
        assertNull(computeLiveZxingCrop(negativeHeight, planeWidth = 640, planeHeight = 480))
    }

    @Test
    fun `a crop within the size cap needs no downsampling`() {
        val box = ImageRect(left = 100, top = 100, right = 300, bottom = 300)

        val crop = computeLiveZxingCrop(box, planeWidth = 2000, planeHeight = 2000, maxCropSide = 800)

        assertEquals(1, crop?.downsampleFactor)
    }

    @Test
    fun `a crop past the size cap is downsampled by the ceiling ratio`() {
        // A 1000x1000 box (plus margin) with a 500px cap must downsample by at least 2x
        // on its larger side.
        val box = ImageRect(left = 0, top = 0, right = 1000, bottom = 1000)

        val crop = computeLiveZxingCrop(box, planeWidth = 2000, planeHeight = 2000, marginRatio = 0.0, minMarginPx = 0, maxCropSide = 500)

        assertEquals(2, crop?.downsampleFactor)
        assertEquals(ImageRect(left = 0, top = 0, right = 1000, bottom = 1000), crop?.rect)
    }

    // ---------------------------------------------------------------------
    // copyYPlaneCrop
    // ---------------------------------------------------------------------

    /** A Y plane of [width] x [height], value [value] with [padding] bytes per row beyond [width]. */
    private fun plane(width: Int, height: Int, value: (row: Int, col: Int) -> Int, padding: Int = 0): ByteBuffer {
        val rowStride = width + padding
        val bytes = ByteArray(rowStride * height) { index ->
            val row = index / rowStride
            val col = index % rowStride
            if (col < width) value(row, col).toByte() else PADDING_BYTE
        }
        return ByteBuffer.wrap(bytes)
    }

    @Test
    fun `copies exactly the crop rectangle, ignoring row padding`() {
        val buffer = plane(width = 20, height = 10, value = { row, col -> row * 20 + col }, padding = 12)
        val crop = ImageRect(left = 2, top = 3, right = 6, bottom = 5)

        val (width, height, bytes) = copyYPlaneCrop(buffer, sourceRowStride = 32, crop = crop)

        assertEquals(4, width)
        assertEquals(2, height)
        val expected = byteArrayOf(
            (3 * 20 + 2).toByte(),
            (3 * 20 + 3).toByte(),
            (3 * 20 + 4).toByte(),
            (3 * 20 + 5).toByte(),
            (4 * 20 + 2).toByte(),
            (4 * 20 + 3).toByte(),
            (4 * 20 + 4).toByte(),
            (4 * 20 + 5).toByte(),
        )
        assertTrue(expected.contentEquals(bytes))
    }

    @Test
    fun `downsampling by 2 keeps every other pixel in both axes`() {
        val buffer = plane(width = 8, height = 8, value = { row, col -> row * 8 + col })
        val crop = ImageRect(left = 0, top = 0, right = 8, bottom = 8)

        val (width, height, bytes) = copyYPlaneCrop(buffer, sourceRowStride = 8, crop = crop, downsampleFactor = 2)

        assertEquals(4, width)
        assertEquals(4, height)
        // Sampled pixel (outRow=1, outCol=1) must be source (row=2, col=2) = 2*8+2 = 18.
        assertEquals(18.toByte(), bytes[1 * width + 1])
        // Sampled pixel (0,0) must be source (0,0) = 0.
        assertEquals(0.toByte(), bytes[0])
    }

    @Test
    fun `copying leaves the buffer position untouched`() {
        val buffer = plane(width = 8, height = 8, value = { _, _ -> 5 })
        buffer.position(3)

        copyYPlaneCrop(buffer, sourceRowStride = 8, crop = ImageRect(0, 0, 8, 8))

        assertEquals(3, buffer.position())
    }

    @Test
    fun `a non-positive crop is rejected`() {
        val buffer = plane(width = 8, height = 8, value = { _, _ -> 0 })

        assertFailsWith<IllegalArgumentException> {
            copyYPlaneCrop(buffer, sourceRowStride = 8, crop = ImageRect(0, 0, 0, 8))
        }
        assertFailsWith<IllegalArgumentException> {
            copyYPlaneCrop(buffer, sourceRowStride = 8, crop = ImageRect(0, 5, 8, 4))
        }
    }

    @Test
    fun `an invalid downsample factor is rejected`() {
        val buffer = plane(width = 8, height = 8, value = { _, _ -> 0 })

        assertFailsWith<IllegalArgumentException> {
            copyYPlaneCrop(buffer, sourceRowStride = 8, crop = ImageRect(0, 0, 8, 8), downsampleFactor = 0)
        }
    }

    // ---------------------------------------------------------------------
    // prepareLiveZxingCrop -- the A review follow-up glue that pairs
    // mapUprightBoxToRawBuffer with computeLiveZxingCrop/copyYPlaneCrop/rotateLuminance.
    // The decode-carrying end-to-end coverage (all four rotations) lives in
    // ZxingReaderTest; these two stay pure and decode-free, exercising just the wiring.
    // ---------------------------------------------------------------------

    @Test
    fun `prepareLiveZxingCrop returns null when the mapped box has nothing to crop`() {
        val buffer = plane(width = 640, height = 480, value = { _, _ -> 0 })
        // Upright box entirely outside the upright frame at rotation 0 (identity
        // mapping), so mapUprightBoxToRawBuffer places it far outside the plane too.
        val uprightBox = ImageRect(left = -300, top = -300, right = -250, bottom = -250)

        val prepared = prepareLiveZxingCrop(
            uprightBox = uprightBox,
            imageProxyWidth = 640,
            imageProxyHeight = 480,
            rotationDegrees = 0,
            lumaBuffer = buffer,
            lumaRowStride = 640,
        )

        assertNull(prepared)
    }

    @Test
    fun `prepareLiveZxingCrop's rotated output is portrait-shaped for a portrait upright box`() {
        // A 640x480 raw plane, rotationDegrees=90 -- the upright frame is 480x640
        // (swapped). A portrait-shaped upright box (narrower than tall) must still come
        // back portrait-shaped after mapUprightBoxToRawBuffer un-rotates it into the
        // landscape raw plane and rotateLuminance rotates the raw crop back upright --
        // proving the two functions' rotation conventions actually pair up, not just
        // that each compiles against the other.
        val buffer = plane(width = 640, height = 480, value = { _, _ -> 128 })
        val uprightBox = ImageRect(left = 200, top = 250, right = 280, bottom = 390)

        val prepared = prepareLiveZxingCrop(
            uprightBox = uprightBox,
            imageProxyWidth = 640,
            imageProxyHeight = 480,
            rotationDegrees = 90,
            lumaBuffer = buffer,
            lumaRowStride = 640,
        )

        assertNotNull(prepared)
        val (width, height, _) = prepared
        assertTrue(width < height, "expected a portrait crop, got ${width}x$height")
    }

    private companion object {
        val PADDING_BYTE: Byte = 0
    }
}
