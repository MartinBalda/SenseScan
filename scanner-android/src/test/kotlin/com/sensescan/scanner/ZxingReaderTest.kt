package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.geometry.ImageRect
import com.sensescan.guidance.geometry.normalizeDetection
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * [decodeWithZxing] end to end: a real code, encoded with ZXing's own writer into a
 * [BitMatrix] and rendered to the ARGB pixel array [ImageCodeReader] would hand it, must
 * decode back to the right [DecodedBarcode]. Encoded once with [EncodeHintType.MARGIN] at
 * its default (a normal quiet zone) and once at zero, since the tester's three real
 * unreadable images had no quiet zone at all -- the reason this
 * reader exists is to read exactly those.
 */
class ZxingReaderTest {

    @Test
    fun `a multi-segment UTF-8 vCard with accents decodes to a contact, quiet zone or none`() {
        val vcard = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Martín Ñandú\r\nEND:VCARD\r\n"

        listOf(DEFAULT_MARGIN, 0).forEach { margin ->
            val (width, height, pixels) = encodeQr(vcard, margin)
            val reads = decodeWithZxing(width, height, pixels)

            assertEquals(1, reads.size, "margin=$margin")
            assertEquals(vcard, reads.single().rawValue, "margin=$margin")
            assertEquals(Barcode.FORMAT_QR_CODE, reads.single().format, "margin=$margin")
            assertEquals(ScannedContent.Contact("Martín Ñandú"), reads.single().content, "margin=$margin")
        }
    }

    @Test
    fun `a MeCard with no quiet zone still decodes`() {
        val mecard = "MECARD:N:Ñandú,Martín;;"
        val (width, height, pixels) = encodeQr(mecard, margin = 0)

        val reads = decodeWithZxing(width, height, pixels)

        assertEquals(1, reads.size)
        assertEquals(ScannedContent.Contact("Martín Ñandú"), reads.single().content)
    }

    @Test
    fun `a URL decodes to a web link with its real host`() {
        val url = "https://mercadopago.com.ar/pay/123"
        val (width, height, pixels) = encodeQr(url, DEFAULT_MARGIN)

        val reads = decodeWithZxing(width, height, pixels)

        assertEquals(1, reads.size)
        assertEquals(
            ScannedContent.WebLink(host = "mercadopago.com.ar", secure = true, url = url, registrableDomain = "mercadopago.com.ar"),
            reads.single().content,
        )
    }

    @Test
    fun `a WIFI code decodes to a network name and whether it has a password`() {
        val (width, height, pixels) = encodeQr("WIFI:T:WPA;S:CasaMartin;P:s3cr3tPass;;", DEFAULT_MARGIN)

        val reads = decodeWithZxing(width, height, pixels)

        assertEquals(1, reads.size)
        assertEquals(
            ScannedContent.Wifi(ssid = "CasaMartin", security = ScannedContent.WifiSecurity.WPA, hasPassword = true),
            reads.single().content,
        )
    }

    @Test
    fun `an EAN-13 decodes to a product number`() {
        val (width, height, pixels) = encodeEan13("4006381333931")

        val reads = decodeWithZxing(width, height, pixels)

        assertEquals(1, reads.size)
        assertEquals("4006381333931", reads.single().rawValue)
        assertEquals(Barcode.FORMAT_EAN_13, reads.single().format)
    }

    @Test
    fun `a blank image yields nothing, never throws`() {
        val blank = IntArray(200 * 200) { WHITE }

        val reads = decodeWithZxing(200, 200, blank)

        assertTrue(reads.isEmpty())
    }

    // ---------------------------------------------------------------------
    // DecodeWithZxingLuminance, the live-camera-path counterpart that
    // reads a Y-plane crop directly instead of an ARGB still image.
    // ---------------------------------------------------------------------

    @Test
    fun `decodeWithZxingLuminance decodes a QR from raw Y-plane luminance bytes`() {
        val text = "https://example.test/live"
        val (width, height, luminance) = encodeQrLuminance(text, DEFAULT_MARGIN)

        val reads = decodeWithZxingLuminance(width, height, luminance)

        assertEquals(1, reads.size)
        assertEquals(text, reads.single().rawValue)
        assertEquals(Barcode.FORMAT_QR_CODE, reads.single().format)
    }

    @Test
    fun `decodeWithZxingLuminance never throws on a blank crop`() {
        val blank = ByteArray(200 * 200) { WHITE_LUMA }

        val reads = decodeWithZxingLuminance(200, 200, blank)

        assertTrue(reads.isEmpty())
    }

    /**
     * The full live pipeline in one test: a real QR is encoded, embedded at an offset
     * inside a larger, row-padded synthetic "camera frame" (white outside the code,
     * exactly like open air around a held-up code), [computeLiveZxingCrop] finds its
     * quiet-zone crop, [copyYPlaneCrop] pulls the bytes out honouring the frame's
     * padding, and [decodeWithZxingLuminance] recovers the original text -- proving the
     * three pure pieces compose correctly, not just in isolation.
     */
    @Test
    fun `a QR embedded in a padded camera frame decodes end to end through the crop pipeline`() {
        val text = "https://example.test/live-fallback"
        val (qrWidth, qrHeight, qrLuma) = encodeQrLuminance(text, DEFAULT_MARGIN)

        val offsetX = 40
        val offsetY = 25
        val frameWidth = qrWidth + 100
        val frameHeight = qrHeight + 80
        val rowStride = frameWidth + 16 // extra bytes per row, like a real camera buffer
        val frame = ByteBuffer.wrap(
            ByteArray(rowStride * frameHeight) { index ->
                val row = index / rowStride
                val col = index % rowStride
                val qrX = col - offsetX
                val qrY = row - offsetY
                if (qrX in 0 until qrWidth && qrY in 0 until qrHeight) {
                    qrLuma[qrY * qrWidth + qrX]
                } else {
                    WHITE_LUMA
                }
            },
        )

        val box = ImageRect(left = offsetX, top = offsetY, right = offsetX + qrWidth, bottom = offsetY + qrHeight)
        val crop = computeLiveZxingCrop(box, planeWidth = frameWidth, planeHeight = frameHeight)
        assertNotNull(crop)

        val (cropWidth, cropHeight, luminance) = copyYPlaneCrop(
            frame,
            sourceRowStride = rowStride,
            crop = crop.rect,
            downsampleFactor = crop.downsampleFactor,
        )

        val reads = decodeWithZxingLuminance(cropWidth, cropHeight, luminance)

        assertEquals(1, reads.size)
        assertEquals(text, reads.single().rawValue)
    }

    // ---------------------------------------------------------------------
    // Generalised to all four supported rotations: rotation 270 -- and the mapUprightBoxToRawBuffer/rotateLuminance
    // pairing -- were untested). PlanarYUVLuminanceSource.isRotateSupported() is false in
    // ZXing 3.5.3, so ZXing's own TRY_HARDER 90-degree retry never runs on a live crop;
    // without rotateLuminance correcting the crop first, a 1D reader scanning rows never
    // finds a barcode that appears sideways in the raw, unrotated buffer.
    //
    // Unlike the earlier version of this test, the crop is driven through
    // prepareLiveZxingCrop -- the same pure function CodeScanner.attemptLiveZxing calls --
    // starting from an *upright* box and letting mapUprightBoxToRawBuffer do the un-
    // rotation, instead of handing computeLiveZxingCrop a hand-computed raw box directly.
    // That is the actual glue The review flagged as untested: a bug in how the two
    // functions' rotation conventions pair up would previously have passed unnoticed.
    // ---------------------------------------------------------------------

    @Test
    fun `an EAN-13 held upright decodes end to end at rotation 0`() =
        assertOneDDecodesThroughRotatedPipeline(0, BarcodeFormat.EAN_13, "4006381333931")

    @Test
    fun `an EAN-13 held upright decodes end to end at rotation 90`() =
        assertOneDDecodesThroughRotatedPipeline(90, BarcodeFormat.EAN_13, "4006381333931")

    @Test
    fun `an EAN-13 held upright decodes end to end at rotation 180`() =
        assertOneDDecodesThroughRotatedPipeline(180, BarcodeFormat.EAN_13, "4006381333931")

    @Test
    fun `an EAN-13 held upright decodes end to end at rotation 270`() =
        assertOneDDecodesThroughRotatedPipeline(270, BarcodeFormat.EAN_13, "4006381333931")

    @Test
    fun `a Code 128 held upright decodes end to end at rotation 90`() =
        assertOneDDecodesThroughRotatedPipeline(90, BarcodeFormat.CODE_128, "SENSESCAN-T8")

    @Test
    fun `a Code 128 held upright decodes end to end at rotation 270`() =
        assertOneDDecodesThroughRotatedPipeline(270, BarcodeFormat.CODE_128, "SENSESCAN-T8")

    /**
     * Builds [text] as [format], simulates a raw sensor buffer at [rotationDegrees] by
     * rotating the encoder's own upright bitmap counter-clockwise by that many degrees
     * (the inverse of what [rotateLuminance] does, hand-derived from its own per-pixel
     * formulas -- written directly here, not by calling [rotateLuminance], so this test
     * cannot validate the fix against itself), embeds it at a known offset in a padded
     * synthetic raw camera frame, computes the matching *upright* box independently with
     * [normalizeDetection] (mirroring `MapUprightBoxToRawBufferTest`'s own independent
     * forward oracle in `:guidance-core`, not [mapUprightBoxToRawBuffer] itself), and runs
     * the real [prepareLiveZxingCrop] -> decode pipeline. A wrong pairing between
     * [mapUprightBoxToRawBuffer]'s rotation convention and [rotateLuminance]'s own leaves
     * the code sideways or mirrored in the crop and this fails to decode.
     */
    private fun assertOneDDecodesThroughRotatedPipeline(rotationDegrees: Int, format: BarcodeFormat, text: String) {
        val (uprightCodeWidth, uprightCodeHeight, uprightCodeLuma) = encodeLuminance(format, text, width = 300, height = 150)
        val (rawCodeWidth, rawCodeHeight, rawCodeLuma) =
            rawFromUpright(uprightCodeLuma, uprightCodeWidth, uprightCodeHeight, rotationDegrees)

        val rawOffsetX = 20
        val rawOffsetY = 15
        val rawFrameWidth = rawCodeWidth + 60
        val rawFrameHeight = rawCodeHeight + 50
        val rowStride = rawFrameWidth + 24 // extra bytes per row, like a real camera buffer
        val frame = ByteBuffer.wrap(
            ByteArray(rowStride * rawFrameHeight) { index ->
                val row = index / rowStride
                val col = index % rowStride
                val x = col - rawOffsetX
                val y = row - rawOffsetY
                if (x in 0 until rawCodeWidth && y in 0 until rawCodeHeight) rawCodeLuma[y * rawCodeWidth + x] else WHITE_LUMA
            },
        )

        val rawBox = ImageRect(left = rawOffsetX, top = rawOffsetY, right = rawOffsetX + rawCodeWidth, bottom = rawOffsetY + rawCodeHeight)
        val uprightBox = uprightPixelBoxAt(rawBox, rawFrameWidth, rawFrameHeight, rotationDegrees)

        val prepared = prepareLiveZxingCrop(
            uprightBox = uprightBox,
            imageProxyWidth = rawFrameWidth,
            imageProxyHeight = rawFrameHeight,
            rotationDegrees = rotationDegrees,
            lumaBuffer = frame,
            lumaRowStride = rowStride,
        )
        assertNotNull(prepared, "rotation=$rotationDegrees format=$format")
        val (cropWidth, cropHeight, luminance) = prepared

        val reads = decodeWithZxingLuminance(cropWidth, cropHeight, luminance)

        assertEquals(1, reads.size, "rotation=$rotationDegrees format=$format")
        assertEquals(text, reads.single().rawValue, "rotation=$rotationDegrees format=$format")
    }

    /**
     * The fixture-construction inverse of [rotateLuminance]: builds a raw (unrotated)
     * buffer from [uprightLuma] such that rotating it clockwise by [rotationDegrees] --
     * exactly what [rotateLuminance] does -- recovers [uprightLuma] again. Each branch is
     * hand-derived directly from [rotateLuminance]'s own per-pixel formula, independently
     * of any production glue, so this fixture cannot pass merely by mirroring a bug in the
     * function under test.
     */
    private fun rawFromUpright(uprightLuma: ByteArray, uprightWidth: Int, uprightHeight: Int, rotationDegrees: Int): Triple<Int, Int, ByteArray> =
        when (rotationDegrees) {
            0 -> Triple(uprightWidth, uprightHeight, uprightLuma.copyOf())

            90 -> {
                val rawWidth = uprightHeight
                val rawHeight = uprightWidth
                val raw = ByteArray(rawWidth * rawHeight) { index ->
                    val x = index % rawWidth
                    val y = index / rawWidth
                    uprightLuma[x * uprightWidth + (uprightWidth - 1 - y)]
                }
                Triple(rawWidth, rawHeight, raw)
            }

            180 -> {
                val raw = ByteArray(uprightWidth * uprightHeight) { index ->
                    val x = index % uprightWidth
                    val y = index / uprightWidth
                    uprightLuma[(uprightHeight - 1 - y) * uprightWidth + (uprightWidth - 1 - x)]
                }
                Triple(uprightWidth, uprightHeight, raw)
            }

            270 -> {
                val rawWidth = uprightHeight
                val rawHeight = uprightWidth
                val raw = ByteArray(rawWidth * rawHeight) { index ->
                    val x = index % rawWidth
                    val y = index / rawWidth
                    uprightLuma[(uprightHeight - 1 - x) * uprightWidth + y]
                }
                Triple(rawWidth, rawHeight, raw)
            }

            else -> error("unsupported rotation $rotationDegrees")
        }

    /**
     * Mirrors `MapUprightBoxToRawBufferTest.uprightPixelBoxAt` in `:guidance-core`:
     * rotates [rawBox] the same way ML Kit does before reporting it, using
     * [normalizeDetection] as an independent forward oracle -- not
     * [mapUprightBoxToRawBuffer] itself, the function this test exercises through
     * [prepareLiveZxingCrop] -- then converts the result back to the upright frame's own
     * pixel space.
     */
    private fun uprightPixelBoxAt(rawBox: ImageRect, rawWidth: Int, rawHeight: Int, rotationDegrees: Int): ImageRect {
        val dimensionsSwapped = rotationDegrees == 90 || rotationDegrees == 270
        val uprightWidth = if (dimensionsSwapped) rawHeight else rawWidth
        val uprightHeight = if (dimensionsSwapped) rawWidth else rawHeight
        val normalized = normalizeDetection(rawBox, rawWidth, rawHeight, rotationDegrees)
        return ImageRect(
            left = (normalized.left * uprightWidth).toInt(),
            top = (normalized.top * uprightHeight).toInt(),
            right = (normalized.right * uprightWidth).toInt(),
            bottom = (normalized.bottom * uprightHeight).toInt(),
        )
    }

    private fun encodeLuminance(format: BarcodeFormat, text: String, width: Int, height: Int): Triple<Int, Int, ByteArray> {
        val matrix = MultiFormatWriter().encode(text, format, width, height)
        val bytes = ByteArray(matrix.width * matrix.height) { index ->
            val x = index % matrix.width
            val y = index / matrix.width
            if (matrix.get(x, y)) BLACK_LUMA else WHITE_LUMA
        }
        return Triple(matrix.width, matrix.height, bytes)
    }

    private fun encodeQrLuminance(text: String, margin: Int): Triple<Int, Int, ByteArray> {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to margin,
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 300, 300, hints)
        val bytes = ByteArray(matrix.width * matrix.height) { index ->
            val x = index % matrix.width
            val y = index / matrix.width
            if (matrix.get(x, y)) BLACK_LUMA else WHITE_LUMA
        }
        return Triple(matrix.width, matrix.height, bytes)
    }

    private fun encodeQr(text: String, margin: Int): Triple<Int, Int, IntArray> {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to margin,
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 300, 300, hints)
        return Triple(matrix.width, matrix.height, matrix.toArgb())
    }

    private fun encodeEan13(digits: String): Triple<Int, Int, IntArray> {
        val matrix = MultiFormatWriter().encode(digits, BarcodeFormat.EAN_13, 300, 150)
        return Triple(matrix.width, matrix.height, matrix.toArgb())
    }

    private fun BitMatrix.toArgb(): IntArray {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = if (get(x, y)) BLACK else WHITE
            }
        }
        return pixels
    }

    private companion object {
        const val DEFAULT_MARGIN = 4
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        val BLACK_LUMA: Byte = 0
        val WHITE_LUMA: Byte = 255.toByte()
    }
}
