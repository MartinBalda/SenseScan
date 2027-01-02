package com.sensescan.guidance.locate

import kotlin.math.abs

/**
 * A turn in brightness along a line of pixels: its position, its brightness, and whether dark.
 * Shared by the finders of [MatrixCodeLocator], which read patterns from the spacing of turns
 * rather than from black and white, so slightly blurred codes still give them.
 */
internal class Turn(val position: Float, val value: Int, val dark: Boolean)

/**
 * The turns of [values], alternating dark and light. A turn counts once the brightness has
 * moved back from it by [minContrast]; its position is the middle of the stretch within a
 * quarter of that of its extreme, so a flat ring gives its middle.
 */
internal fun brightnessTurns(values: IntArray, count: Int, minContrast: Int): List<Turn> {
    val result = ArrayList<Turn>()
    if (count < 3) return result
    var high = 0
    var low = 0
    var trend = 0
    var previous = 0
    for (i in 1 until count) {
        val value = values[i]
        when (trend) {
            0 -> {
                if (value > values[high]) high = i
                if (value < values[low]) low = i
                // The line's first stretch may be cut by the frame's edge, so it is not a turn.
                if (value - values[low] >= minContrast) {
                    trend = 1
                    high = i
                    previous = low
                } else if (values[high] - value >= minContrast) {
                    trend = -1
                    low = i
                    previous = high
                }
            }

            1 -> {
                if (value > values[high]) high = i
                if (values[high] - value >= minContrast) {
                    result += turn(values, high, previous, i, dark = false, minContrast = minContrast)
                    previous = high
                    trend = -1
                    low = i
                }
            }

            else -> {
                if (value < values[low]) low = i
                if (value - values[low] >= minContrast) {
                    result += turn(values, low, previous, i, dark = true, minContrast = minContrast)
                    previous = low
                    trend = 1
                    high = i
                }
            }
        }
    }
    return result
}

private fun turn(values: IntArray, at: Int, after: Int, before: Int, dark: Boolean, minContrast: Int): Turn {
    val extreme = values[at]
    val band = minContrast / 4
    var left = at
    while (left - 1 > after && abs(values[left - 1] - extreme) <= band) left--
    var right = at
    while (right + 1 < before && abs(values[right + 1] - extreme) <= band) right++
    return Turn((left + right) / 2f, extreme, dark)
}
