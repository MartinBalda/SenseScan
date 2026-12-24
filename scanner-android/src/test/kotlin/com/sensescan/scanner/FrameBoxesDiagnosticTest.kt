package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.geometry.ImageRect
import kotlin.test.Test
import kotlin.test.assertEquals

/** [frameBoxesDiagnostic]: what one live frame holds besides the target, for the diagnostics log. */
class FrameBoxesDiagnosticTest {

    private fun box(left: Int, top: Int, right: Int, bottom: Int, format: Int, read: Boolean) =
        FrameBox(ImageRect(left, top, right, bottom), format, read)

    @Test
    fun `a read code and a larger unread box are counted, with the unread box's size and format`() {
        val line = frameBoxesDiagnostic(
            listOf(
                box(100, 100, 400, 160, Barcode.FORMAT_CODE_39, read = true),
                box(80, 200, 900, 520, Barcode.FORMAT_UNKNOWN, read = false),
            ),
        )

        assertEquals("boxes=2 unread=1 largestUnread=820x320 UNKNOWN", line)
    }

    @Test
    fun `the largest unread box is the one with the largest area`() {
        val line = frameBoxesDiagnostic(
            listOf(
                box(0, 0, 100, 100, Barcode.FORMAT_UNKNOWN, read = false),
                box(0, 0, 300, 200, Barcode.FORMAT_PDF417, read = false),
            ),
        )

        assertEquals("boxes=2 unread=2 largestUnread=300x200 PDF417", line)
    }

    @Test
    fun `a frame with every box read has no largest unread box`() {
        assertEquals("boxes=1 unread=0", frameBoxesDiagnostic(listOf(box(0, 0, 10, 10, Barcode.FORMAT_QR_CODE, read = true))))
    }
}
