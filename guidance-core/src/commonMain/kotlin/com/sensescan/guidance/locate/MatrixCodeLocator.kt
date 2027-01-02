package com.sensescan.guidance.locate

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The kinds of 2D code [MatrixCodeLocator] tells apart; PDF417 is stacked rows, not a matrix. */
enum class MatrixCodeKind { QR_CODE, DATA_MATRIX, PDF417 }

/** One place in a frame that looks like a 2D code, read or not. */
data class LocatedMatrixCode(
    /** In the frame's own orientation, as fractions of its width and height. */
    val box: NormalizedRect,
    /**
     * The estimated number of modules along one side: snapped to a QR size (21, 25, … 177),
     * rounded to an even number along a DataMatrix's longer side, or across a PDF417's rows.
     */
    val modules: Int,
    val kind: MatrixCodeKind = MatrixCodeKind.QR_CODE,
)

/**
 * Finds QR codes, and DataMatrix and PDF417 codes through [DataMatrixFinder] and [Pdf417Finder],
 * that a decoder cannot read yet, so guidance can start before the read. [BarcodeLocator] looks for parallel bars and so
 * rejects 2D codes almost by construction; iOS ML Kit reports only codes it read, so without this
 * a QR code got no guidance on the iPhone until it was read.
 *
 * It looks for the three nested squares at a QR code's corners, as ZXing does, but on the
 * brightness itself instead of on black and white. Along each row, brightness rises and falls;
 * a turn counts once it has moved back by [minContrast]. Through a corner square the turns are
 * dark, light, dark, light, dark at the middles of its rings, spaced 1, 2, 2 and 1 modules apart.
 * The middles stay put when the code is out of focus, where black and white runs do not: a
 * blurred ring turns grey, too light for any threshold that keeps the dark centre dark.
 * A hit is checked again down its column, across its row, and along the diagonal, since any line
 * through the centre of nested squares crosses them at the same proportions. Hits on the same
 * square are merged, and three squares of a similar module size that form a right isosceles
 * triangle make one code.
 */
class MatrixCodeLocator(
    private val minContrast: Int = 24,
    private val maxResults: Int = 4,
) {
    init {
        require(minContrast >= 1) { "minContrast must be at least 1, was $minContrast" }
        require(maxResults >= 1) { "maxResults must be at least 1, was $maxResults" }
    }

    /**
     * The codes in a grey frame of [width] x [height] whose rows start every [rowStride] bytes,
     * largest first. Bytes are unsigned brightness, 0 black to 255 white.
     */
    fun locate(luma: ByteArray, width: Int, height: Int, rowStride: Int = width): List<LocatedMatrixCode> {
        require(width > 1 && height > 1) { "frame must be at least 2x2, was ${width}x$height" }
        require(rowStride >= width) { "rowStride must be at least width, was $rowStride < $width" }
        require(luma.size >= rowStride * (height - 1) + width) { "luma holds fewer bytes than the frame" }

        val image = Gray(luma, width, height, rowStride)
        val finders = findFinders(image)
        val qrCodes = codes(finders, width, height)
        val pdf417 = Pdf417Finder(minContrast).find(luma, width, height, rowStride)
        // A QR code's edges, finder rows and timing can pass for an L and a clock, as can a
        // PDF417's start bars; their finders are the stronger evidence, so a DataMatrix centred
        // inside either is dropped.
        val stronger = qrCodes + pdf417
        val dataMatrix = DataMatrixFinder(minContrast).find(luma, width, height, rowStride)
            .filter { found ->
                stronger.none { code ->
                    found.box.centerX in code.box.left..code.box.right && found.box.centerY in code.box.top..code.box.bottom
                }
            }
        return (stronger + dataMatrix)
            .sortedByDescending { it.box.width * it.box.height }
            .take(maxResults)
    }

    private class Gray(private val luma: ByteArray, val width: Int, val height: Int, private val stride: Int) {
        fun at(x: Int, y: Int) = luma[y * stride + x].toInt() and 0xFF

        fun inside(x: Int, y: Int) = x in 0 until width && y in 0 until height
    }

    /** A finder pattern's centre in pixels, its module size, and how many rows found it. */
    private class Finder(var x: Float, var y: Float, var module: Float, var hits: Int)

    /** Where a line crosses a finder: its centre along the line, and its module in steps. */
    private class Crossing(val center: Float, val module: Float)

    /** The finder patterns, from a row scan confirmed down, across and diagonally. */
    private fun findFinders(image: Gray): List<Finder> {
        val finders = mutableListOf<Finder>()
        val row = IntArray(image.width)
        for (y in 0 until image.height) {
            for (x in 0 until image.width) row[x] = image.at(x, y)
            val turns = brightnessTurns(row, image.width, minContrast)
            for (k in 0..turns.size - 5) {
                val crossing = crossingAt(turns, k) ?: continue
                confirm(image, crossing, y)?.let { merge(finders, it) }
            }
        }
        // Every row through a real finder's 3-module centre finds it; a chance match in print, a few.
        return finders.filter { it.hits >= max(MIN_HITS.toFloat(), it.module * MIN_HITS_PER_MODULE) }
    }

    /**
     * The finder crossed by the five turns from [k], dark, light, dark, light, dark: spaced 1, 2,
     * 2 and 1 modules apart, each within half its share.
     */
    private fun crossingAt(turns: List<Turn>, k: Int): Crossing? {
        if (!turns[k].dark) return null
        val outerStart = turns[k]
        val ringStart = turns[k + 1]
        val center = turns[k + 2]
        val ringEnd = turns[k + 3]
        val outerEnd = turns[k + 4]
        val module = (outerEnd.position - outerStart.position) / 6f
        if (module < MIN_MODULE_PX) return null
        val spans = floatArrayOf(
            ringStart.position - outerStart.position,
            center.position - ringStart.position,
            ringEnd.position - center.position,
            outerEnd.position - ringEnd.position,
        )
        for ((index, share) in SHARES.withIndex()) {
            if (abs(spans[index] - share * module) > TOLERANCE * share * module) return null
        }
        // An alignment pattern's turns are evenly spaced; a finder's centre is twice as wide.
        if (min(spans[1], spans[2]) < MIN_INNER_RATIO * max(spans[0], spans[3])) return null
        return Crossing(center.position, module)
    }

    /** The crossing of a line through ([x], [y]) along ([dx], [dy]) nearest that point. */
    private fun crossingThrough(image: Gray, x: Int, y: Int, dx: Int, dy: Int, reach: Int): Crossing? {
        if (!image.inside(x, y)) return null
        var back = 0
        while (back < reach && image.inside(x - (back + 1) * dx, y - (back + 1) * dy)) back++
        var ahead = 0
        while (ahead < reach && image.inside(x + (ahead + 1) * dx, y + (ahead + 1) * dy)) ahead++
        val count = back + ahead + 1
        val values = IntArray(count) { i -> image.at(x + (i - back) * dx, y + (i - back) * dy) }
        val turns = brightnessTurns(values, count, minContrast)
        var best: Crossing? = null
        for (k in 0..turns.size - 5) {
            val crossing = crossingAt(turns, k) ?: continue
            val offset = abs(crossing.center - back)
            if (offset > crossing.module) continue
            if (best == null || offset < abs(best.center - back)) best = crossing
        }
        return best?.let { Crossing(it.center - back, it.module) }
    }

    /** The finder a row crossing at ([crossing], [y]) belongs to, when the other lines agree. */
    private fun confirm(image: Gray, crossing: Crossing, y: Int): Finder? {
        val reach = (crossing.module * REACH_MODULES).toInt() + 2
        val x = crossing.center.roundToInt()
        val down = crossingThrough(image, x, y, 0, 1, reach) ?: return null
        if (abs(down.module - crossing.module) > MAX_MODULE_CHANGE * crossing.module) return null
        val centerY = y + down.center
        val across = crossingThrough(image, x, centerY.roundToInt(), 1, 0, reach) ?: return null
        val centerX = x + across.center
        val diagonal = crossingThrough(image, centerX.roundToInt(), centerY.roundToInt(), 1, 1, reach) ?: return null
        // A line through nested squares is longest across a corner; the shortest is nearest the true size.
        val module = minOf(across.module, down.module, diagonal.module * SQRT2)
        return Finder(centerX, centerY, module, 1)
    }

    /** Adds [found] to the finder it repeats, averaging their positions, or as a new one. */
    private fun merge(finders: MutableList<Finder>, found: Finder) {
        val same = finders.firstOrNull { known ->
            abs(known.x - found.x) <= known.module * 2f && abs(known.y - found.y) <= known.module * 2f &&
                max(known.module, found.module) <= 1.5f * min(known.module, found.module)
        }
        if (same == null) {
            finders += found
            return
        }
        val total = same.hits + 1f
        same.x = (same.x * same.hits + found.x) / total
        same.y = (same.y * same.hits + found.y) / total
        same.module = (same.module * same.hits + found.module) / total
        same.hits++
    }

    /** Triples of finders shaped like a QR code's corners, each finder used once, best first. */
    private fun codes(finders: List<Finder>, width: Int, height: Int): List<LocatedMatrixCode> {
        val candidates = finders.sortedByDescending { it.hits }.take(MAX_FINDERS)
        val triples = mutableListOf<Pair<Float, Triple<Int, Int, Int>>>()
        for (i in candidates.indices) {
            for (j in i + 1 until candidates.size) {
                for (k in j + 1 until candidates.size) {
                    val error = triangleError(candidates[i], candidates[j], candidates[k]) ?: continue
                    triples += error to Triple(i, j, k)
                }
            }
        }
        val used = BooleanArray(candidates.size)
        val result = mutableListOf<LocatedMatrixCode>()
        for ((_, triple) in triples.sortedBy { it.first }) {
            val (i, j, k) = triple
            if (used[i] || used[j] || used[k]) continue
            used[i] = true
            used[j] = true
            used[k] = true
            result += located(candidates[i], candidates[j], candidates[k], width, height)
        }
        return result
    }

    /** How far three finders are from a right isosceles triangle, or null when too far. */
    private fun triangleError(a: Finder, b: Finder, c: Finder): Float? {
        val modules = floatArrayOf(a.module, b.module, c.module)
        if (modules.max() > MAX_MODULE_RATIO * modules.min()) return null
        val sides = floatArrayOf(distance(b, c), distance(a, c), distance(a, b)).sorted()
        val (shortLeg, longLeg, hypotenuse) = sides
        if (shortLeg < MIN_LEG_RATIO * longLeg) return null
        val module = modules.average().toFloat()
        val legModules = longLeg / module
        if (legModules < MIN_LEG_MODULES || legModules > MAX_LEG_MODULES) return null
        val pythagoras = abs(hypotenuse * hypotenuse - shortLeg * shortLeg - longLeg * longLeg) / (hypotenuse * hypotenuse)
        if (pythagoras > MAX_PYTHAGORAS_ERROR) return null
        return pythagoras + (1f - shortLeg / longLeg)
    }

    /**
     * The code's box: the corner finder is the one opposite the hypotenuse, the code's centre is
     * the hypotenuse's middle, and each finder centre lies 3.5 modules in from its corner.
     */
    private fun located(a: Finder, b: Finder, c: Finder, width: Int, height: Int): LocatedMatrixCode {
        val corner = listOf(a, b, c).maxBy { finder ->
            val others = listOf(a, b, c).filter { it !== finder }
            distance(others[0], others[1])
        }
        val ends = listOf(a, b, c).filter { it !== corner }
        val centerX = (ends[0].x + ends[1].x) / 2f
        val centerY = (ends[0].y + ends[1].y) / 2f
        val module = (a.module + b.module + c.module) / 3f
        val leg = (distance(corner, ends[0]) + distance(corner, ends[1])) / 2f
        val legModules = leg / module
        val scale = (legModules + 7f) / legModules
        // The fourth corner mirrors the corner finder through the centre.
        val points = listOf(
            ends[0].x to ends[0].y,
            ends[1].x to ends[1].y,
            corner.x to corner.y,
            2f * centerX - corner.x to 2f * centerY - corner.y,
        ).map { (x, y) -> centerX + (x - centerX) * scale to centerY + (y - centerY) * scale }
        val box = NormalizedRect(
            left = (points.minOf { it.first } / width).coerceIn(0f, 1f),
            top = (points.minOf { it.second } / height).coerceIn(0f, 1f),
            right = (points.maxOf { it.first } / width).coerceIn(0f, 1f),
            bottom = (points.maxOf { it.second } / height).coerceIn(0f, 1f),
        )
        return LocatedMatrixCode(box, qrSize(legModules + 7f))
    }

    /** The nearest QR side length, 17 + 4 per version, from version 1 (21) to 40 (177). */
    private fun qrSize(modules: Float): Int {
        val version = ((modules - 17f) / 4f).roundToInt().coerceIn(1, 40)
        return 17 + 4 * version
    }

    private fun distance(a: Finder, b: Finder): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }

    private companion object {
        const val SQRT2 = 1.4142135f

        /** The spans between a finder's turns, in modules. */
        val SHARES = floatArrayOf(1f, 2f, 2f, 1f)
        const val TOLERANCE = 0.5f

        /** The inner spans are 2 modules and the outer 1; an alignment pattern's are all 1. */
        const val MIN_INNER_RATIO = 1.25f
        const val MIN_MODULE_PX = 1.2f

        /** How far a check line reaches on each side, in modules: past the 3.5 of a finder. */
        const val REACH_MODULES = 6f

        /** Across and down may differ this much when the code is seen at an angle. */
        const val MAX_MODULE_CHANGE = 0.4f

        /** Rows that must find a finder; a real one spans at least its 3-module centre. */
        const val MIN_HITS = 2
        const val MIN_HITS_PER_MODULE = 1f
        const val MAX_FINDERS = 12
        const val MAX_MODULE_RATIO = 1.5f

        /** Legs may differ this much when the code is seen at an angle. */
        const val MIN_LEG_RATIO = 0.75f

        /** Version 1 has 14 modules between finder centres; the shortest estimate is generous. */
        const val MIN_LEG_MODULES = 11f
        const val MAX_LEG_MODULES = 180f
        const val MAX_PYTHAGORAS_ERROR = 0.15f
    }
}
