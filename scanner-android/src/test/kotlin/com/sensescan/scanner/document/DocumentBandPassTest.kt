package com.sensescan.scanner.document

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.sensescan.scanner.BitmapCodeScanner
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.LinearCodeFixtures
import com.sensescan.scanner.LocatedRead
import com.sensescan.scanner.PixelBox
import com.sensescan.scanner.findLinearCodes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The detail pass: bands of a PDF page scanned after the full page, results merged and attributed to the page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DocumentBandPassTest {

    private val pdfSource = DocumentFixtures.source(DocumentFixtures.text("%PDF"), "application/pdf")

    private fun bitmapOf(image: LinearCodeFixtures.Image): Bitmap =
        Bitmap.createBitmap(image.pixels, image.width, image.height, Bitmap.Config.ARGB_8888)

    /** Full pages are 2x2 blanks; every page offers the given band bitmaps (made fresh per call) and records cancel checks. */
    private class BandedPdf(
        override val pageCount: Int,
        private val bandsOnPage: Map<Int, () -> List<Bitmap>>,
        private val regionRender: ((PageRect, Float) -> Bitmap?)? = null,
    ) : PdfPages {
        val bandCalls = mutableListOf<Int>()
        val regionCalls = mutableListOf<Pair<PageRect, Float>>()

        /** Like PdfRenderer: one open page at a time. [openAtRegion] is how many were open when a region was drawn. */
        private var open = 0
        val openAtRegion = mutableListOf<Int>()

        private fun openPage() {
            check(open == 0) { "Current page not closed" }
            open++
        }

        override fun render(index: Int): Bitmap {
            openPage()
            try {
                return Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            } finally {
                open--
            }
        }

        override fun renderBands(index: Int, isCancelled: () -> Boolean, onBand: (Bitmap, BandPlacement, RegionRenderer) -> Unit) {
            bandCalls += index
            openPage()
            try {
                val regions = RegionRenderer { rect, scale ->
                    regionCalls += rect to scale
                    openAtRegion += open
                    regionRender?.invoke(rect, scale)
                }
                bandsOnPage[index]?.invoke()?.forEach { band ->
                    if (isCancelled()) return
                    onBand(band, BandPlacement(3.44f, 512), regions)
                }
            } finally {
                open--
            }
        }

        override fun close() = Unit
    }

    private val itfBand = {
        listOf(
            bitmapOf(LinearCodeFixtures.sideBySide(listOf(LinearCodeFixtures.code(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14)))),
        )
    }

    /** Stands in for ML Kit on the tight crop: it reads the ITF-14 every time. */
    private val confirmingItf14 = CropReader { listOf(DecodedBarcode(rawValue = LinearCodeFixtures.ITF_14, format = Barcode.FORMAT_ITF)) }
    private val qr = DecodedBarcode(rawValue = "https://example.com/qr", format = Barcode.FORMAT_QR_CODE)

    private fun scanner(pdf: BandedPdf, bitmapScanner: BitmapCodeScanner) =
        DocumentCodeScanner(DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { pdf }), bitmapScanner, confirmingItf14)

    @Test
    fun `a QR on the full page and an ITF only in a band are both returned with the page`() {
        val pdf = BandedPdf(2, mapOf(1 to itfBand))
        // The scanner only ever sees the QR on the 2x2 full pages.
        val scanner = scanner(pdf) { bitmap -> if (bitmap.width == 2) listOf(qr) else emptyList() }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(
            listOf<Triple<String, Int, Int>>(
                Triple(qr.rawValue, qr.format, 1),
                Triple(LinearCodeFixtures.ITF_14, Barcode.FORMAT_ITF, 2),
            ),
            done.codes.map { Triple(it.code.rawValue, it.code.format, it.location.number) },
        )
        assertEquals(2, done.itemsScanned)
    }

    @Test
    fun `a code found by the full page and by a band is listed once, at the first place`() {
        val pdf = BandedPdf(2, mapOf(0 to itfBand, 1 to itfBand))
        val itf = DecodedBarcode(rawValue = LinearCodeFixtures.ITF_14, format = Barcode.FORMAT_ITF)
        // The main scanner reads the ITF on the band too, and ZXing reads it again: still one code.
        val scanner = scanner(pdf) { bitmap -> if (bitmap.width == 2) emptyList() else listOf(itf) }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(listOf(1), done.codes.map { it.location.number })
        assertEquals(1, done.codes.size)
    }

    @Test
    fun `bands add no progress steps and no scanned items`() {
        val pdf = BandedPdf(3, mapOf(0 to itfBand, 1 to itfBand, 2 to itfBand))
        val progress = mutableListOf<DocumentProgress>()
        val scanner = scanner(pdf) { emptyList() }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }) { progress += it })

        assertEquals(listOf(1, 2, 3), progress.map { it.position })
        assertEquals(3, done.itemsScanned)
    }

    @Test
    fun `cancelling during the bands reports Cancelled`() {
        var cancelled = false
        val pdf = BandedPdf(2, mapOf(0 to itfBand))
        val scanner = scanner(pdf) { bitmap ->
            if (bitmap.width == 2) cancelled = true
            emptyList()
        }

        val outcome = scanner.scan(pdfSource, { cancelled }, {})

        assertEquals(DocumentScanOutcome.Cancelled, outcome)
        assertTrue(pdf.bandCalls.isEmpty())
    }

    @Test
    fun `a band scanner that runs out of memory costs only that band`() {
        val pdf = BandedPdf(1, mapOf(0 to itfBand))
        val scanner = scanner(pdf) { bitmap -> if (bitmap.width == 2) listOf(qr) else throw BitmapUnavailableLike() }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertTrue(done.codes.any { it.code.rawValue == qr.rawValue })
    }

    // The band pass may only add ITF / Code 128 / Code 39 of a useful length, and only after a tight crop read agrees.

    private fun bandOf(format: BarcodeFormat, text: String) =
        { listOf(bitmapOf(LinearCodeFixtures.sideBySide(listOf(LinearCodeFixtures.code(format, text))))) }

    private fun itfWith(value: String) = DecodedBarcode(rawValue = value, format = Barcode.FORMAT_ITF)

    private fun codesOf(pdf: BandedPdf, cropReader: CropReader): List<Pair<String, Int>> {
        val scanner = DocumentCodeScanner(DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { pdf }), { emptyList() }, cropReader)
        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))
        return done.codes.map { it.code.rawValue to it.code.format }
    }

    @Test
    fun `a UPC-E, a Codabar and a short Code 128 in a band are dropped even if the crop agrees`() {
        val cases = listOf(
            Triple(BarcodeFormat.UPC_E, "01234565", Barcode.FORMAT_UPC_E),
            Triple(BarcodeFormat.CODABAR, "A1234B", Barcode.FORMAT_CODABAR),
            Triple(BarcodeFormat.CODE_128, "ABC12", Barcode.FORMAT_CODE_128),
            Triple(BarcodeFormat.ITF, "12345678", Barcode.FORMAT_ITF),
        )
        cases.forEach { (format, text, mlKitFormat) ->
            val agreeing = CropReader { listOf(DecodedBarcode(rawValue = text, format = mlKitFormat)) }

            assertEquals(emptyList(), codesOf(BandedPdf(1, mapOf(0 to bandOf(format, text))), agreeing), text)
        }
    }

    @Test
    fun `a crop read with a wrong last digit is outvoted by the band and ZXing crop reads`() {
        val wrongLastDigit = LinearCodeFixtures.ITF_14.dropLast(1) + "5"

        // The Claro case: ML Kit misreads the crop, ZXing reads the band and the crop right.
        val codes = codesOf(BandedPdf(1, mapOf(0 to itfBand))) { listOf(itfWith(wrongLastDigit)) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codes)
    }

    @Test
    fun `a band code that no crop read finds is never shown`() {
        assertEquals(emptyList(), codesOf(BandedPdf(1, mapOf(0 to itfBand), blankRegion)) { emptyList() })
    }

    @Test
    fun `a band code read on the crop by ZXing alone is kept when it equals the band read`() {
        // Without a region, the crop is the band itself: ZXing reads it again, ML Kit finds nothing.
        assertEquals(
            listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF),
            codesOf(BandedPdf(1, mapOf(0 to itfBand))) { emptyList() },
        )
    }

    @Test
    fun `a band code confirmed by the crop read is kept with its page`() {
        val pdf = BandedPdf(2, mapOf(1 to itfBand))
        val scanner = DocumentCodeScanner(DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { pdf }), { emptyList() }) { listOf(itfWith(LinearCodeFixtures.ITF_14)) }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(listOf(Triple(LinearCodeFixtures.ITF_14, Barcode.FORMAT_ITF, 2)), done.codes.map { Triple(it.code.rawValue, it.code.format, it.location.number) })
    }

    @Test
    fun `a Code 39 and a 50-digit ITF in bands are kept when confirmed`() {
        val code39 = "06-1346-208"
        val bands = {
            bandOf(BarcodeFormat.CODE_39, code39)() + bandOf(BarcodeFormat.ITF, LinearCodeFixtures.ITF_50)()
        }
        val reads = mapOf(
            code39 to Barcode.FORMAT_CODE_39,
            LinearCodeFixtures.ITF_50 to Barcode.FORMAT_ITF,
        )
        val cropReader = CropReader { crop ->
            // Tall-and-narrow or wide crops alike: answer with the code whose width fits the crop is not knowable here, so confirm both.
            reads.map { (value, format) -> DecodedBarcode(rawValue = value, format = format) }
        }

        assertEquals(reads.map { it.key to it.value }.toSet(), codesOf(BandedPdf(1, mapOf(0 to bands)), cropReader).toSet())
    }

    // Candidates are confirmed on a crop rendered from the PDF; two independent crop reads decide.

    private val itfBandWithWrongLastDigit = bandOf(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14.dropLast(1) + "5")

    /** The region of the page as the PDF renderer would draw it: the code, on white. */
    private fun regionShowing(format: BarcodeFormat, text: String): (PageRect, Float) -> Bitmap? =
        { rect, scale ->
            val (w, h) = regionBitmapSize(rect, scale)
            val code = LinearCodeFixtures.code(format, text)
            val image = LinearCodeFixtures.placed(code, w, h, 20, 20)
            bitmapOf(image)
        }

    private val blankRegion: (PageRect, Float) -> Bitmap? = { rect, scale ->
        val (w, h) = regionBitmapSize(rect, scale)
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE) }
    }

    @Test
    fun `a band read with a wrong digit is replaced by the value both crop reads of the rendered region agree on`() {
        val pdf = BandedPdf(1, mapOf(0 to itfBandWithWrongLastDigit), regionShowing(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14))

        val codes = codesOf(pdf) { listOf(itfWith(LinearCodeFixtures.ITF_14)) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codes)
        assertTrue(pdf.regionCalls.isNotEmpty())
    }

    @Test
    fun `a tie between the band read and a different crop read drops the candidate`() {
        val other = LinearCodeFixtures.ITF_14.dropLast(1) + "5"
        // The band shows ITF_14 (one ZXing vote); the rendered region shows another value (one ZXing vote); ML Kit finds nothing.
        val pdf = BandedPdf(1, mapOf(0 to itfBand), regionShowing(BarcodeFormat.ITF, other))

        assertEquals(emptyList(), codesOf(pdf) { emptyList() })
    }

    @Test
    fun `on a rendered region only its reads decide, and the band read does not vote`() {
        // ML Kit reads the region at two scales (ZXing sees nothing on the blank region).
        val other = LinearCodeFixtures.ITF_14.dropLast(1) + "5"

        val kept = codesOf(BandedPdf(1, mapOf(0 to itfBand), blankRegion)) { listOf(itfWith(LinearCodeFixtures.ITF_14)) }
        val corrected = codesOf(BandedPdf(1, mapOf(0 to itfBand), blankRegion)) { listOf(itfWith(other)) }
        val none = codesOf(BandedPdf(1, mapOf(0 to itfBand), blankRegion)) { emptyList() }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), kept)
        assertEquals(listOf(other to Barcode.FORMAT_ITF), corrected)
        assertEquals(emptyList(), none)
    }

    @Test
    fun `an accepted corrected value still has to pass the band policy`() {
        // Both crop reads agree on an ITF that is too short for a real payment code.
        val pdf = BandedPdf(1, mapOf(0 to itfBand), regionShowing(BarcodeFormat.ITF, "12345678"))

        assertEquals(emptyList(), codesOf(pdf) { listOf(itfWith("12345678")) })
    }

    @Test
    fun `the region is asked for the candidate box in page points, with margins, within 2048 px`() {
        val pdf = BandedPdf(1, mapOf(0 to itfBand), blankRegion)

        codesOf(pdf) { listOf(itfWith(LinearCodeFixtures.ITF_14)) }

        assertEquals(2, pdf.regionCalls.size, "the region and its second, smaller scale")
        val (rect, scale) = pdf.regionCalls.first()
        val (w, h) = regionBitmapSize(rect, scale)
        assertTrue(w <= 2048 && h <= 2048, "$w x $h")
        // The band sits 512 px down at 3.44 px per point: the page y of the crop starts below 512 / 3.44.
        assertTrue(rect.top >= 512 / 3.44f - 0.01f, "$rect")
        assertTrue(scale >= 3.44f, "$scale")
    }

    @Test
    fun `when the region cannot be rendered the band crop is used`() {
        val nullRegion = BandedPdf(1, mapOf(0 to itfBand)) { _, _ -> null }
        val failing = BandedPdf(1, mapOf(0 to itfBand)) { _, _ -> throw IllegalStateException("render failed") }
        val reader = CropReader { listOf(itfWith(LinearCodeFixtures.ITF_14)) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codesOf(nullRegion, reader))
        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codesOf(failing, reader))
        assertEquals(1, nullRegion.regionCalls.size)
    }

    // ML Kit's band reads nominate candidates too; a vote over all independent reads decides.

    private val whiteBand = { listOf(Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE) }) }
    private val mlKitBox = PixelBox(100, 100, 400, 220)

    /** The page scanner as ML Kit: on a band it reads [onBand] with a box; the 2x2 full pages show nothing. */
    private fun mlKitOnBands(vararg onBand: LocatedRead) = object : BitmapCodeScanner {
        override fun scan(bitmap: Bitmap): List<DecodedBarcode> = scanLocated(bitmap).map { it.code }

        override fun scanLocated(bitmap: Bitmap): List<LocatedRead> = if (bitmap.width == 2) emptyList() else onBand.toList()
    }

    private fun codesOf(pdf: BandedPdf, scanner: BitmapCodeScanner, cropReader: CropReader): List<Pair<String, Int>> {
        val done = assertIs<DocumentScanOutcome.Done>(
            DocumentCodeScanner(DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { pdf }), scanner, cropReader).scan(pdfSource, { false }, {}),
        )
        return done.codes.map { it.code.rawValue to it.code.format }
    }

    private val itf14 = itfWith(LinearCodeFixtures.ITF_14)

    @Test
    fun `a code only the band ML Kit read finds gets a rendered crop and is kept when the crop reads agree with it`() {
        // ZXing sees nothing on the white band; ML Kit located the code. The region shows it; ML Kit and ZXing read it again.
        val pdf = BandedPdf(1, mapOf(0 to whiteBand), regionShowing(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14))

        val codes = codesOf(pdf, mlKitOnBands(LocatedRead(itf14, mlKitBox))) { listOf(itf14) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codes)
        assertEquals(2, pdf.regionCalls.size, "one region, rendered at two scales")
    }

    @Test
    fun `a band ML Kit read with a wrong digit is replaced when the two crop reads agree`() {
        // The Edenor case: ML Kit's band read has a wrong last digit; the crop rendered from the PDF is read right twice.
        val wrong = itfWith(LinearCodeFixtures.ITF_14.dropLast(1) + "5")
        val pdf = BandedPdf(1, mapOf(0 to whiteBand), regionShowing(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14))

        val codes = codesOf(pdf, mlKitOnBands(LocatedRead(wrong, mlKitBox))) { listOf(itf14) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codes)
    }

    @Test
    fun `the Edenor case - ML Kit reads the rendered region right at two scales and ZXing reads nothing`() {
        // On the G9, ML Kit read the band with a wrong last digit and read the region rendered from
        // the PDF right at every scale tried; ZXing never read it. Two ML Kit reads at different
        // scales of the rendered region outvote the low-resolution band read.
        val wrong = itfWith(LinearCodeFixtures.ITF_14.dropLast(1) + "5")
        val pdf = BandedPdf(1, mapOf(0 to whiteBand), blankRegion)

        val codes = codesOf(pdf, mlKitOnBands(LocatedRead(wrong, mlKitBox))) { listOf(itf14) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codes)
        assertEquals(2, pdf.regionCalls.size, "the region is rendered at two scales")
        assertTrue(pdf.regionCalls[1].second < pdf.regionCalls[0].second)
    }

    @Test
    fun `rendered region reads that disagree drop the code even when the band agrees with one`() {
        var call = 0
        val pdf = BandedPdf(1, mapOf(0 to whiteBand), blankRegion)
        val other = itfWith(LinearCodeFixtures.ITF_14.dropLast(1) + "5")

        val codes = codesOf(pdf, mlKitOnBands(LocatedRead(itf14, mlKitBox))) { if (call++ == 0) listOf(itf14) else listOf(other) }

        assertEquals(emptyList(), codes)
    }

    @Test
    fun `a code only the band ML Kit read finds is dropped when the crop adds no second read`() {
        val pdf = BandedPdf(1, mapOf(0 to whiteBand), blankRegion)

        assertEquals(emptyList(), codesOf(pdf, mlKitOnBands(LocatedRead(itf14, mlKitBox))) { emptyList() })
    }

    @Test
    fun `a band ML Kit read with no box cannot be located and nominates nothing`() {
        val pdf = BandedPdf(1, mapOf(0 to whiteBand), regionShowing(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14))

        assertEquals(emptyList(), codesOf(pdf, mlKitOnBands(LocatedRead(itf14, null))) { listOf(itf14) })
        assertTrue(pdf.regionCalls.isEmpty())
    }

    @Test
    fun `ML Kit and ZXing nominating the same code on a band make one region`() {
        val band = itfBand()
        val zxingBox = findLinearCodes(band[0].width, band[0].height, IntArray(band[0].width * band[0].height).also { band[0].getPixels(it, 0, band[0].width, 0, 0, band[0].width, band[0].height) }).single().box
        val inner = PixelBox(zxingBox.left + 5, zxingBox.top + 5, zxingBox.right - 5, zxingBox.bottom - 5)
        val pdf = BandedPdf(1, mapOf(0 to { band }), regionShowing(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14))

        val codes = codesOf(pdf, mlKitOnBands(LocatedRead(itf14, inner))) { listOf(itf14) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codes)
        assertEquals(2, pdf.regionCalls.size, "one region, rendered at two scales")
    }

    @Test
    fun `regions are rendered while the band's page is open, never by opening a page again`() {
        val pdf = BandedPdf(2, mapOf(0 to itfBand, 1 to itfBand), regionShowing(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14))

        // BandedPdf throws "Current page not closed" when a page is opened while another is open, like PdfRenderer.
        val codes = codesOf(pdf) { listOf(itf14) }

        assertEquals(listOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF), codes)
        assertEquals(4, pdf.regionCalls.size, "two scales per region, one region per page")
        assertEquals(listOf(1, 1, 1, 1), pdf.openAtRegion)
    }

    private class BitmapUnavailableLike : RuntimeException()
}
