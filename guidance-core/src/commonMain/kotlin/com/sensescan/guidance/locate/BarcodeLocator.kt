package com.sensescan.guidance.locate

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** One place in a frame that looks like a 1D barcode, read or not. */
data class LocatedCode(
    /** In the frame's own orientation, as fractions of its width and height. */
    val box: NormalizedRect,
    /** How many cells the region spans; larger is more certain. */
    val cells: Int,
    /** The direction across the bars, in radians, in the frame's own orientation. */
    val angle: Float = 0f,
)

/**
 * Finds 1D barcodes a decoder cannot read yet, so guidance can start before the read.
 *
 * Android's ML Kit reports such codes (`enableAllPotentialBarcodes()`); iOS ML Kit has no such
 * option, so on iOS every sighting was already a read and the guidance never had time to speak. This is the classic gradient method: the frame is split into
 * [cellSize] cells, and a cell looks like part of a barcode when its brightness changes strongly
 * ([minEnergy]) and almost always in the same direction ([minCoherence]), as across parallel
 * bars. Neighbouring such cells whose directions differ by at most [maxAngleDegrees] form one
 * region, kept when it is at least [minAcross] cells deep across the bars (a lone edge is one or
 * two) and [minAlong] cells along them, with at least [minCells] cells.
 *
 * Forward differences are used, not central ones, because a far code sampled at about one pixel
 * per module alternates every pixel, which central differences cancel out. Text and checks
 * change brightness in many directions, so their coherence stays low. Parallel stripes that are
 * not a code (fabric, grilles) are still found; the device test measures how often.
 */
class BarcodeLocator(
    private val cellSize: Int = 10,
    private val minEnergy: Float = 200f,
    private val minCoherence: Float = 0.75f,
    private val maxAngleDegrees: Float = 20f,
    private val minAcross: Int = 3,
    private val minAlong: Int = 2,
    private val minCells: Int = 6,
    private val maxResults: Int = 4,
) {
    init {
        require(cellSize >= 2) { "cellSize must be at least 2, was $cellSize" }
    }

    /**
     * The regions in a grey frame of [width] x [height] whose rows start every [rowStride]
     * bytes, largest first. Bytes are unsigned brightness, 0 black to 255 white.
     */
    fun locate(luma: ByteArray, width: Int, height: Int, rowStride: Int = width): List<LocatedCode> {
        require(width > 1 && height > 1) { "frame must be at least 2x2, was ${width}x$height" }
        require(rowStride >= width) { "rowStride must be at least width, was $rowStride < $width" }
        require(luma.size >= rowStride * (height - 1) + width) { "luma holds fewer bytes than the frame" }

        val columns = (width - 1) / cellSize
        val rows = (height - 1) / cellSize
        if (columns == 0 || rows == 0) return emptyList()
        val angles = cellAngles(luma, rowStride, columns, rows)
        return regions(angles, columns, rows)
            .mapNotNull { region -> located(region, angles, columns, width, height) }
            .filter { code -> looksLikeBars(luma, rowStride, width, height, code) }
            .sortedByDescending { it.cells }
            .take(maxResults)
    }

    /** Each cell's gradient direction in radians, or NaN when the cell does not look like bars. */
    private fun cellAngles(luma: ByteArray, stride: Int, columns: Int, rows: Int): FloatArray {
        val angles = FloatArray(columns * rows) { Float.NaN }
        val area = (cellSize * cellSize).toFloat()
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                var jxx = 0L
                var jyy = 0L
                var jxy = 0L
                val top = row * cellSize
                val left = column * cellSize
                for (y in top until top + cellSize) {
                    val line = y * stride
                    for (x in left until left + cellSize) {
                        val here = luma[line + x].toInt() and 0xFF
                        val gx = (luma[line + x + 1].toInt() and 0xFF) - here
                        val gy = (luma[line + stride + x].toInt() and 0xFF) - here
                        jxx += gx * gx
                        jyy += gy * gy
                        jxy += gx * gy
                    }
                }
                val energy = (jxx + jyy).toFloat()
                if (energy / area < minEnergy) continue
                val diff = (jxx - jyy).toFloat()
                val coherence = sqrt(diff * diff + 4f * jxy.toFloat() * jxy.toFloat()) / energy
                if (coherence < minCoherence) continue
                angles[row * columns + column] = 0.5f * atan2(2f * jxy.toFloat(), diff)
            }
        }
        return angles
    }

    /** Groups bar-like cells with their 8 neighbours of a similar direction. */
    private fun regions(angles: FloatArray, columns: Int, rows: Int): List<IntArray> {
        val maxDiff = maxAngleDegrees * PI_F / 180f
        val seen = BooleanArray(angles.size)
        val result = mutableListOf<IntArray>()
        val queue = ArrayDeque<Int>()
        for (start in angles.indices) {
            if (seen[start] || angles[start].isNaN()) continue
            seen[start] = true
            queue.addLast(start)
            val members = mutableListOf<Int>()
            while (queue.isNotEmpty()) {
                val cell = queue.removeFirst()
                members += cell
                val cx = cell % columns
                val cy = cell / columns
                for (ny in max(cy - 1, 0)..min(cy + 1, rows - 1)) {
                    for (nx in max(cx - 1, 0)..min(cx + 1, columns - 1)) {
                        val next = ny * columns + nx
                        if (seen[next] || angles[next].isNaN()) continue
                        if (axisDifference(angles[cell], angles[next]) > maxDiff) continue
                        seen[next] = true
                        queue.addLast(next)
                    }
                }
            }
            if (members.size >= minCells) result += members.toIntArray()
        }
        return result
    }

    /** The region's box when it is deep enough across and along its bars. */
    private fun located(region: IntArray, angles: FloatArray, columns: Int, width: Int, height: Int): LocatedCode? {
        // Mean direction of an axis (θ and θ+π are the same), through the doubled angle.
        var sumCos = 0f
        var sumSin = 0f
        for (cell in region) {
            sumCos += cos(2f * angles[cell])
            sumSin += sin(2f * angles[cell])
        }
        val angle = 0.5f * atan2(sumSin, sumCos)
        val acrossX = cos(angle)
        val acrossY = sin(angle)

        var minAcrossPos = Float.MAX_VALUE
        var maxAcrossPos = -Float.MAX_VALUE
        var minAlongPos = Float.MAX_VALUE
        var maxAlongPos = -Float.MAX_VALUE
        var minColumn = Int.MAX_VALUE
        var maxColumn = Int.MIN_VALUE
        var minRow = Int.MAX_VALUE
        var maxRow = Int.MIN_VALUE
        for (cell in region) {
            val column = cell % columns
            val row = cell / columns
            val across = column * acrossX + row * acrossY
            val along = -column * acrossY + row * acrossX
            minAcrossPos = min(minAcrossPos, across)
            maxAcrossPos = max(maxAcrossPos, across)
            minAlongPos = min(minAlongPos, along)
            maxAlongPos = max(maxAlongPos, along)
            minColumn = min(minColumn, column)
            maxColumn = max(maxColumn, column)
            minRow = min(minRow, row)
            maxRow = max(maxRow, row)
        }
        if (maxAcrossPos - minAcrossPos + 1f < minAcross) return null
        if (maxAlongPos - minAlongPos + 1f < minAlong) return null

        val box = NormalizedRect(
            left = minColumn * cellSize / width.toFloat(),
            top = minRow * cellSize / height.toFloat(),
            right = (maxColumn + 1) * cellSize / width.toFloat(),
            bottom = (maxRow + 1) * cellSize / height.toFloat(),
        )
        return LocatedCode(box, region.size, angle)
    }

    /**
     * The second check: reads three lines across the region, at 30, 50 and 70 % of its
     * length along the bars, each split into dark and light at its own mean. A code alternates
     * often ([MIN_TRANSITIONS] on every line: an EAN-13 has 59 edges, an EAN-8 43, a UPC-E 33,
     * while text, wood grain and leaves gave at most 29 in test photos), its bars and
     * spaces vary in width
     * ([MIN_RUN_VARIETY], the spread of the run lengths over their mean, where even stripes such
     * as fern leaflets give about 0), and its bars run the whole length, so the three lines
     * agree ([MIN_AGREEMENT], allowing a shift of up to [MAX_SHIFT] px for a slightly wrong
     * angle). Small print breaks between words, so its lines disagree.
     */
    private fun looksLikeBars(luma: ByteArray, stride: Int, width: Int, height: Int, code: LocatedCode): Boolean {
        val ax = cos(code.angle)
        val ay = sin(code.angle)
        val cx = code.box.centerX * width
        val cy = code.box.centerY * height
        // The box's corners projected on the two axes give the region's extent in pixels.
        val xs = floatArrayOf(code.box.left * width, code.box.right * width)
        val ys = floatArrayOf(code.box.top * height, code.box.bottom * height)
        var minA = Float.MAX_VALUE
        var maxA = -Float.MAX_VALUE
        var minB = Float.MAX_VALUE
        var maxB = -Float.MAX_VALUE
        for (x in xs) {
            for (y in ys) {
                val a = (x - cx) * ax + (y - cy) * ay
                val b = -(x - cx) * ay + (y - cy) * ax
                minA = min(minA, a)
                maxA = max(maxA, a)
                minB = min(minB, b)
                maxB = max(maxB, b)
            }
        }
        // A tilted box overstates both extents; the inner half of the cross axis stays on the code.
        val spanB = maxB - minB
        val lines = LINE_POSITIONS.map { t ->
            val b = minB + spanB * (0.25f + 0.5f * t)
            readLine(luma, stride, width, height, cx, cy, ax, ay, minA, maxA, b)
        }
        if (lines.any { it.size < MIN_LINE_PX }) return false
        val bits = lines.map { binarize(it) }
        if (bits.any { transitions(it) < MIN_TRANSITIONS }) return false
        if (bits.map { runVariety(it) }.average() < MIN_RUN_VARIETY) return false
        val agreement = listOf(0 to 1, 1 to 2, 0 to 2).map { (i, j) -> bestAgreement(bits[i], bits[j]) }.average()
        return agreement >= MIN_AGREEMENT
    }

    /** Brightness at each pixel step from [fromA] to [toA] across the bars, at [b] along them. */
    private fun readLine(
        luma: ByteArray,
        stride: Int,
        width: Int,
        height: Int,
        cx: Float,
        cy: Float,
        ax: Float,
        ay: Float,
        fromA: Float,
        toA: Float,
        b: Float,
    ): IntArray {
        val count = (toA - fromA).toInt().coerceAtLeast(0)
        return IntArray(count) { i ->
            val a = fromA + i
            val x = (cx + a * ax - b * ay).toInt().coerceIn(0, width - 1)
            val y = (cy + a * ay + b * ax).toInt().coerceIn(0, height - 1)
            luma[y * stride + x].toInt() and 0xFF
        }
    }

    private fun binarize(line: IntArray): BooleanArray {
        val mean = line.average()
        return BooleanArray(line.size) { line[it] < mean }
    }

    private fun transitions(bits: BooleanArray): Int = (1 until bits.size).count { bits[it] != bits[it - 1] }

    /** Standard deviation over mean of the run lengths, leaving out the two cut at the ends. */
    private fun runVariety(bits: BooleanArray): Double {
        val runs = mutableListOf<Int>()
        var length = 1
        for (i in 1 until bits.size) {
            if (bits[i] == bits[i - 1]) {
                length++
            } else {
                runs += length
                length = 1
            }
        }
        val inner = if (runs.size > 2) runs.subList(1, runs.size) else return 0.0
        val mean = inner.average()
        if (mean == 0.0) return 0.0
        val variance = inner.sumOf { (it - mean) * (it - mean) } / inner.size
        return sqrt(variance) / mean
    }

    /** The share of equal bits between two lines at the best shift within [MAX_SHIFT]. */
    private fun bestAgreement(first: BooleanArray, second: BooleanArray): Double {
        var best = 0.0
        for (shift in -MAX_SHIFT..MAX_SHIFT) {
            var same = 0
            var total = 0
            for (i in first.indices) {
                val j = i + shift
                if (j < 0 || j >= second.size) continue
                total++
                if (first[i] == second[j]) same++
            }
            if (total > 0) best = maxOf(best, same.toDouble() / total)
        }
        return best
    }

    /** The angle between two axes, from 0 to π/2. */
    private fun axisDifference(a: Float, b: Float): Float {
        val d = abs(a - b) % PI_F
        return min(d, PI_F - d)
    }

    private companion object {
        const val PI_F = 3.1415927f
        val LINE_POSITIONS = listOf(0.3f, 0.5f, 0.7f)
        const val MIN_LINE_PX = 16
        const val MIN_TRANSITIONS = 30
        const val MIN_RUN_VARIETY = 0.3
        const val MIN_AGREEMENT = 0.7
        const val MAX_SHIFT = 3
    }
}
