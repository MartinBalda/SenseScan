package com.sensescan.scanner

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter

/** Synthetic 1D codes as ARGB pixels (with their quiet zone) for the thin-barcode tests; never real invoice data. */
internal object LinearCodeFixtures {

    class Image(val width: Int, val height: Int, val pixels: IntArray) {
        fun rotated90(): Image {
            val out = IntArray(pixels.size)
            for (y in 0 until height) for (x in 0 until width) out[x * height + (height - 1 - y)] = pixels[y * width + x]
            return Image(height, width, out)
        }
    }

    /** [text] as [format], each module [scale] px wide, bars [barHeight] px tall. */
    fun code(format: BarcodeFormat, text: String, scale: Int = 3, barHeight: Int = 120): Image {
        val matrix = MultiFormatWriter().encode(text, format, 0, 1)
        val width = matrix.width * scale
        val pixels = IntArray(width * barHeight) { index ->
            if (matrix.get((index % width) / scale, 0)) BLACK else WHITE
        }
        return Image(width, barHeight, pixels)
    }

    /** [parts] left to right on a white canvas, [gap] px apart and [pad] px from every edge. */
    fun sideBySide(parts: List<Image>, gap: Int = 60, pad: Int = 40): Image {
        val width = parts.sumOf { it.width } + gap * (parts.size - 1) + 2 * pad
        val height = parts.maxOf { it.height } + 2 * pad
        val pixels = IntArray(width * height) { WHITE }
        var left = pad
        parts.forEach { part ->
            for (y in 0 until part.height) for (x in 0 until part.width) pixels[(pad + y) * width + left + x] = part.pixels[y * part.width + x]
            left += part.width + gap
        }
        return Image(width, height, pixels)
    }

    /** [part] on a white canvas of [width] x [height], its top left corner at ([left], [top]). */
    fun placed(part: Image, width: Int, height: Int, left: Int, top: Int): Image {
        val pixels = IntArray(width * height) { WHITE }
        for (y in 0 until part.height) for (x in 0 until part.width) pixels[(top + y) * width + left + x] = part.pixels[y * part.width + x]
        return Image(width, height, pixels)
    }

    const val ITF_14 = "12345678901231"
    const val ITF_50 = "01234567890123456789012345678901234567890123456789"

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
}
