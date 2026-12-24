package com.sensescan.scanner

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FrameBrightnessTest {

    /** A luma plane of [width] x [height] filled with [value], with [padding] extra bytes per row. */
    private fun plane(width: Int, height: Int, value: Int, padding: Int = 0): ByteBuffer {
        val rowStride = width + padding
        val bytes = ByteArray(rowStride * height) { index ->
            if (index % rowStride < width) value.toByte() else PADDING_BYTE
        }
        return ByteBuffer.wrap(bytes)
    }

    @Test
    fun `a black frame has zero brightness`() {
        assertEquals(0, meanLuma(plane(64, 48, 0), width = 64, height = 48, rowStride = 64, step = 1))
    }

    @Test
    fun `bright pixels are read unsigned, not as negative bytes`() {
        assertEquals(200, meanLuma(plane(64, 48, 200), width = 64, height = 48, rowStride = 64, step = 1))
    }

    @Test
    fun `the brightest value is 255`() {
        assertEquals(255, meanLuma(plane(16, 16, 255), width = 16, height = 16, rowStride = 16, step = 1))
    }

    @Test
    fun `row padding is not counted as pixels`() {
        val buffer = plane(64, 48, 10, padding = 16)

        assertEquals(10, meanLuma(buffer, width = 64, height = 48, rowStride = 80, step = 1))
    }

    @Test
    fun `half dark and half bright averages between them`() {
        val width = 32
        val height = 32
        val bytes = ByteArray(width * height) { index -> if (index / width < height / 2) 0 else 200.toByte() }

        assertEquals(100, meanLuma(ByteBuffer.wrap(bytes), width, height, rowStride = width, step = 1))
    }

    @Test
    fun `sampling every few pixels still reflects a uniform frame`() {
        assertEquals(180, meanLuma(plane(640, 480, 180), width = 640, height = 480, rowStride = 640, step = 8))
    }

    @Test
    fun `measuring leaves the buffer position untouched`() {
        val buffer = plane(16, 16, 90)
        buffer.position(5)
        meanLuma(buffer, width = 16, height = 16, rowStride = 16, step = 1)

        assertEquals(5, buffer.position())
    }

    @Test
    fun `invalid dimensions are rejected`() {
        val buffer = plane(16, 16, 90)
        assertFailsWith<IllegalArgumentException> { meanLuma(buffer, width = 0, height = 16, rowStride = 16) }
        assertFailsWith<IllegalArgumentException> { meanLuma(buffer, width = 16, height = 16, rowStride = 8) }
        assertFailsWith<IllegalArgumentException> { meanLuma(buffer, width = 16, height = 16, rowStride = 16, step = 0) }
    }

    private companion object {
        /** Bright filler, so counting padding would visibly raise the mean. */
        val PADDING_BYTE: Byte = 250.toByte()
    }
}
