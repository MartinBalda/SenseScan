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
 * Synthetic grey frames for [MatrixCodeLocator]: a 720x540
 * frame, the size the iPhone hands over after sampling every second pixel of its 1440x1080
 * camera frame, as in [BarcodeLocatorTest].
 */
class MatrixCodeLocatorTest {

    private val width = 720
    private val height = 540

    private fun frame(value: Int = 160, stride: Int = width) = Frame(ByteArray(stride * height) { value.toByte() }, stride)

    private class Frame(val bytes: ByteArray, val stride: Int) {
        operator fun set(x: Int, y: Int, value: Int) {
            bytes[y * stride + x] = value.coerceIn(0, 255).toByte()
        }
    }

    private class Random(private var seed: Int) {
        fun bit(): Boolean {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            return (seed shr 16) and 1 == 1
        }
    }

    /**
     * A version 2 QR symbol, 25 modules a side: the three finder patterns with their light
     * separators, the timing rows, and pseudo-random data elsewhere. True is dark.
     */
    private fun qrModules(size: Int = 25, seed: Int = 777): Array<BooleanArray> {
        val random = Random(seed)
        val grid = Array(size) { BooleanArray(size) { random.bit() } }

        fun finder(left: Int, top: Int) {
            for (y in -1..7) {
                for (x in -1..7) {
                    val gx = left + x
                    val gy = top + y
                    if (gx !in 0 until size || gy !in 0 until size) continue
                    val ring = maxOf(abs(x - 3), abs(y - 3))
                    grid[gy][gx] = ring != 2 && ring != 4
                }
            }
        }
        // Alignment patterns, 5x5 nested squares that look like small finders, where the
        // version's table puts them (versions 2, 10 and 13 here), except over the finders.
        val alignment = when (size) {
            25 -> listOf(6, 18)
            57 -> listOf(6, 28, 50)
            69 -> listOf(6, 34, 62)
            else -> emptyList()
        }
        for (cy in alignment) {
            for (cx in alignment) {
                if ((cx < 9 && cy < 9) || (cx > size - 10 && cy < 9) || (cx < 9 && cy > size - 10)) continue
                for (y in -2..2) for (x in -2..2) grid[cy + y][cx + x] = maxOf(abs(x), abs(y)) != 1
            }
        }
        finder(0, 0)
        finder(size - 7, 0)
        finder(0, size - 7)
        for (i in 8 until size - 8) {
            grid[6][i] = i % 2 == 0
            grid[i][6] = i % 2 == 0
        }
        return grid
    }

    /**
     * A DataMatrix symbol, [size] modules a side, or [rows] by [size] when rectangular:
     * solid dark left column and bottom row, the L finder, and alternating clock modules on the
     * top row and right column, dark at the top left and at the bottom right. Pseudo-random data
     * inside. True is dark.
     */
    private fun dataMatrixModules(size: Int = 18, seed: Int = 555, rows: Int = size): Array<BooleanArray> {
        val random = Random(seed)
        val grid = Array(rows) { BooleanArray(size) { random.bit() } }
        for (y in 0 until rows) {
            grid[y][0] = true
            grid[y][size - 1] = (rows - 1 - y) % 2 == 0
        }
        for (x in 0 until size) {
            grid[rows - 1][x] = true
            grid[0][x] = x % 2 == 0
        }
        return grid
    }

    /**
     * A PDF417 symbol of [rows] rows and [columns] data codewords a row: the start pattern
     * 8 1 1 1 1 1 1 3, two row indicators and the data, each a codeword of 4 bars and 4 spaces
     * 1 to 6 modules wide summing 17, and the stop pattern 7 1 1 3 1 1 1 2 1. One grid row per
     * symbol row, drawn 3 modules tall. [fixed] puts the same codewords at those positions on
     * every row, counting the left row indicator as 0. True is dark.
     */
    private fun pdf417Modules(
        rows: Int = 10,
        columns: Int = 4,
        seed: Int = 417,
        fixed: Map<Int, List<Int>> = emptyMap(),
    ): Array<BooleanArray> {
        val random = Random(seed)

        fun pick(limit: Int): Int {
            var value = 0
            repeat(4) { value = value * 2 + if (random.bit()) 1 else 0 }
            return value % limit
        }
        return Array(rows) {
            val widths = mutableListOf(8, 1, 1, 1, 1, 1, 1, 3)
            repeat(columns + 2) { position ->
                fixed[position]?.let {
                    widths += it
                    return@repeat
                }
                val codeword = IntArray(8) { 1 }
                var extra = 9
                while (extra > 0) {
                    val element = pick(8)
                    if (codeword[element] < 6) {
                        codeword[element]++
                        extra--
                    }
                }
                widths += codeword.toList()
            }
            widths += listOf(7, 1, 1, 3, 1, 1, 1, 2, 1)
            val row = BooleanArray(widths.sum())
            var x = 0
            for ((index, width) in widths.withIndex()) {
                repeat(width) { row[x++] = index % 2 == 0 }
            }
            row
        }
    }

    /** Text-like noise: the same pseudo-random grid with no finder patterns. */
    private fun noiseModules(size: Int = 25): Array<BooleanArray> {
        val random = Random(4242)
        return Array(size) { BooleanArray(size) { random.bit() } }
    }

    /**
     * Draws [grid] centred on ([cx], [cy]) with [modulePx] pixels per module, turned [degrees],
     * on a light quiet zone of 4 modules. Dark modules are 30, light ones 220. [rowPx] is a row's
     * height, [modulePx] unless given.
     */
    private fun Frame.drawGrid(
        grid: Array<BooleanArray>,
        cx: Int,
        cy: Int,
        modulePx: Float,
        degrees: Double = 0.0,
        rowPx: Float = modulePx,
    ) {
        val rows = grid.size
        val columns = grid[0].size
        val angle = degrees * PI / 180.0
        val halfU = columns * modulePx / 2.0 + 4 * modulePx
        val halfV = rows * rowPx / 2.0 + 4 * modulePx
        val reach = (maxOf(halfU, halfV) * 1.5).toInt()
        for (y in (cy - reach).coerceAtLeast(0) until (cy + reach).coerceAtMost(height)) {
            for (x in (cx - reach).coerceAtLeast(0) until (cx + reach).coerceAtMost(width)) {
                val dx = x - cx + 0.5
                val dy = y - cy + 0.5
                val u = dx * cos(angle) + dy * sin(angle) + halfU
                val v = -dx * sin(angle) + dy * cos(angle) + halfV
                if (u < 0 || v < 0 || u >= 2 * halfU || v >= 2 * halfV) continue
                val column = floor((u - 4 * modulePx) / modulePx).toInt()
                val row = floor((v - 4 * modulePx) / rowPx).toInt()
                val dark = u >= 4 * modulePx && v >= 4 * modulePx && column in 0 until columns && row in 0 until rows && grid[row][column]
                this[x, y] = if (dark) 30 else 220
            }
        }
    }

    /** 95 vertical modules like an EAN-13, [barPx] long. */
    private fun Frame.drawBars(cx: Int, cy: Int, modulePx: Int, barPx: Int) {
        val random = Random(12345)
        val left = cx - 95 * modulePx / 2
        for (module in 0 until 95) {
            val dark = module % 2 == 0 || random.bit()
            if (!dark) continue
            for (y in cy - barPx / 2 until cy + barPx / 2) {
                for (x in left + module * modulePx until left + (module + 1) * modulePx) this[x, y] = 30
            }
        }
    }

    /**
     * Three passes of a [radius] box blur, close to a Gaussian of sigma
     * sqrt(radius * (radius + 1)), as a camera out of focus.
     */
    private fun Frame.blur(radius: Int) {
        val line = IntArray(maxOf(width, height))
        repeat(3) {
            for (y in 0 until height) {
                for (x in 0 until width) line[x] = bytes[y * stride + x].toInt() and 0xFF
                for (x in 0 until width) {
                    var sum = 0
                    for (k in -radius..radius) sum += line[(x + k).coerceIn(0, width - 1)]
                    this[x, y] = sum / (2 * radius + 1)
                }
            }
            for (x in 0 until width) {
                for (y in 0 until height) line[y] = bytes[y * stride + x].toInt() and 0xFF
                for (y in 0 until height) {
                    var sum = 0
                    for (k in -radius..radius) sum += line[(y + k).coerceIn(0, height - 1)]
                    this[x, y] = sum / (2 * radius + 1)
                }
            }
        }
    }

    private fun locate(frame: Frame) = MatrixCodeLocator().locate(frame.bytes, width, height, frame.stride)

    /**
     * The located box is centred on ([cx], [cy]) and is [side] pixels across and [sideY] down,
     * within [slack].
     */
    private fun assertFound(
        frame: Frame,
        cx: Int,
        cy: Int,
        side: Float,
        modules: Int = 25,
        slack: Float = 0.03f,
        kind: MatrixCodeKind = MatrixCodeKind.QR_CODE,
        sideY: Float = side,
    ) {
        val found = locate(frame)
        assertEquals(1, found.size, "located $found")
        val code = found.first()
        assertEquals(kind, code.kind, "kind of $code")
        assertEquals(cx / width.toFloat(), code.box.centerX, slack, "centerX of ${code.box}")
        assertEquals(cy / height.toFloat(), code.box.centerY, slack, "centerY of ${code.box}")
        assertEquals(side / width, code.box.width, slack, "width of ${code.box}")
        assertEquals(sideY / height, code.box.height, slack, "height of ${code.box}")
        assertTrue(abs(code.modules - modules) <= 2, "estimated ${code.modules} modules, drawn $modules")
    }

    @Test
    fun `locates a large upright QR code`() {
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 360, cy = 270, modulePx = 8f)
        assertFound(frame, 360, 270, side = 25 * 8f)
    }

    @Test
    fun `locates a far QR code off centre at two pixels a module`() {
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 180, cy = 400, modulePx = 2f)
        assertFound(frame, 180, 400, side = 25 * 2f)
    }

    @Test
    fun `locates a dense QR code of 57 modules`() {
        val frame = frame()
        frame.drawGrid(qrModules(size = 57), cx = 400, cy = 260, modulePx = 4f)
        assertFound(frame, 400, 260, side = 57 * 4f, modules = 57)
    }

    @Test
    fun `locates a version 13 QR code once despite its alignment patterns`() {
        val frame = frame()
        frame.drawGrid(qrModules(size = 69), cx = 360, cy = 270, modulePx = 4f)
        assertFound(frame, 360, 270, side = 69 * 4f, modules = 69)
    }

    @Test
    fun `locates a QR code turned 30 degrees`() {
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 360, cy = 270, modulePx = 6f, degrees = 30.0)
        // The box of a square turned 30 degrees is cos 30 + sin 30 times its side.
        val side = 25 * 6f * (cos(PI / 6) + sin(PI / 6)).toFloat()
        assertFound(frame, 360, 270, side = side, slack = 0.04f)
    }

    @Test
    fun `locates a QR code upside down`() {
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 300, cy = 300, modulePx = 5f, degrees = 180.0)
        assertFound(frame, 300, 300, side = 25 * 5f)
    }

    @Test
    fun `locates a QR code out of focus by two fifths of a module`() {
        // A sigma of 2.45 px at 6 px a module, as a blurred test image. At three
        // quarters of a module the rings fade to 4 grey levels and no turn is left.
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 360, cy = 270, modulePx = 6f)
        frame.blur(radius = 2)
        assertFound(frame, 360, 270, side = 25 * 6f, slack = 0.04f)
    }

    @Test
    fun `locates a far QR code slightly out of focus`() {
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 400, cy = 200, modulePx = 3f)
        frame.blur(radius = 1)
        assertFound(frame, 400, 200, side = 25 * 3f)
    }

    @Test
    fun `locates an upright DataMatrix from its L border and clock edges`() {
        val frame = frame()
        frame.drawGrid(dataMatrixModules(), cx = 360, cy = 270, modulePx = 8f)
        assertFound(frame, 360, 270, side = 18 * 8f, modules = 18, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `locates a far DataMatrix at three pixels a module`() {
        val frame = frame()
        frame.drawGrid(dataMatrixModules(size = 24), cx = 200, cy = 380, modulePx = 3f)
        assertFound(frame, 200, 380, side = 24 * 3f, modules = 24, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `locates a DataMatrix turned 30 degrees`() {
        val frame = frame()
        frame.drawGrid(dataMatrixModules(), cx = 360, cy = 270, modulePx = 7f, degrees = 30.0)
        val side = 18 * 7f * (cos(PI / 6) + sin(PI / 6)).toFloat()
        assertFound(frame, 360, 270, side = side, modules = 18, slack = 0.04f, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `locates a DataMatrix upside down`() {
        val frame = frame()
        frame.drawGrid(dataMatrixModules(size = 20), cx = 330, cy = 260, modulePx = 6f, degrees = 180.0)
        assertFound(frame, 330, 260, side = 20 * 6f, modules = 20, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `locates a DataMatrix slightly out of focus`() {
        val frame = frame()
        frame.drawGrid(dataMatrixModules(size = 22), cx = 360, cy = 270, modulePx = 5f)
        frame.blur(radius = 1)
        assertFound(frame, 360, 270, side = 22 * 5f, modules = 22, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `locates a rectangular DataMatrix by its longer side`() {
        // ECC200 also has rectangular symbols, 8x18 to 16x48, with the same L and clock.
        val frame = frame()
        frame.drawGrid(dataMatrixModules(size = 36, rows = 12), cx = 360, cy = 270, modulePx = 5f)
        assertFound(frame, 360, 270, side = 36 * 5f, sideY = 12 * 5f, modules = 36, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `reports a QR code and a DataMatrix side by side with their kinds`() {
        // A DataMatrix is dropped only when centred inside a QR code.
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 200, cy = 270, modulePx = 6f)
        frame.drawGrid(dataMatrixModules(), cx = 530, cy = 270, modulePx = 6f)
        val found = locate(frame)
        assertEquals(listOf(MatrixCodeKind.QR_CODE, MatrixCodeKind.DATA_MATRIX), found.map { it.kind }, "located $found")
        assertEquals(530 / width.toFloat(), found[1].box.centerX, 0.03f)
    }

    @Test
    fun `cuts mixed kinds to maxResults by size`() {
        // Both kinds share one size order.
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 200, cy = 270, modulePx = 4f)
        frame.drawGrid(dataMatrixModules(), cx = 530, cy = 270, modulePx = 8f)
        val found = MatrixCodeLocator(maxResults = 1).locate(frame.bytes, width, height)
        assertEquals(listOf(MatrixCodeKind.DATA_MATRIX), found.map { it.kind }, "located $found")
    }

    @Test
    fun `locates an upright PDF417 from its start and stop patterns`() {
        // 10 rows of 4 codewords: 69 + 17 x 4 = 137 modules wide, 30 tall.
        val frame = frame()
        frame.drawGrid(pdf417Modules(), cx = 360, cy = 270, modulePx = 3f, rowPx = 9f)
        assertFound(frame, 360, 270, side = 137 * 3f, sideY = 10 * 9f, modules = 137, kind = MatrixCodeKind.PDF417)
    }

    @Test
    fun `locates a far PDF417 at two pixels a module`() {
        val frame = frame()
        frame.drawGrid(pdf417Modules(rows = 8, columns = 2), cx = 220, cy = 380, modulePx = 2f, rowPx = 6f)
        assertFound(frame, 220, 380, side = 103 * 2f, sideY = 8 * 6f, modules = 103, kind = MatrixCodeKind.PDF417)
    }

    @Test
    fun `locates a PDF417 turned 20 degrees`() {
        val frame = frame()
        frame.drawGrid(pdf417Modules(), cx = 360, cy = 270, modulePx = 3f, degrees = 20.0, rowPx = 9f)
        val angle = PI / 9
        val across = (137 * 3f * cos(angle) + 90f * sin(angle)).toFloat()
        val down = (137 * 3f * sin(angle) + 90f * cos(angle)).toFloat()
        assertFound(frame, 360, 270, side = across, sideY = down, modules = 137, slack = 0.04f, kind = MatrixCodeKind.PDF417)
    }

    @Test
    fun `locates a PDF417 upside down`() {
        val frame = frame()
        frame.drawGrid(pdf417Modules(), cx = 360, cy = 270, modulePx = 3f, degrees = 180.0, rowPx = 9f)
        assertFound(frame, 360, 270, side = 137 * 3f, sideY = 10 * 9f, modules = 137, kind = MatrixCodeKind.PDF417)
    }

    @Test
    fun `locates a PDF417 held upright on its side`() {
        val frame = frame()
        frame.drawGrid(pdf417Modules(columns = 2), cx = 360, cy = 270, modulePx = 3f, degrees = 90.0, rowPx = 9f)
        assertFound(frame, 360, 270, side = 10 * 9f, sideY = 103 * 3f, modules = 103, kind = MatrixCodeKind.PDF417)
    }

    @Test
    fun `locates a PDF417 slightly out of focus`() {
        val frame = frame()
        frame.drawGrid(pdf417Modules(columns = 3), cx = 360, cy = 270, modulePx = 4f, rowPx = 12f)
        frame.blur(radius = 1)
        assertFound(frame, 360, 270, side = 120 * 4f, sideY = 10 * 12f, modules = 120, kind = MatrixCodeKind.PDF417)
    }

    @Test
    fun `locates two PDF417 codes side by side as two`() {
        // A start band must pair with its own stop, not the next code's.
        val frame = frame()
        frame.drawGrid(pdf417Modules(columns = 2), cx = 180, cy = 270, modulePx = 3f, rowPx = 9f)
        frame.drawGrid(pdf417Modules(columns = 2, seed = 99), cx = 540, cy = 270, modulePx = 3f, rowPx = 9f)
        val found = locate(frame)
        assertEquals(listOf(MatrixCodeKind.PDF417, MatrixCodeKind.PDF417), found.map { it.kind }, "located $found")
        val centres = found.map { it.box.centerX }.sorted()
        assertEquals(180f / width, centres[0], 0.03f, "centres of $found")
        assertEquals(540f / width, centres[1], 0.03f, "centres of $found")
        for (code in found) assertEquals(103 * 3f / width, code.box.width, 0.03f, "width of ${code.box}")
    }

    @Test
    fun `locates two upside-down PDF417 codes side by side as two`() {
        // Read backwards, the pairing must keep each code apart too.
        val frame = frame()
        frame.drawGrid(pdf417Modules(columns = 2), cx = 180, cy = 270, modulePx = 3f, degrees = 180.0, rowPx = 9f)
        frame.drawGrid(pdf417Modules(columns = 2, seed = 99), cx = 540, cy = 270, modulePx = 3f, degrees = 180.0, rowPx = 9f)
        val found = locate(frame)
        assertEquals(listOf(MatrixCodeKind.PDF417, MatrixCodeKind.PDF417), found.map { it.kind }, "located $found")
        val centres = found.map { it.box.centerX }.sorted()
        assertEquals(180f / width, centres[0], 0.03f, "centres of $found")
        assertEquals(540f / width, centres[1], 0.03f, "centres of $found")
    }

    @Test
    fun `locates two turned PDF417 codes side by side as two`() {
        // Off the line joining a pair, distances mix offsets along a line and line numbers, both in pixels.
        val frame = frame()
        frame.drawGrid(pdf417Modules(columns = 2), cx = 190, cy = 200, modulePx = 3f, degrees = 20.0, rowPx = 9f)
        frame.drawGrid(pdf417Modules(columns = 2, seed = 99), cx = 530, cy = 330, modulePx = 3f, degrees = 20.0, rowPx = 9f)
        val found = locate(frame)
        assertEquals(listOf(MatrixCodeKind.PDF417, MatrixCodeKind.PDF417), found.map { it.kind }, "located $found")
        val sorted = found.sortedBy { it.box.centerX }
        assertEquals(190f / width, sorted[0].box.centerX, 0.03f, "centres of $found")
        assertEquals(200f / height, sorted[0].box.centerY, 0.03f, "centres of $found")
        assertEquals(530f / width, sorted[1].box.centerX, 0.03f, "centres of $found")
        assertEquals(330f / height, sorted[1].box.centerY, 0.03f, "centres of $found")
    }

    @Test
    fun `locates a whole PDF417 whose data repeats a stop-like codeword`() {
        // Codeword 6 1 1 3 1 1 1 3 then a 1-module bar spaces its turns like a stop pattern;
        // repeated down a column, as padding is, it makes a false stop band inside the code.
        // At codeword 4 the false stop's edge is 102 modules from the start, inside the 80-600 range.
        val fixed = mapOf(4 to listOf(6, 1, 1, 3, 1, 1, 1, 3), 5 to listOf(1, 1, 1, 1, 1, 1, 5, 6))
        val frame = frame()
        frame.drawGrid(pdf417Modules(fixed = fixed), cx = 360, cy = 270, modulePx = 3f, rowPx = 9f)
        assertFound(frame, 360, 270, side = 137 * 3f, sideY = 10 * 9f, modules = 137, kind = MatrixCodeKind.PDF417)
    }

    @Test
    fun `finds nothing in fine text-like noise`() {
        // At 1.5 px a module a 1-module gap may measure 0.4 to 2.6 px.
        val frame = frame()
        frame.drawGrid(noiseModules(size = 150), cx = 360, cy = 270, modulePx = 1.5f)
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `locates the narrowest DataMatrix standing up`() {
        // 8x18 turned 90 degrees: the clock sides are the short ones.
        val frame = frame()
        frame.drawGrid(dataMatrixModules(size = 18, rows = 8), cx = 360, cy = 270, modulePx = 7f, degrees = 90.0)
        assertFound(frame, 360, 270, side = 8 * 7f, sideY = 18 * 7f, modules = 18, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `locates a rectangular DataMatrix turned 25 degrees`() {
        val frame = frame()
        frame.drawGrid(dataMatrixModules(size = 32, rows = 8), cx = 360, cy = 270, modulePx = 6f, degrees = 25.0)
        val angle = 25 * PI / 180
        val across = (32 * 6f * cos(angle) + 8 * 6f * sin(angle)).toFloat()
        val down = (32 * 6f * sin(angle) + 8 * 6f * cos(angle)).toFloat()
        assertFound(frame, 360, 270, side = across, sideY = down, modules = 32, slack = 0.04f, kind = MatrixCodeKind.DATA_MATRIX)
    }

    @Test
    fun `finds nothing in a PDF417 start pattern without its stop`() {
        val frame = frame()
        val symbol = pdf417Modules()
        frame.drawGrid(Array(symbol.size) { symbol[it].copyOf(120) }, cx = 360, cy = 270, modulePx = 3f, rowPx = 9f)
        assertEquals(emptyList(), locate(frame).filter { it.kind == MatrixCodeKind.PDF417 })
    }

    @Test
    fun `reports a slightly blurred QR code alone and not also as a DataMatrix`() {
        // Its edges, finder rows and timing can pass for an L and a clock.
        val frame = frame()
        frame.drawGrid(qrModules(seed = 3), cx = 360, cy = 270, modulePx = 3.5f)
        frame.blur(radius = 1)
        assertFound(frame, 360, 270, side = 25 * 3.5f)
    }

    @Test
    fun `finds nothing in random modules framed by four solid sides`() {
        val grid = noiseModules(size = 18)
        for (i in 0 until 18) {
            grid[i][0] = true
            grid[i][17] = true
            grid[0][i] = true
            grid[17][i] = true
        }
        val frame = frame()
        frame.drawGrid(grid, cx = 360, cy = 270, modulePx = 8f)
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `reads a frame whose rows are padded`() {
        val frame = frame(stride = width + 64)
        frame.drawGrid(qrModules(), cx = 360, cy = 270, modulePx = 6f)
        val found = MatrixCodeLocator().locate(frame.bytes, width, height, frame.stride)
        assertEquals(1, found.size, "located $found")
    }

    @Test
    fun `finds nothing in a plain frame`() {
        assertEquals(emptyList(), locate(frame()))
    }

    @Test
    fun `finds nothing in text-like noise`() {
        val frame = frame()
        frame.drawGrid(noiseModules(size = 61), cx = 360, cy = 270, modulePx = 4f)
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `finds nothing in three finder patterns in a line`() {
        val finder = Array(7) { y -> BooleanArray(7) { x -> maxOf(abs(x - 3), abs(y - 3)) != 2 } }
        val frame = frame()
        for (cx in listOf(200, 340, 480)) frame.drawGrid(finder, cx = cx, cy = 270, modulePx = 6f)
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `finds nothing in three alignment patterns`() {
        // Inside a large QR code its 5x5 alignment patterns form right isosceles triangles; their
        // rings are 1 module apart, a finder's centre 2.
        val alignment = Array(5) { y -> BooleanArray(5) { x -> maxOf(abs(x - 2), abs(y - 2)) != 1 } }
        val frame = frame()
        for ((cx, cy) in listOf(250 to 150, 450 to 150, 250 to 350)) frame.drawGrid(alignment, cx = cx, cy = cy, modulePx = 9f)
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `finds nothing in a 1D barcode`() {
        val frame = frame()
        frame.drawBars(cx = 360, cy = 270, modulePx = 4, barPx = 200)
        assertEquals(emptyList(), locate(frame))
    }

    @Test
    fun `locates two QR codes in one frame largest first`() {
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 200, cy = 270, modulePx = 6f)
        frame.drawGrid(qrModules(seed = 99), cx = 530, cy = 270, modulePx = 4f)
        val found = locate(frame)
        assertEquals(2, found.size, "located $found")
        assertEquals(200 / width.toFloat(), found[0].box.centerX, 0.03f, "first is the larger code")
        assertEquals(530 / width.toFloat(), found[1].box.centerX, 0.03f, "second is the smaller code")
    }

    @Test
    fun `keeps only the largest codes up to maxResults`() {
        val frame = frame()
        frame.drawGrid(qrModules(), cx = 200, cy = 270, modulePx = 6f)
        frame.drawGrid(qrModules(seed = 99), cx = 530, cy = 270, modulePx = 4f)
        val found = MatrixCodeLocator(maxResults = 1).locate(frame.bytes, width, height)
        assertEquals(1, found.size, "located $found")
        assertEquals(200 / width.toFloat(), found[0].box.centerX, 0.03f)
    }

    @Test
    fun `rejects a minContrast below 1`() {
        assertFailsWith<IllegalArgumentException> { MatrixCodeLocator(minContrast = 0) }
    }

    @Test
    fun `rejects a maxResults below 1`() {
        assertFailsWith<IllegalArgumentException> { MatrixCodeLocator(maxResults = 0) }
    }

    @Test
    fun `rejects a rowStride below the width`() {
        assertFailsWith<IllegalArgumentException> {
            MatrixCodeLocator().locate(ByteArray(width * height), width, height, width - 1)
        }
    }
}
