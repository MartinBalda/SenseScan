package com.sensescan.scanner

import java.nio.ByteBuffer

/**
 * Mean brightness, 0 to 255, of a camera frame's luma (Y) plane.
 *
 * Feeds the torch decision in low light. Two traps are handled here and pinned by tests:
 * Kotlin bytes are signed, so a bright pixel of 200 reads as -56 unless masked with
 * `0xFF`, which would make the brightest scene look darkest; and each row may end in
 * padding bytes beyond [width] (the row stride), which are not pixels.
 *
 * Only every [step]th pixel of every [step]th row is sampled: a mean over a 640x480 frame
 * needs nowhere near every pixel, and this runs on each analysed frame. Absolute reads
 * leave the buffer's position untouched for whoever reads the plane next.
 */
fun meanLuma(
    plane: ByteBuffer,
    width: Int,
    height: Int,
    rowStride: Int,
    step: Int = 8,
): Int {
    require(width > 0 && height > 0) { "width and height must be positive, were ${width}x$height" }
    require(rowStride >= width) { "rowStride ($rowStride) must be at least width ($width)" }
    require(step > 0) { "step must be positive, was $step" }

    var sum = 0L
    var count = 0L
    for (row in 0 until height step step) {
        val rowStart = row * rowStride
        for (column in 0 until width step step) {
            sum += plane.get(rowStart + column).toInt() and 0xFF
            count++
        }
    }
    return (sum / count).toInt()
}
