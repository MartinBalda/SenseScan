package com.sensescan.guidance.locate

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds PDF417 codes for [MatrixCodeLocator].
 *
 * Every row of a PDF417 begins with the same start pattern, bars and spaces of 8 1 1 1 1 1 1 3
 * modules, and ends with the same stop pattern, 7 1 1 3 1 1 1 2 1. Stacked, they make two bands
 * of long bars at the code's two ends. Each row and each column of the frame is read as turns in
 * brightness, both ways, and the turns spaced like either pattern are kept. Turning a code only
 * stretches every width on a line by the same factor, so the spacing still matches up to about
 * 45 degrees; rows cover codes lying down, columns codes standing up, and reading backwards
 * covers codes upside down. Hits on neighbouring lines join into a band, and a start band with a
 * stop band of the same module, across from it and on the right side, make a code.
 */
internal class Pdf417Finder(private val minContrast: Int) {

    /** A start or stop pattern on one line: the code's outer edge along the line, and its module. */
    private class Hit(val line: Int, val edge: Float, val module: Float)

    /** Hits on neighbouring lines that line up: one end of a code. */
    private class Band(val hits: MutableList<Hit>) {
        val module get() = hits.sumOf { it.module.toDouble() }.toFloat() / hits.size
        val first get() = hits.first()
        val last get() = hits.last()
        val middleLine get() = (first.line + last.line) / 2f
        val middleEdge get() = (first.edge + last.edge) / 2f

        /** How far the edge moves along the line for each line down the band. */
        val slope get() = if (last.line == first.line) 0f else (last.edge - first.edge) / (last.line - first.line)
    }

    private class Found(val code: LocatedMatrixCode, val lines: Int)

    fun find(luma: ByteArray, width: Int, height: Int, stride: Int): List<LocatedMatrixCode> {
        fun at(x: Int, y: Int) = luma[y * stride + x].toInt() and 0xFF
        val found = mutableListOf<Found>()
        found += scan(height, width, width, height, across = true) { line, i -> at(i, line) }
        found += scan(width, height, width, height, across = false) { line, i -> at(line, i) }
        // A code near 45 degrees can be found both across and down; the one on more lines stays.
        val kept = mutableListOf<Found>()
        for (candidate in found.sortedByDescending { it.lines }) {
            val box = candidate.code.box
            if (kept.none { box.centerX in it.code.box.left..it.code.box.right && box.centerY in it.code.box.top..it.code.box.bottom }) {
                kept += candidate
            }
        }
        return kept.map { it.code }
    }

    /**
     * The codes on [lines] lines of [length] pixels, read through [value]: rows when [across],
     * columns otherwise.
     */
    private fun scan(
        lines: Int,
        length: Int,
        width: Int,
        height: Int,
        across: Boolean,
        value: (Int, Int) -> Int,
    ): List<Found> {
        val values = IntArray(length)
        // Starts and stops read forwards, then backwards; each direction pairs its own.
        val starts = List(2) { mutableListOf<Hit>() }
        val stops = List(2) { mutableListOf<Hit>() }
        // Every second line: the shortest code, 3 rows of 3 modules at 1.4 px, still spans 6.
        for (line in 0 until lines step LINE_STEP) {
            for (i in 0 until length) values[i] = value(line, i)
            val forwards = brightnessTurns(values, length, minContrast)
            // Read backwards, the same turns come in reverse order, mirrored.
            val backwards = forwards.asReversed().map { Turn(length - 1 - it.position, it.value, it.dark) }
            for ((direction, turns) in listOf(forwards, backwards).withIndex()) {
                for (k in turns.indices) {
                    if (!turns[k].dark) continue

                    fun original(position: Float) = if (direction == 0) position else length - 1 - position
                    start(turns, k)?.let { module ->
                        starts[direction] += Hit(line, original(turns[k].position - START_TO_EDGE * module), module)
                    }
                    stop(turns, k)?.let { module ->
                        stops[direction] += Hit(line, original(turns[k].position + STOP_TO_EDGE * module), module)
                    }
                }
            }
        }
        val result = mutableListOf<Found>()
        for (direction in 0..1) {
            val startBands = bands(starts[direction])
            val stopBands = bands(stops[direction])
            // A start also fits the stop of the next code beside it, and a column of
            // stop-like data codewords inside its own code. A pair that holds a whole other
            // code between its ends, a stop then a start, spans two codes and is dropped; of the
            // rest the widest pairs go first, and each band joins one code.
            val pairs = startBands.flatMap { start ->
                stopBands.mapNotNull { stop -> code(start, stop, forward = direction == 0, across, width, height)?.let { Triple(start, stop, it) } }
            }.filter { (start, stop) -> !spansAnotherCode(start, stop, startBands, stopBands) }
            val used = mutableSetOf<Band>()
            for ((start, stop, found) in pairs.sortedByDescending { it.third.code.modules }) {
                if (start in used || stop in used) continue
                used += start
                used += stop
                result += found
            }
        }
        return result
    }

    /**
     * Whether some other stop band and, after it, some other start band lie between [start] and
     * [stop]: across from both, between their ends, and within the bars' length of the line that
     * joins them.
     */
    private fun spansAnotherCode(start: Band, stop: Band, startBands: List<Band>, stopBands: List<Band>): Boolean {
        val alongLine = stop.middleEdge - start.middleEdge
        val downLines = stop.middleLine - start.middleLine
        val length = alongLine * alongLine + downLines * downLines
        val reach = (start.last.line - start.first.line) / 2f + 1f

        // Where a band lies from start (0) to stop (1), or null when off the line between them.
        fun between(band: Band): Float? {
            val dx = band.middleEdge - start.middleEdge
            val dy = band.middleLine - start.middleLine
            val t = (dx * alongLine + dy * downLines) / length
            val off = abs(dx * downLines - dy * alongLine) / sqrt(length)
            return if (t > 0f && t < 1f && off <= reach) t else null
        }
        val otherStops = stopBands.filter { it !== stop }.mapNotNull { between(it) }
        val otherStarts = startBands.filter { it !== start }.mapNotNull { between(it) }
        return otherStops.any { stopAt -> otherStarts.any { startAt -> startAt > stopAt } }
    }

    /** The module of a start pattern whose wide bar is turn [k], or null. */
    private fun start(turns: List<Turn>, k: Int): Float? = pattern(turns, k, START_GAPS)

    /** The module of a stop pattern whose wide bar is turn [k], or null. */
    private fun stop(turns: List<Turn>, k: Int): Float? = pattern(turns, k, STOP_GAPS)

    /**
     * The module of the pattern whose turns from [k] are spaced [gaps] modules apart, each within
     * [TOLERANCE] of a module, or of half the gap when wider than 2.
     */
    private fun pattern(turns: List<Turn>, k: Int, gaps: FloatArray): Float? {
        if (k + gaps.size >= turns.size) return null
        val span = turns[k + gaps.size].position - turns[k + 1].position
        val module = span / (gaps.sum() - gaps[0])
        if (module < MIN_MODULE_PX) return null
        for ((index, gap) in gaps.withIndex()) {
            val measured = turns[k + index + 1].position - turns[k + index].position
            if (abs(measured - gap * module) > TOLERANCE * module * max(1f, gap / 2f) + POSITION_SLACK_PX) return null
        }
        return module
    }

    /** Hits joined line by line when their edges and modules agree. Short bands are dropped. */
    private fun bands(hits: List<Hit>): List<Band> {
        val bands = mutableListOf<Band>()
        for (hit in hits.sortedBy { it.line }) {
            val band = bands.firstOrNull { band ->
                val last = band.last
                hit.line - last.line in 1..MAX_LINE_GAP &&
                    abs(hit.edge - last.edge) <= EDGE_DRIFT_MODULES * last.module &&
                    max(hit.module, last.module) <= MAX_MODULE_RATIO * min(hit.module, last.module)
            }
            if (band == null) bands += Band(mutableListOf(hit)) else band.hits += hit
        }
        return bands.filter { it.hits.size >= MIN_LINES }
    }

    /**
     * The code a [start] band and a [stop] band make, when they share a module, lie across from
     * each other square to their bars, with the stop after the start in reading order, and are
     * as long as each other.
     */
    private fun code(start: Band, stop: Band, forward: Boolean, across: Boolean, width: Int, height: Int): Found? {
        if (max(start.module, stop.module) > MAX_MODULE_RATIO * min(start.module, stop.module)) return null
        val startLines = start.last.line - start.first.line
        val stopLines = stop.last.line - stop.first.line
        if (min(startLines, stopLines) < MIN_LENGTH_RATIO * max(startLines, stopLines)) return null
        // In line units: the bars run along (slope, 1); the code's width runs from start to stop.
        val alongLine = stop.middleEdge - start.middleEdge
        val downLines = stop.middleLine - start.middleLine
        if ((alongLine > 0) != forward) return null
        val slope = (start.slope + stop.slope) / 2f
        val separation = sqrt(alongLine * alongLine + downLines * downLines)
        val bar = sqrt(slope * slope + 1f)
        if (abs(alongLine * slope + downLines) > MAX_SKEW * separation * bar) return null
        // A line crossing bars that lean by the slope sees every width stretched by its length.
        val module = (start.module + stop.module) / 2f / bar
        val modules = (separation / module).roundToInt()
        if (modules !in MIN_MODULES..MAX_MODULES) return null

        // On a turned code, lines near a corner leave the code before crossing a whole pattern,
        // 17 or 18 modules wide, so a band stops short of its corner by that width times the slope.
        val ends = listOf(start to START_WIDTH, stop to STOP_WIDTH).flatMap { (band, patternWidth) ->
            val short = patternWidth * band.module * abs(slope)
            listOf(
                floatArrayOf(band.first.edge - short * slope, band.first.line - short),
                floatArrayOf(band.last.edge + short * slope, band.last.line + short),
            )
        }
        val corners = ends.map { (edge, line) -> if (across) floatArrayOf(edge, line) else floatArrayOf(line, edge) }
        val box = NormalizedRect(
            left = (corners.minOf { it[0] } / width).coerceIn(0f, 1f),
            top = (corners.minOf { it[1] } / height).coerceIn(0f, 1f),
            right = (corners.maxOf { it[0] } / width).coerceIn(0f, 1f),
            bottom = (corners.maxOf { it[1] } / height).coerceIn(0f, 1f),
        )
        return Found(LocatedMatrixCode(box, modules, MatrixCodeKind.PDF417), start.hits.size + stop.hits.size)
    }

    private companion object {
        /** Spacing in modules of the start pattern's turns, 8 1 1 1 1 1 1 3 wide: (8 + 1) / 2 … */
        val START_GAPS = floatArrayOf(4.5f, 1f, 1f, 1f, 1f, 1f, 2f)

        /** Spacing of the stop pattern's turns, 7 1 1 3 1 1 1 2 1 wide. */
        val STOP_GAPS = floatArrayOf(4f, 1f, 2f, 2f, 1f, 1f, 1.5f, 1.5f)

        /** From the start's wide bar centre back to the code's edge: half of 8 modules. */
        const val START_TO_EDGE = 4f

        /** From the stop's wide bar centre on to the code's edge: 18 modules less half of 7. */
        const val STOP_TO_EDGE = 14.5f
        const val START_WIDTH = 17f
        const val STOP_WIDTH = 18f
        const val TOLERANCE = 0.4f

        /** Turns sit on whole or half pixels, so a measured gap may be off by up to 3/4 px. */
        const val POSITION_SLACK_PX = 0.75f
        const val LINE_STEP = 2
        const val MIN_MODULE_PX = 1.2f
        const val MAX_LINE_GAP = 3 * LINE_STEP
        const val EDGE_DRIFT_MODULES = 2f
        const val MAX_MODULE_RATIO = 1.5f

        /** Lines a band must span: 10 px, the shortest code's height at 1.2 px a module. */
        const val MIN_LINES = 5
        const val MIN_LENGTH_RATIO = 0.6f

        /** How far from square to its bars the line from start to stop may lean, as a cosine. */
        const val MAX_SKEW = 0.2f

        /** One data codeword: 69 + 17 modules; 30 codewords: 579. */
        const val MIN_MODULES = 80
        const val MAX_MODULES = 600
    }
}
