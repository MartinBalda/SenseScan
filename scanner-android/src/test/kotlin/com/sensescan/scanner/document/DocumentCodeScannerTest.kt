package com.sensescan.scanner.document

import android.graphics.Bitmap
import com.sensescan.scanner.BitmapCodeScanner
import com.sensescan.scanner.BitmapUnavailableException
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.decodeWithZxing
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DocumentCodeScannerTest {

    private class FakePdf(override val pageCount: Int) : PdfPages {
        override fun render(index: Int): Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

        override fun close() = Unit
    }

    private val pdfSource = DocumentFixtures.source(DocumentFixtures.text("%PDF"), "application/pdf")

    private fun code(value: String, format: Int = 256) = DecodedBarcode(rawValue = value, format = format)

    private fun scannerOf(pdfPages: Int, reads: (Int) -> List<DecodedBarcode>): Pair<DocumentCodeScanner, MutableList<Int>> {
        val calls = mutableListOf<Int>()
        val bitmapScanner = BitmapCodeScanner { _ ->
            calls += calls.size + 1
            reads(calls.size)
        }
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { FakePdf(pdfPages) })
        return DocumentCodeScanner(reader, bitmapScanner) to calls
    }

    @Test
    fun `codes are listed in page order with their location`() {
        val (scanner, _) = scannerOf(3) { page ->
            when (page) {
                2 -> listOf(code("two"), code("two-b"))
                3 -> listOf(code("three"))
                else -> emptyList()
            }
        }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(
            listOf("two" to 2, "two-b" to 2, "three" to 3),
            done.codes.map { it.code.rawValue to (it.location as DocumentLocation.PdfPage).number },
        )
        assertEquals(3, done.itemsScanned)
    }

    @Test
    fun `the outcome carries whether the pdf has form fields`() {
        val (scanner, _) = scannerOf(1) { emptyList() }
        val withFields = DocumentFixtures.source(DocumentFixtures.text("%PDF /AcroForm"), "application/pdf")

        assertTrue(assertIs<DocumentScanOutcome.Done>(scanner.scan(withFields, { false }, {})).hasFormFields)
        assertFalse(assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {})).hasFormFields)
    }

    @Test
    fun `an identical value found again keeps only the first location`() {
        val (scanner, _) = scannerOf(3) { listOf(code("same")) }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(listOf<DocumentLocation>(DocumentLocation.PdfPage(1)), done.codes.map { it.location })
    }

    @Test
    fun `the same value in two formats stays as two codes`() {
        val (scanner, _) = scannerOf(2) { page -> listOf(code("v", format = page)) }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(2, done.codes.size)
    }

    @Test
    fun `every page is scanned even after a code was found`() {
        val (scanner, calls) = scannerOf(4) { listOf(code("x")) }

        scanner.scan(pdfSource, { false }, {})

        assertEquals(4, calls.size)
    }

    @Test
    fun `progress is reported before each item with position and total`() {
        val (scanner, _) = scannerOf(3) { emptyList() }
        val progress = mutableListOf<DocumentProgress>()

        scanner.scan(pdfSource, { false }) { progress += it }

        assertEquals(
            listOf(1, 2, 3).map { DocumentProgress(it, 3, DocumentLocation.PdfPage(it)) },
            progress,
        )
    }

    @Test
    fun `a limit travels with the result`() {
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { FakePdf(9) }, limits = DocumentLimits(maxPages = 4))
        val scanner = DocumentCodeScanner(reader) { emptyList() }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(DocumentLimit.Pages, done.limit)
        assertEquals(4, done.itemsScanned)
        assertTrue(done.codes.isEmpty())
    }

    @Test
    fun `cancelling reports Cancelled and stops scanning`() {
        var cancelled = false
        val (scanner, calls) = scannerOf(10) { page ->
            if (page == 2) cancelled = true
            emptyList()
        }

        val outcome = scanner.scan(pdfSource, { cancelled }, {})

        assertEquals(DocumentScanOutcome.Cancelled, outcome)
        assertEquals(2, calls.size)
    }

    @Test
    fun `a failure becomes a Failed outcome`() {
        val reader = DocumentReader(
            DocumentFixtures.tempDir(),
            pdfOpener = { throw DocumentFailureException(DocumentFailure.PasswordProtected) },
        )
        val outcome = DocumentCodeScanner(reader) { emptyList() }.scan(pdfSource, { false }, {})

        assertEquals(DocumentScanOutcome.Failed(DocumentFailure.PasswordProtected), outcome)
    }

    @Test
    fun `a scanner that throws counts as no code for that item`() {
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { FakePdf(2) })
        var call = 0
        val scanner = DocumentCodeScanner(reader) {
            if (++call == 1) throw IllegalStateException("boom") else listOf(code("ok"))
        }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(listOf("ok"), done.codes.map { it.code.rawValue })
    }

    @Test
    fun `a page whose bitmap could not be copied is counted as skipped, the others are still read`() {
        val (scanner, _) = scannerOf(3) { page -> if (page == 2) throw BitmapUnavailableException() else listOf(code("p$page")) }

        val done = assertIs<DocumentScanOutcome.Done>(scanner.scan(pdfSource, { false }, {}))

        assertEquals(listOf("p1", "p3"), done.codes.map { it.code.rawValue })
        assertEquals(2, done.itemsScanned)
        assertEquals(1, done.skippedImages)
        assertEquals(DocumentKind.Pdf, done.kind)
    }

    @Test
    fun `when no page at all could be copied the document is too large to read`() {
        val (scanner, _) = scannerOf(3) { throw BitmapUnavailableException() }

        assertEquals(DocumentScanOutcome.Failed(DocumentFailure.TooLarge), scanner.scan(pdfSource, { false }, {}))
    }

    @Test
    fun `a real qr inside a docx is found end to end`() {
        val bytes = DocumentFixtures.zip(
            listOf(
                "word/media/image1.png" to DocumentFixtures.qrPng("https://example.com/one"),
                "word/media/image2.png" to DocumentFixtures.qrPng("two"),
            ),
        )
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { error("no") })
        val zxing = BitmapCodeScanner { bitmap ->
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            decodeWithZxing(bitmap.width, bitmap.height, pixels)
        }
        val docx = DocumentFixtures.source(bytes, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")

        val done = assertIs<DocumentScanOutcome.Done>(DocumentCodeScanner(reader, zxing).scan(docx, { false }, {}))

        assertEquals(
            listOf<Pair<String, DocumentLocation>>(
                "https://example.com/one" to DocumentLocation.EmbeddedImage(1),
                "two" to DocumentLocation.EmbeddedImage(2),
            ),
            done.codes.map { it.code.rawValue to it.location },
        )
    }

    @Test
    fun `the runner drops the outcome of a cancelled run`() {
        val posted = ArrayDeque<Runnable>()
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { FakePdf(2) })
        val runner = DocumentScanRunner(
            DocumentCodeScanner(reader) { emptyList() },
            executor = { it.run() },
            poster = { posted += it },
        )
        val delivered = mutableListOf<DocumentScanOutcome>()

        runner.start(pdfSource, onProgress = {}, onOutcome = { delivered += it })
        runner.cancel()
        posted.forEach { it.run() }

        assertTrue(delivered.isEmpty())
    }

    @Test
    fun `the runner delivers the outcome of the current run`() {
        val posted = ArrayDeque<Runnable>()
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { FakePdf(1) })
        val runner = DocumentScanRunner(
            DocumentCodeScanner(reader) { listOf(code("x")) },
            executor = { it.run() },
            poster = { posted += it },
        )
        val delivered = mutableListOf<DocumentScanOutcome>()

        runner.start(pdfSource, onProgress = {}, onOutcome = { delivered += it })
        posted.forEach { it.run() }

        assertEquals(1, assertIs<DocumentScanOutcome.Done>(delivered.single()).codes.size)
    }

    @Test
    fun `a run replaced by a newer one never delivers`() {
        val posted = ArrayDeque<Runnable>()
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { FakePdf(1) })
        val runner = DocumentScanRunner(
            DocumentCodeScanner(reader) { listOf(code("x")) },
            executor = { it.run() },
            poster = { posted += it },
        )
        val delivered = mutableListOf<String>()

        runner.start(pdfSource, onProgress = {}, onOutcome = { delivered += "first" })
        runner.start(pdfSource, onProgress = {}, onOutcome = { delivered += "second" })
        posted.forEach { it.run() }

        assertEquals(listOf("second"), delivered)
    }

    @Test
    fun `closing the runner while the scanner blocks raises nothing and delivers nothing`() {
        val uncaught = CopyOnWriteArrayList<Throwable>()
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable).apply { setUncaughtExceptionHandler { _, error -> uncaught += error } }
        }
        val inside = CountDownLatch(1)
        val never = CountDownLatch(1)
        val posted = CopyOnWriteArrayList<Runnable>()
        val reader = DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { FakePdf(3) })
        // A blocking scanner whose wait is interrupted by close(); the checked exception must not escape.
        val blocking = BitmapCodeScanner { _ ->
            inside.countDown()
            never.await()
            emptyList()
        }
        val runner = DocumentScanRunner(DocumentCodeScanner(reader, blocking), executor = executor, poster = { posted += it })
        val delivered = mutableListOf<DocumentScanOutcome>()

        runner.start(pdfSource, onProgress = {}, onOutcome = { delivered += it })
        assertTrue(inside.await(5, TimeUnit.SECONDS))
        runner.close()
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        posted.forEach { it.run() }

        assertTrue(uncaught.isEmpty(), "uncaught: $uncaught")
        assertTrue(delivered.isEmpty())
    }
}
