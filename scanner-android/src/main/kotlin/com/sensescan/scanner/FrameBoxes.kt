package com.sensescan.scanner

import com.sensescan.guidance.geometry.ImageRect

/**
 * One box ML Kit reported in a live frame, in raw image pixels: its format (`Barcode.FORMAT_*`,
 * `FORMAT_UNKNOWN` for a code only seen) and whether it was read ([isDecoded]).
 */
internal data class FrameBox(val box: ImageRect, val format: Int, val read: Boolean) {
    val width: Int get() = box.right - box.left
    val height: Int get() = box.bottom - box.top
    val area: Long get() = width.toLong() * height
}

/**
 * What a diagnostics log says about every box of one live frame, not just the target: how many
 * there are, how many are unread, and the size and format of the largest unread one. This shows
 * whether a license's PDF417 is in view while its one-dimensional code is read. Never a value.
 */
internal fun frameBoxesDiagnostic(boxes: List<FrameBox>): String {
    val unread = boxes.filterNot { it.read }
    val largest = unread.maxByOrNull { it.area } ?: return "boxes=${boxes.size} unread=0"
    return "boxes=${boxes.size} unread=${unread.size} largestUnread=${largest.width}x${largest.height} ${barcodeFormatNameFor(largest.format)}"
}
