package com.sensescan.scanner

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.sensescan.guidance.geometry.ImageRect
import com.sensescan.guidance.geometry.mapUprightBoxToRawBuffer
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * M6: the live ZXing crop caps its larger side at 800 px by subsampling. At the 1280-class analysis
 * resolution a dense QR (a vCard) held close can still exceed that cap, so this checks that the
 * subsampled crop still decodes, i.e. that the cap does not destroy a dense code.
 */
class DenseQrLiveCropTest {

    private val vcard = buildString {
        append("BEGIN:VCARD\nVERSION:3.0\nN:Diaz Cortez;Martin;;;\nFN:Martin Diaz Cortez\n")
        append("ORG:Closed Test Association\nTITLE:Accessibility tester\n")
        append("TEL;TYPE=CELL:+541122334455\nTEL;TYPE=WORK:+541155667788\n")
        append("EMAIL;TYPE=INTERNET:martin.diaz@example.test\n")
        append("ADR;TYPE=WORK:;;Avenida de Mayo 1370;Buenos Aires;CABA;C1085;Argentina\n")
        append("URL:https://example.test/people/martin-diaz-cortez\nNOTE:Prefers voice calls in the morning\nEND:VCARD")
    }

    /** A frame of [frameWidth] x [frameHeight] with a QR of about [targetSide] px drawn at its centre. */
    private fun frameWithQr(frameWidth: Int, frameHeight: Int, targetSide: Int): Pair<ByteArray, ImageRect> {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to 4,
        )
        val matrix = QRCodeWriter().encode(vcard, BarcodeFormat.QR_CODE, targetSide, targetSide, hints)
        val frame = ByteArray(frameWidth * frameHeight) { 0xFF.toByte() }
        val left = (frameWidth - matrix.width) / 2
        val top = (frameHeight - matrix.height) / 2
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) frame[(top + y) * frameWidth + left + x] = 0
            }
        }
        return frame to ImageRect(left, top, left + matrix.width, top + matrix.height)
    }

    private fun decodeThroughLiveCrop(side: Int): Pair<Int, List<String>> {
        val (frame, box) = frameWithQr(1280, 960, side)
        val rawBox = mapUprightBoxToRawBuffer(box, 1280, 960, 0)
        val factor = computeLiveZxingCrop(rawBox, 1280, 960)!!.downsampleFactor
        val (w, h, luminance) = prepareLiveZxingCrop(box, 1280, 960, 0, ByteBuffer.wrap(frame), 1280)!!
        return factor to decodeWithZxingLuminance(w, h, luminance).map { it.rawValue }
    }

    @Test
    fun `a dense QR filling the frame is still read after the crop is subsampled`() {
        val (factor, reads) = decodeThroughLiveCrop(side = 700)

        assertTrue(factor >= 2, "the crop should exceed the cap and be subsampled; factor was $factor")
        assertEquals(listOf(vcard), reads)
    }

    @Test
    fun `a dense QR of moderate size is read without subsampling`() {
        val (factor, reads) = decodeThroughLiveCrop(side = 500)

        assertEquals(1, factor)
        assertEquals(listOf(vcard), reads)
    }
}
