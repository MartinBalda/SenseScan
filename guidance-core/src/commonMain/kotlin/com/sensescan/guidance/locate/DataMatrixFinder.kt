package com.sensescan.guidance.locate

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Finds DataMatrix codes for [MatrixCodeLocator].
 *
 * A DataMatrix has no nested squares. Its finder is its border: two adjacent sides are solid
 * dark lines, the L, and the other two alternate dark and light one module at a time, the clock.
 * The frame is split into [CELL] pixel cells; cells whose brightness changes strongly are
 * grouped into regions, as a code's modules make them. Each region's orientation comes from its
 * gradients, which in a grid of square modules point along two perpendicular axes. Lines parallel
 * to each side are then read near the region's edge: a side is solid when one line is almost all
 * dark, and a clock when one line alternates in runs of nearly equal length. Two adjacent solid
 * sides and two clocks make a code. The clock's runs give the module size, and the four lines give
 * the box.
 */
internal class DataMatrixFinder(private val minContrast: Int) {

    private class Gray(private val luma: ByteArray, val width: Int, val height: Int, private val stride: Int) {
        fun at(x: Int, y: Int) = luma[y * stride + x].toInt() and 0xFF

        /** Bilinear brightness at ([x], [y]), or -1 outside the frame. */
        fun sample(x: Float, y: Float): Int {
            if (x < 0f || y < 0f || x > width - 1f || y > height - 1f) return -1
            val left = min(floor(x).toInt(), width - 2)
            val top = min(floor(y).toInt(), height - 2)
            val fx = x - left
            val fy = y - top
            val upper = at(left, top) * (1f - fx) + at(left + 1, top) * fx
            val lower = at(left, top + 1) * (1f - fx) + at(left + 1, top + 1) * fx
            return (upper * (1f - fy) + lower * fy).roundToInt()
        }
    }

    /** What one side of a region looks like: where its line runs, and its module when a clock. */
    private class Side(val solid: Boolean, val clock: Boolean, val offset: Float, val module: Float)

    fun find(luma: ByteArray, width: Int, height: Int, stride: Int): List<LocatedMatrixCode> {
        val image = Gray(luma, width, height, stride)
        val columns = (width - 1) / CELL
        val rows = (height - 1) / CELL
        if (columns < 3 || rows < 3) return emptyList()
        val busy = busyCells(image, columns, rows)
        return regions(busy, columns, rows)
            .sortedByDescending { it.size }
            .take(MAX_REGIONS)
            .mapNotNull { region -> code(image, region, busy, columns) }
    }

    /** Cells whose brightness changes strongly, from forward differences. */
    private fun busyCells(image: Gray, columns: Int, rows: Int): BooleanArray {
        val busy = BooleanArray(columns * rows)
        val area = (CELL * CELL).toFloat()
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                var energy = 0L
                for (y in row * CELL until (row + 1) * CELL) {
                    for (x in column * CELL until (column + 1) * CELL) {
                        val here = image.at(x, y)
                        val gx = image.at(x + 1, y) - here
                        val gy = image.at(x, y + 1) - here
                        energy += gx * gx + gy * gy
                    }
                }
                busy[row * columns + column] = energy / area >= MIN_ENERGY
            }
        }
        return busy
    }

    /** Busy cells grouped with their direct neighbours. Small groups are dropped. */
    private fun regions(busy: BooleanArray, columns: Int, rows: Int): List<IntArray> {
        val seen = BooleanArray(busy.size)
        val result = mutableListOf<IntArray>()
        val queue = ArrayDeque<Int>()
        for (start in busy.indices) {
            if (!busy[start] || seen[start]) continue
            seen[start] = true
            queue.addLast(start)
            val members = mutableListOf<Int>()
            while (queue.isNotEmpty()) {
                val cell = queue.removeFirst()
                members += cell
                val cx = cell % columns
                val cy = cell / columns
                for (ny in max(cy - REACH, 0)..min(cy + REACH, rows - 1)) {
                    for (nx in max(cx - REACH, 0)..min(cx + REACH, columns - 1)) {
                        val next = ny * columns + nx
                        if (!busy[next] || seen[next]) continue
                        seen[next] = true
                        queue.addLast(next)
                    }
                }
            }
            if (members.size >= MIN_REGION_CELLS) result += members.toIntArray()
        }
        return result
    }

    private fun code(image: Gray, region: IntArray, busy: BooleanArray, columns: Int): LocatedMatrixCode? {
        // The axes: gradients of square modules point along θ and θ + 90°, so 4θ is shared.
        var sumCos = 0.0
        var sumSin = 0.0
        var centerX = 0f
        var centerY = 0f
        val levels = IntArray(256)
        for (cell in region) {
            val left = (cell % columns) * CELL
            val top = (cell / columns) * CELL
            centerX += left + CELL / 2f
            centerY += top + CELL / 2f
            // Every second pixel each way: enough for the levels and the axes, at a quarter of the cost.
            for (y in top until top + CELL step 2) {
                for (x in left until left + CELL step 2) {
                    levels[image.at(x, y)]++
                    // Differences 4 px apart summed over 5 lines, so a turned edge's pixel steps,
                    // each only across or down, average out to the edge's own direction.
                    var gxSum = 0
                    var gySum = 0
                    for (k in -2..2) {
                        gxSum += image.at((x + 2).coerceAtMost(image.width - 1), (y + k).coerceIn(0, image.height - 1)) -
                            image.at((x - 2).coerceAtLeast(0), (y + k).coerceIn(0, image.height - 1))
                        gySum += image.at((x + k).coerceIn(0, image.width - 1), (y + 2).coerceAtMost(image.height - 1)) -
                            image.at((x + k).coerceIn(0, image.width - 1), (y - 2).coerceAtLeast(0))
                    }
                    val gx = gxSum.toDouble()
                    val gy = gySum.toDouble()
                    val magnitude = gx * gx + gy * gy
                    if (magnitude == 0.0) continue
                    val a = gx * gx - gy * gy
                    val b = 2.0 * gx * gy
                    sumCos += (a * a - b * b) / magnitude
                    sumSin += 2.0 * a * b / magnitude
                }
            }
        }
        centerX /= region.size
        centerY /= region.size
        val dark = percentile(levels, 0.1f)
        val light = percentile(levels, 0.9f)
        if (light - dark < 2 * minContrast) return null
        val threshold = (dark + light) / 2

        val angle = (atan2(sumSin, sumCos) / 4.0).toFloat()
        val ux = cos(angle)
        val uy = sin(angle)
        // The region's extent along each axis, from its cells' corners.
        var u0 = Float.MAX_VALUE
        var u1 = -Float.MAX_VALUE
        var v0 = Float.MAX_VALUE
        var v1 = -Float.MAX_VALUE
        for (cell in region) {
            val left = (cell % columns) * CELL - centerX
            val top = (cell / columns) * CELL - centerY
            for (dy in 0..1) {
                for (dx in 0..1) {
                    val x = left + dx * CELL
                    val y = top + dy * CELL
                    val u = x * ux + y * uy
                    val v = -x * uy + y * ux
                    u0 = min(u0, u)
                    u1 = max(u1, u)
                    v0 = min(v0, v)
                    v1 = max(v1, v)
                }
            }
        }
        if (u1 - u0 > MAX_ASPECT * (v1 - v0) || v1 - v0 > MAX_ASPECT * (u1 - u0)) return null

        fun point(u: Float, v: Float) = floatArrayOf(centerX + u * ux - v * uy, centerY + u * uy + v * ux)

        // Each side: lines along it at offsets from just outside the region to well inside.
        fun side(edge: Float, inward: Float, alongFrom: Float, alongTo: Float, across: Float, alongU: Boolean): Side? {
            val span = alongTo - alongFrom
            val from = alongFrom + span * END_TRIM
            val count = (span * (1f - 2f * END_TRIM)).toInt()
            if (count < MIN_LINE_PX) return null
            // The cells overshoot the code by up to two cells; the outer module lies past that.
            // Never past the middle, where a rectangular code's opposite side begins.
            val depth = min(3f * CELL + span * SIDE_DEPTH, across / 2f)
            var solidRun = mutableListOf<Float>()
            var bestSolid: List<Float> = emptyList()
            var clock: Side? = null
            val bits = BooleanArray(count)
            var t = -CELL.toFloat()
            while (t <= depth) {
                val offset = edge + inward * t
                var outside = false
                for (i in 0 until count) {
                    val along = from + i
                    val p = if (alongU) point(along, offset) else point(offset, along)
                    val value = image.sample(p[0], p[1])
                    if (value < 0) {
                        outside = true
                        break
                    }
                    bits[i] = value < threshold
                }
                if (!outside) {
                    val darkShare = bits.count { it }.toFloat() / count
                    if (darkShare >= MIN_SOLID) {
                        solidRun.add(offset)
                    } else {
                        if (solidRun.size > bestSolid.size) bestSolid = solidRun
                        solidRun = mutableListOf()
                    }
                    if (clock == null) clockModule(bits, darkShare)?.let { clock = Side(false, true, offset, it) }
                }
                t += 1f
            }
            if (solidRun.size > bestSolid.size) bestSolid = solidRun
            if (bestSolid.isNotEmpty()) return Side(true, false, bestSolid[bestSolid.size / 2], 0f)
            return clock
        }

        val top = side(v0, 1f, u0, u1, v1 - v0, alongU = true) ?: return null
        val bottom = side(v1, -1f, u0, u1, v1 - v0, alongU = true) ?: return null
        val leftSide = side(u0, 1f, v0, v1, u1 - u0, alongU = false) ?: return null
        val rightSide = side(u1, -1f, v0, v1, u1 - u0, alongU = false) ?: return null
        val sides = listOf(top, rightSide, bottom, leftSide)
        // Two adjacent solid sides and the other two clocks.
        val pattern = sides.map { it.solid }
        val lShaped = (0 until 4).any { i -> pattern[i] && pattern[(i + 1) % 4] && !pattern[(i + 2) % 4] && !pattern[(i + 3) % 4] }
        if (!lShaped || sides.count { it.clock } != 2) return null

        val module = sides.filter { it.clock }.map { it.module }.average().toFloat()
        // The lines run through the outer modules' middles; the code's edges are half a module out.
        val left = leftSide.offset - module / 2f
        val right = rightSide.offset + module / 2f
        val upper = top.offset - module / 2f
        val lower = bottom.offset + module / 2f
        val corners = listOf(point(left, upper), point(right, upper), point(right, lower), point(left, lower))
        val box = NormalizedRect(
            left = (corners.minOf { it[0] } / image.width).coerceIn(0f, 1f),
            top = (corners.minOf { it[1] } / image.height).coerceIn(0f, 1f),
            right = (corners.maxOf { it[0] } / image.width).coerceIn(0f, 1f),
            bottom = (corners.maxOf { it[1] } / image.height).coerceIn(0f, 1f),
        )
        // Rectangular symbols, 8x18 to 16x48, report their longer side.
        val modules = (max(right - left, lower - upper) / module / 2f).roundToInt() * 2
        return LocatedMatrixCode(box, modules, MatrixCodeKind.DATA_MATRIX)
    }

    /**
     * The module of a clock line: dark and light runs of nearly equal length, at least
     * [MIN_CLOCK_RUNS] of them, the two cut at the ends left out. Null for anything else.
     */
    private fun clockModule(bits: BooleanArray, darkShare: Float): Float? {
        if (darkShare < MIN_CLOCK_DARK || darkShare > 1f - MIN_CLOCK_DARK) return null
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
        if (runs.size < MIN_CLOCK_RUNS + 1) return null
        val inner = runs.subList(1, runs.size)
        val mean = inner.average()
        val variance = inner.sumOf { (it - mean) * (it - mean) } / inner.size
        if (sqrt(variance) / mean > MAX_CLOCK_SPREAD) return null
        return mean.toFloat()
    }

    private fun percentile(levels: IntArray, fraction: Float): Int {
        val target = levels.sum() * fraction
        var seen = 0
        for (level in levels.indices) {
            seen += levels[level]
            if (seen >= target) return level
        }
        return 255
    }

    private companion object {
        const val CELL = 8

        /**
         * Busy cells join only their direct neighbours: a gap of one cell let a code merge with
         * the printed text beside it in a real photo.
         */
        const val REACH = 1
        const val MIN_ENERGY = 100

        /** 3x3 cells: a 10-module code at 2.4 px a module. */
        const val MIN_REGION_CELLS = 9
        const val MAX_REGIONS = 8

        /** ECC200's widest symbol, 8x32, is 4 times as long as tall. */
        const val MAX_ASPECT = 4.5f

        /** The share of each side left out at both ends, past the corners and the cells' overshoot. */
        const val END_TRIM = 0.15f
        const val MIN_LINE_PX = 12

        /** How far in the lines go beyond the cells' overshoot: one module of a 10-module code. */
        const val SIDE_DEPTH = 0.12f
        const val MIN_SOLID = 0.85f
        const val MIN_CLOCK_DARK = 0.3f
        const val MIN_CLOCK_RUNS = 5
        const val MAX_CLOCK_SPREAD = 0.35
    }
}
