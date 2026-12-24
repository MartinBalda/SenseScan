package com.sensescan.scanner.document

import android.graphics.Bitmap
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The PDF path with a fake [PdfPages]: Robolectric cannot render a real `PdfRenderer`
 * (no native PDF engine), so the orchestration is tested here and the renderer itself is
 * left to the phone check.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfDocumentReaderTest {

    private class FakePdf(override val pageCount: Int, private val failOn: Set<Int> = emptySet()) : PdfPages {
        val rendered = mutableListOf<Bitmap>()
        var closed = false

        override fun render(index: Int): Bitmap {
            if (index in failOn) throw IllegalStateException("page $index")
            return Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).also { rendered += it }
        }

        override fun close() {
            closed = true
        }
    }

    private val pdfSource = DocumentFixtures.source(DocumentFixtures.text("%PDF"), "application/pdf")

    private fun reader(pdf: FakePdf, limits: DocumentLimits = DocumentLimits()) =
        DocumentReader(DocumentFixtures.tempDir(), pdfOpener = { pdf }, limits = limits)

    @Test
    fun `pages come in order with 1-based labels and a known total`() {
        val pdf = FakePdf(3)

        val collected = reader(pdf).collect(pdfSource)

        assertEquals<List<DocumentLocation>>(listOf(1, 2, 3).map { DocumentLocation.PdfPage(it) }, collected.locations)
        assertEquals(3, collected.total)
        assertIs<DocumentReadResult.Finished>(collected.result)
        assertTrue(pdf.closed)
    }

    @Test
    fun `every rendered bitmap is recycled after its callback`() {
        val pdf = FakePdf(2)

        reader(pdf).collect(pdfSource)

        assertTrue(pdf.rendered.all { it.isRecycled })
    }

    @Test
    fun `a pdf longer than the page limit stops with a typed limit`() {
        val pdf = FakePdf(7)

        val collected = reader(pdf, DocumentLimits(maxPages = 5)).collect(pdfSource)

        assertEquals(5, collected.locations.size)
        assertEquals(5, collected.total)
        assertEquals(DocumentLimit.Pages, assertIs<DocumentReadResult.Finished>(collected.result).limit)
    }

    @Test
    fun `a pdf within the limit reports no limit`() {
        val collected = reader(FakePdf(2)).collect(pdfSource)

        assertNull(assertIs<DocumentReadResult.Finished>(collected.result).limit)
    }

    @Test
    fun `a page that fails to render is skipped and counted`() {
        val collected = reader(FakePdf(3, failOn = setOf(1))).collect(pdfSource)

        assertEquals<List<DocumentLocation>>(listOf(1, 3).map { DocumentLocation.PdfPage(it) }, collected.locations)
        assertEquals(1, assertIs<DocumentReadResult.Finished>(collected.result).skippedImages)
    }

    @Test
    fun `password protected and corrupt pdfs map to typed failures`() {
        listOf(DocumentFailure.PasswordProtected, DocumentFailure.Unreadable).forEach { failure ->
            val reader = DocumentReader(
                DocumentFixtures.tempDir(),
                pdfOpener = { throw DocumentFailureException(failure) },
            )

            assertEquals(DocumentReadResult.Failed(failure), reader.collect(pdfSource).result)
        }
    }

    @Test
    fun `an empty pdf is unreadable`() {
        val pdf = FakePdf(0)

        assertEquals(DocumentReadResult.Failed(DocumentFailure.Unreadable), reader(pdf).collect(pdfSource).result)
        assertTrue(pdf.closed)
    }

    @Test
    fun `cancelling mid-way stops rendering and closes the renderer`() {
        val pdf = FakePdf(10)
        var cancelled = false

        val collected = reader(pdf).collect(pdfSource, isCancelled = { cancelled }) { count ->
            if (count == 3) cancelled = true
        }

        assertEquals(DocumentReadResult.Cancelled, collected.result)
        assertEquals(3, pdf.rendered.size)
        assertTrue(pdf.closed)
    }

    @Test
    fun `a pdf with form fields says so when it finishes`() {
        val source = DocumentFixtures.source(DocumentFixtures.text("%PDF-1.7 /Subtype /Widget"), "application/pdf")

        assertTrue(assertIs<DocumentReadResult.Finished>(reader(FakePdf(1)).collect(source).result).hasFormFields)
    }

    @Test
    fun `a pdf without form fields says so when it finishes`() {
        assertFalse(assertIs<DocumentReadResult.Finished>(reader(FakePdf(1)).collect(pdfSource).result).hasFormFields)
    }

    @Test
    fun `form fields beyond the file cap are not looked for`() {
        val source = DocumentFixtures.source(DocumentFixtures.text("%PDF-1.7" + " ".repeat(100) + "/AcroForm"), "application/pdf")

        val finished = assertIs<DocumentReadResult.Finished>(reader(FakePdf(1), DocumentLimits(maxFileBytes = 50)).collect(source).result)

        assertFalse(finished.hasFormFields)
    }

    @Test
    fun `a source that cannot be opened again has no form fields`() {
        val source = DocumentSource(name = null, mimeType = "application/pdf", openStream = { null })

        assertFalse(assertIs<DocumentReadResult.Finished>(reader(FakePdf(1)).collect(source).result).hasFormFields)
    }

    @Test
    fun `the render scale puts the longest page side near the target`() {
        assertEquals(2.5f, pdfRenderScale(800, 600, 2000), 0.001f)
        assertEquals(1f, pdfRenderScale(2000, 10, 2000), 0.001f)
        assertEquals(1f, pdfRenderScale(0, 0, 2000), 0.001f)
    }
}
