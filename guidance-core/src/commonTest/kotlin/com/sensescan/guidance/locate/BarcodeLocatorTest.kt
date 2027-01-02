package com.sensescan.guidance.locate

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Synthetic grey frames for [BarcodeLocator]: a 720x540 frame, the
 * size the iPhone hands over after sampling every second pixel of its 1440x1080 camera frame.
 */
class BarcodeLocatorTest {

    private val width = 720
    private val height = 540

    private fun frame(value: Int = 160, stride: Int = width) = Frame(ByteArray(stride * height) { value.toByte() }, stride)

    private class Frame(val bytes: ByteArray, val stride: Int) {
        operator fun set(x: Int, y: Int, value: Int) {
            bytes[y * stride + x] = value.coerceIn(0, 255).toByte()
        }
    }

    /** 95 modules like an EAN-13: guards at both ends and in the middle, the rest pseudo-random. */
    private val modules: BooleanArray = run {
        var seed = 12345
        BooleanArray(95) { i ->
            when (i) {
                0, 2, 46, 48, 92, 94 -> true

                1, 45, 47, 49, 93 -> false

                else -> {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    (seed shr 16) and 1 == 1
                }
            }
        }
    }

    /**
     * Draws a code centred on ([cx], [cy]) with [modulePx] pixels per module and bars [barPx]
     * long, its bars turned [degrees] from vertical. Dark bars are 30, spaces 220.
     */
    private fun Frame.drawCode(cx: Int, cy: Int, modulePx: Float, barPx: Int, degrees: Double = 0.0) {
        val angle = degrees * PI / 180.0
        val across = 95 * modulePx
        val reach = (across + barPx).toInt()
        for (y in (cy - reach).coerceAtLeast(0) until (cy + reach).coerceAtMost(height)) {
            for (x in (cx - reach).coerceAtLeast(0) until (cx + reach).coerceAtMost(width)) {
                val dx = x - cx + 0.5
                val dy = y - cy + 0.5
                val u = dx * cos(angle) + dy * sin(angle) + across / 2
                val v = -dx * sin(angle) + dy * cos(angle)
                if (u < 0 || u >= across || abs(v) > barPx / 2.0) continue
                val module = floor(u / modulePx).toInt()
                this[x, y] = if (modules[module]) 30 else 220
            }
        }
    }

    private fun locate(frame: Frame) = BarcodeLocator().locate(frame.bytes, width, height, frame.stride)

    /** The located box covers the drawn code's centre and is within [slack] of its size. */
    private fun assertFound(frame: Frame, cx: Int, cy: Int, boxWidth: Int, boxHeight: Int, slack: Float = 0.06f) {
        val found = locate(frame)
        assertTrue(found.isNotEmpty(), "no code located")
        val box = found.first().box
        assertEquals(cx / width.toFloat(), box.centerX, slack, "centerX of $box")
        assertEquals(cy / height.toFloat(), box.centerY, slack, "centerY of $box")
        assertEquals(boxWidth / width.toFloat(), box.width, slack, "width of $box")
        assertEquals(boxHeight / height.toFloat(), box.height, slack, "height of $box")
    }

    @Test
    fun `locates a large upright code`() {
        val frame = frame().apply { drawCode(cx = 300, cy = 260, modulePx = 3f, barPx = 160) }
        assertFound(frame, cx = 300, cy = 260, boxWidth = 285, boxHeight = 160)
    }

    @Test
    fun `locates a small far code with one pixel per module`() {
        val frame = frame().apply { drawCode(cx = 520, cy = 140, modulePx = 1f, barPx = 60) }
        assertFound(frame, cx = 520, cy = 140, boxWidth = 95, boxHeight = 60)
    }

    @Test
    fun `locates a code turned a quarter turn`() {
        val frame = frame().apply { drawCode(cx = 360, cy = 270, modulePx = 2f, barPx = 120, degrees = 90.0) }
        assertFound(frame, cx = 360, cy = 270, boxWidth = 120, boxHeight = 190)
    }

    @Test
    fun `locates a tilted code and boxes its whole extent`() {
        // 190 px across and 120 px of bar, turned 30 degrees: 190 cos 30 + 120 sin 30 = 225 px
        // wide and 190 sin 30 + 120 cos 30 = 199 px tall.
        val frame = frame().apply { drawCode(cx = 380, cy = 300, modulePx = 2f, barPx = 120, degrees = 30.0) }
        assertFound(frame, cx = 380, cy = 300, boxWidth = 225, boxHeight = 199)
    }

    @Test
    fun `finds nothing in a frame smaller than one cell`() {
        assertEquals(emptyList(), BarcodeLocator().locate(ByteArray(8 * 8), width = 8, height = 8))
    }

    @Test
    fun `rejects settings and frames it cannot search`() {
        assertFailsWith<IllegalArgumentException> { BarcodeLocator(cellSize = 1) }
        val locator = BarcodeLocator()
        assertFailsWith<IllegalArgumentException> { locator.locate(ByteArray(1), width = 1, height = 1) }
        assertFailsWith<IllegalArgumentException> { locator.locate(ByteArray(100 * 100), width = 100, height = 100, rowStride = 99) }
        assertFailsWith<IllegalArgumentException> { locator.locate(ByteArray(100 * 99), width = 100, height = 100) }
    }

    @Test
    fun `reads the rows at their stride and ignores the padding`() {
        val stride = width + 64
        val frame = frame(stride = stride).apply {
            for (y in 0 until height) for (x in width until stride) this[x, y] = if (x % 2 == 0) 0 else 255
            drawCode(cx = 300, cy = 260, modulePx = 3f, barPx = 160)
        }
        assertFound(frame, cx = 300, cy = 260, boxWidth = 285, boxHeight = 160)
    }

    @Test
    fun `finds nothing in a plain frame with sensor noise`() {
        var seed = 99
        val frame = frame().apply {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    this[x, y] = 120 + (seed shr 16) % 17 - 8
                }
            }
        }
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `finds nothing on a single sharp edge`() {
        val frame = frame().apply {
            for (y in 0 until height) for (x in 0 until width / 2) this[x, y] = 20
        }
        assertEquals(emptyList(), locate(frame))
    }

    /**
     * Evenly spaced stripes, like fern leaflets on a tablecloth or a grille: parallel and
     * even, but every bar and gap the same width, which a code never is.
     */
    @Test
    fun `finds nothing on evenly spaced stripes`() {
        val frame = frame().apply {
            for (y in 150 until 350) for (x in 200 until 440) this[x, y] = if ((x / 4) % 2 == 0) 40 else 210
        }
        assertEquals(emptyList(), locate(frame))
    }

    /**
     * A code's bar pattern broken every few pixels at varying places, like a column of small
     * print whose lines blur into bars: the bars do not run the region's whole length.
     */
    @Test
    fun `finds nothing on bars broken like lines of words`() {
        val frame = frame().apply {
            drawCode(cx = 330, cy = 270, modulePx = 3f, barPx = 160)
            var seed = 3
            for (x in 180 until 480) {
                var y = 190
                while (y < 350) {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    val gap = 2 + (seed shr 16) % 3
                    val word = 3 + (seed shr 8) % 6
                    for (dy in 0 until gap) if (y + dy < 350) this[x, y + dy] = 220
                    y += gap + word
                }
            }
        }
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `finds nothing on a checkerboard`() {
        val frame = frame().apply {
            for (y in 100 until 400) for (x in 100 until 500) this[x, y] = if ((x / 4 + y / 4) % 2 == 0) 30 else 220
        }
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `lists the larger of two codes first`() {
        val frame = frame().apply {
            drawCode(cx = 150, cy = 120, modulePx = 1f, barPx = 50)
            drawCode(cx = 450, cy = 350, modulePx = 2.5f, barPx = 140)
        }
        val found = locate(frame)
        assertEquals(2, found.size)
        assertEquals(450f / width, found[0].box.centerX, 0.06f)
        assertEquals(150f / width, found[1].box.centerX, 0.06f)
    }
}
