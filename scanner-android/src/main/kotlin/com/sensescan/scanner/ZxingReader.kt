package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer
import com.sensescan.guidance.content.ScannedContent
import java.util.Calendar

/**
 * ZXing as a second reader for still images, tried only when ML Kit's own pass finds
 * nothing usable (see [ImageCodeReader]). T6 found three of the tester's real QR images
 * -- contact cards with accented, mixed-mode UTF-8 text -- that ML Kit (closed source)
 * never reads at all, while ZXing reads them unpadded. Pure JVM here: no Android types, so this stays testable without a
 * device or Robolectric.
 *
 * ZXing reports no typed fields the way ML Kit does, so the `ScannedContent` a ZXing read
 * carries comes from [scannedContentFromZxingText] on the raw decoded text, not from
 * [scannedContentOf].
 */
internal val ZXING_POSSIBLE_FORMATS: List<BarcodeFormat> = listOf(
    BarcodeFormat.QR_CODE,
    BarcodeFormat.DATA_MATRIX,
    BarcodeFormat.AZTEC,
    BarcodeFormat.PDF_417,
    BarcodeFormat.EAN_13,
    BarcodeFormat.EAN_8,
    BarcodeFormat.UPC_A,
    BarcodeFormat.UPC_E,
    BarcodeFormat.CODE_128,
    BarcodeFormat.CODE_39,
    BarcodeFormat.CODE_93,
    BarcodeFormat.ITF,
    BarcodeFormat.CODABAR,
    // ML Kit cannot read these three.
    BarcodeFormat.RSS_14,
    BarcodeFormat.RSS_EXPANDED,
    BarcodeFormat.MAXICODE,
)

private val ZXING_HINTS: Map<DecodeHintType, Any> = mapOf(
    DecodeHintType.TRY_HARDER to true,
    DecodeHintType.POSSIBLE_FORMATS to ZXING_POSSIBLE_FORMATS,
)

/** The 1D formats of the detail pass over PDF bands (thin payment and shipping bars); 2D codes are left to the full-page pass. */
internal val ZXING_LINEAR_FORMATS: List<BarcodeFormat> = listOf(
    BarcodeFormat.EAN_13,
    BarcodeFormat.EAN_8,
    BarcodeFormat.UPC_A,
    BarcodeFormat.UPC_E,
    BarcodeFormat.CODE_128,
    BarcodeFormat.CODE_39,
    BarcodeFormat.CODE_93,
    BarcodeFormat.ITF,
    BarcodeFormat.CODABAR,
)

private val ZXING_LINEAR_HINTS: Map<DecodeHintType, Any> = mapOf(
    // TRY_HARDER also tries each 1D code turned 90 degrees.
    DecodeHintType.TRY_HARDER to true,
    DecodeHintType.POSSIBLE_FORMATS to ZXING_LINEAR_FORMATS,
)

/** Pixels [left]..[right] by [top]..[bottom], all inclusive, in an image's own coordinates. */
data class PixelBox(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * A 1D code ZXing read in an image, with where it lies: [box] is the code's bars (and the
 * dark pixels that touch them) in the image's own coordinates, and [vertical] is true when
 * the code was read turned 90 degrees, so its length runs along the image's y axis.
 */
class LinearCandidate(val code: DecodedBarcode, val box: PixelBox, val vertical: Boolean)

/**
 * Every 1D barcode ZXing finds in an ARGB [width]x[height] image (see [ZXING_LINEAR_FORMATS]),
 * upright or turned 90 degrees, each distinct value and format once; empty when there is none.
 */
fun decodeLinearWithZxing(
    width: Int,
    height: Int,
    argb: IntArray,
    currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
): List<DecodedBarcode> = findLinearCodes(width, height, argb, currentYear).map { it.code }

/**
 * [decodeLinearWithZxing] with each code's place. [decodeWithZxing] returns one code at most,
 * so a second bar code next to the first would be lost. Each code found is painted over before
 * the next look, so the next one can be read (ZXing's own multi-reader crops around the first
 * and misses a code left of it). ZXing cannot turn an ARGB source, so the turned look runs on
 * a rotated copy of the pixels; its boxes are mapped back to [argb]'s coordinates.
 */
fun findLinearCodes(
    width: Int,
    height: Int,
    argb: IntArray,
    currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
): List<LinearCandidate> {
    val upright = readLinearCodes(width, height, argb.copyOf())
        .map { (result, box) -> candidateOf(result, box, vertical = false, currentYear) }
    val turned = readLinearCodes(height, width, turnedQuarter(width, height, argb))
        .map { (result, box) ->
            // A turned pixel (x, y) came from (y, height - 1 - x) in the original.
            val original = PixelBox(box.top, height - 1 - box.right, box.bottom, height - 1 - box.left)
            candidateOf(result, original, vertical = true, currentYear)
        }
    return (upright + turned)
        .filter { it.code.rawValue.isNotBlank() }
        .distinctBy { it.code.rawValue to it.code.format }
}

private fun candidateOf(result: Result, box: PixelBox, vertical: Boolean, currentYear: Int) = LinearCandidate(
    DecodedBarcode(rawValue = result.text.orEmpty(), format = mlKitFormatFor(result.barcodeFormat), content = zxingContentFor(result.barcodeFormat, result.text.orEmpty(), currentYear)),
    box,
    vertical,
)

/** Reads codes one by one from [pixels] (painting each over as it goes, so [pixels] is changed). */
private fun readLinearCodes(width: Int, height: Int, pixels: IntArray): List<Pair<Result, PixelBox>> {
    val found = mutableListOf<Pair<Result, PixelBox>>()
    repeat(MAX_LINEAR_CODES) {
        val result = try {
            MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))), ZXING_LINEAR_HINTS)
        } catch (error: ReaderException) {
            return found
        }
        val points = result.resultPoints
        if (points.isNullOrEmpty()) return found
        found += result to paintOver(width, height, pixels, points.minOf { it.x }, points.maxOf { it.x }, points.first().y)
    }
    return found
}

/**
 * Paints white the code whose scan line ran through row [scanY] from [left] to [right]: those
 * columns, widened by a tenth on each side, for as long as the rows above and below keep dark
 * pixels in them -- so a code stacked under or over it stays. Returns what was painted.
 */
private fun paintOver(width: Int, height: Int, pixels: IntArray, left: Float, right: Float, scanY: Float): PixelBox {
    val margin = maxOf(MIN_PAINT_MARGIN, ((right - left) / 10).toInt())
    val from = (left.toInt() - margin).coerceAtLeast(0)
    val to = (right.toInt() + margin).coerceAtMost(width - 1)
    val row = scanY.toInt().coerceIn(0, height - 1)

    fun hasDark(y: Int) = (from..to).any { x -> (pixels[y * width + x] shr 8 and 0xFF) < DARK_LEVEL }
    var top = row
    while (top > 0 && hasDark(top - 1)) top--
    var bottom = row
    while (bottom < height - 1 && hasDark(bottom + 1)) bottom++
    for (y in top..bottom) for (x in from..to) pixels[y * width + x] = WHITE_ARGB
    return PixelBox(from, top, to, bottom)
}

/** [argb] turned a quarter turn: a [width]x[height] image becomes [height]x[width]. */
private fun turnedQuarter(width: Int, height: Int, argb: IntArray): IntArray {
    val out = IntArray(argb.size)
    for (y in 0 until height) for (x in 0 until width) out[x * height + (height - 1 - y)] = argb[y * width + x]
    return out
}

private const val MAX_LINEAR_CODES = 8
private const val MIN_PAINT_MARGIN = 20
private const val DARK_LEVEL = 128
private const val WHITE_ARGB = -1

/**
 * Decodes one barcode from an ARGB [width]x[height] image with ZXing's `MultiFormatReader`
 * and [ZXING_HINTS], or an empty list when nothing is found. A "nothing here" outcome --
 * ZXing's `NotFoundException`, `ChecksumException` or `FormatException`, all a
 * `ReaderException` -- is the ordinary result for a still image and never propagates;
 * [ImageCodeReader] still guards the call for anything unexpected (an out-of-memory
 * condition decoding the bitmap, for instance).
 */
fun decodeWithZxing(
    width: Int,
    height: Int,
    argb: IntArray,
    currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
): List<DecodedBarcode> = decodeSource(RGBLuminanceSource(width, height, argb), currentYear)

/**
 * [decodeWithZxing] for a Y-plane luminance crop instead of a still image's ARGB pixels
 * -- The live retry never converts to ARGB at all, it hands ZXing the camera's own Y
 * bytes directly via `PlanarYUVLuminanceSource`. [luminance] is expected already tightly
 * packed, one byte per pixel with no row padding (see [copyYPlaneCrop]); [width] and
 * [height] are that packed crop's own dimensions, not the plane's.
 */
fun decodeWithZxingLuminance(
    width: Int,
    height: Int,
    luminance: ByteArray,
    currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
): List<DecodedBarcode> =
    decodeSource(PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false), currentYear)

/**
 * Shared by [decodeWithZxing] and [decodeWithZxingLuminance]: binarizes [source] with
 * [ZXING_HINTS], and maps a result to the app's [DecodedBarcode] the same way regardless
 * of which kind of image produced it. A "nothing here" outcome -- ZXing's
 * `NotFoundException`, `ChecksumException` or `FormatException`, all a [ReaderException]
 * -- is the ordinary result and never propagates; callers still guard for anything
 * unexpected (an out-of-memory condition decoding a still image's bitmap, for instance).
 */
private fun decodeSource(source: LuminanceSource, currentYear: Int): List<DecodedBarcode> {
    val bitmap = BinaryBitmap(HybridBinarizer(source))
    val result = try {
        MultiFormatReader().decode(bitmap, ZXING_HINTS)
    } catch (error: ReaderException) {
        return emptyList()
    }
    val text = result.text
    if (text.isNullOrBlank()) return emptyList()
    val format = mlKitFormatFor(result.barcodeFormat)
    return listOf(DecodedBarcode(rawValue = text, format = format, content = zxingContentFor(result.barcodeFormat, text, currentYear)))
}

/**
 * The [ScannedContent] of a ZXing read. GS1 DataBar Expanded text is a GS1 element string, so
 * the ordinary text classification (which tries the GS1 parser) applies; a GS1 DataBar-14
 * carries only a 14-digit GTIN, announced as a product number. Anything else is classified by its text.
 */
internal fun zxingContentFor(format: BarcodeFormat, text: String, currentYear: Int): ScannedContent =
    if (format == BarcodeFormat.RSS_14 && text.length == GTIN_14_LENGTH && text.all { it in '0'..'9' }) {
        ScannedContent.ProductNumber(text)
    } else {
        scannedContentFromZxingText(text, currentYear)
    }

private const val GTIN_14_LENGTH = 14

/** Maps a ZXing [BarcodeFormat] -- restricted by [ZXING_HINTS] to the ones listed here -- onto its ML Kit `Barcode.FORMAT_*` equivalent. */
internal fun mlKitFormatFor(format: BarcodeFormat): Int = when (format) {
    BarcodeFormat.RSS_14 -> ExtraBarcodeFormats.GS1_DATABAR
    BarcodeFormat.RSS_EXPANDED -> ExtraBarcodeFormats.GS1_DATABAR_EXPANDED
    BarcodeFormat.MAXICODE -> ExtraBarcodeFormats.MAXICODE
    BarcodeFormat.QR_CODE -> Barcode.FORMAT_QR_CODE
    BarcodeFormat.DATA_MATRIX -> Barcode.FORMAT_DATA_MATRIX
    BarcodeFormat.AZTEC -> Barcode.FORMAT_AZTEC
    BarcodeFormat.PDF_417 -> Barcode.FORMAT_PDF417
    BarcodeFormat.EAN_13 -> Barcode.FORMAT_EAN_13
    BarcodeFormat.EAN_8 -> Barcode.FORMAT_EAN_8
    BarcodeFormat.UPC_A -> Barcode.FORMAT_UPC_A
    BarcodeFormat.UPC_E -> Barcode.FORMAT_UPC_E
    BarcodeFormat.CODE_128 -> Barcode.FORMAT_CODE_128
    BarcodeFormat.CODE_39 -> Barcode.FORMAT_CODE_39
    BarcodeFormat.CODE_93 -> Barcode.FORMAT_CODE_93
    BarcodeFormat.ITF -> Barcode.FORMAT_ITF
    BarcodeFormat.CODABAR -> Barcode.FORMAT_CODABAR
    else -> Barcode.FORMAT_UNKNOWN
}
