package com.sensescan.scanner.document

import com.sensescan.scanner.document.DocumentFixtures.relationships
import com.sensescan.scanner.document.DocumentFixtures.text
import com.sensescan.scanner.document.DocumentFixtures.zip
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
private const val PPTX = "application/vnd.openxmlformats-officedocument.presentationml.presentation"
private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private const val ODT = "application/vnd.oasis.opendocument.text"
private const val ODS = "application/vnd.oasis.opendocument.spreadsheet"
private const val ODP = "application/vnd.oasis.opendocument.presentation"

/** Order, labels, mapping and limits of the OOXML and ODF image readers (JVM + Robolectric native bitmaps). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArchiveDocumentReaderTest {

    private val dir = DocumentFixtures.tempDir()
    private val png = DocumentFixtures.qrPng("A")

    private fun reader(limits: DocumentLimits = DocumentLimits()) =
        DocumentReader(cacheDir = dir, pdfOpener = { error("not a pdf") }, limits = limits)

    private fun finished(collected: Collected): DocumentReadResult.Finished =
        assertIs<DocumentReadResult.Finished>(collected.result)

    @Test
    fun `docx images come in order of appearance in the body not by file name`() {
        val bytes = zip(
            listOf(
                "word/media/image1.png" to png,
                "word/media/image2.png" to png,
                "word/media/image3.png" to png,
                "word/_rels/document.xml.rels" to relationships("rId5" to "media/image3.png", "rId6" to "media/image1.png"),
                "word/document.xml" to text("<w:document><a:blip r:embed=\"rId5\"/><a:blip r:embed=\"rId6\"/></w:document>"),
            ),
        )

        val collected = reader().collect(DocumentFixtures.source(bytes, DOCX))

        assertEquals<List<DocumentLocation>>(
            listOf(DocumentLocation.EmbeddedImage(1), DocumentLocation.EmbeddedImage(2), DocumentLocation.EmbeddedImage(3)),
            collected.locations,
        )
        assertEquals(3, collected.total)
        assertEquals(0, finished(collected).skippedImages)
        assertNull(finished(collected).limit)
    }

    @Test
    fun `pptx images are mapped to slide numbers and ordered by slide`() {
        val bytes = zip(
            listOf(
                "ppt/media/image1.png" to png,
                "ppt/media/image2.jpeg" to png,
                "ppt/media/image3.png" to png,
                "ppt/slides/_rels/slide10.xml.rels" to relationships("rId1" to "../media/image3.png"),
                "ppt/slides/_rels/slide2.xml.rels" to relationships("rId1" to "../media/image1.png", "rId2" to "../media/image2.jpeg"),
            ),
        )

        val collected = reader().collect(DocumentFixtures.source(bytes, PPTX))

        assertEquals<List<DocumentLocation>>(
            listOf(DocumentLocation.Slide(2), DocumentLocation.Slide(2), DocumentLocation.Slide(10)),
            collected.locations,
        )
    }

    @Test
    fun `xlsx images are read from xl media in natural file order`() {
        val bytes = zip(listOf("xl/media/image10.png" to png, "xl/media/image2.png" to png, "xl/worksheets/sheet1.xml" to text("<x/>")))

        val collected = reader().collect(DocumentFixtures.source(bytes, XLSX))

        assertEquals<List<DocumentLocation>>(listOf(DocumentLocation.EmbeddedImage(1), DocumentLocation.EmbeddedImage(2)), collected.locations)
    }

    @Test
    fun `odt and ods images follow their order in content xml and unreferenced ones come last`() {
        val content = text("<office:text><draw:image xlink:href=\"Pictures/b.png\"/><draw:image xlink:href=\"Pictures/a.png\"/></office:text>")
        val bytes = zip(listOf("Pictures/a.png" to png, "Pictures/b.png" to png, "Pictures/c.png" to png, "content.xml" to content))

        listOf(ODT, ODS).forEach { mime ->
            val collected = reader().collect(DocumentFixtures.source(bytes, mime))
            assertEquals<List<DocumentLocation>>(
                listOf(1, 2, 3).map { DocumentLocation.EmbeddedImage(it) },
                collected.locations,
                mime,
            )
        }
    }

    @Test
    fun `odp images are mapped to slides by draw page order`() {
        val content = text(
            "<office:presentation>" +
                "<draw:page draw:name=\"p1\"><draw:image xlink:href=\"Pictures/a.png\"/></draw:page>" +
                "<draw:page draw:name=\"p2\"></draw:page>" +
                "<draw:page draw:name=\"p3\"><draw:image xlink:href=\"Pictures/b.png\"/><draw:image xlink:href=\"Pictures/c.png\"/></draw:page>" +
                "</office:presentation>",
        )
        val bytes = zip(listOf("Pictures/c.png" to png, "Pictures/b.png" to png, "Pictures/a.png" to png, "content.xml" to content))

        val collected = reader().collect(DocumentFixtures.source(bytes, ODP))

        assertEquals<List<DocumentLocation>>(
            listOf(DocumentLocation.Slide(1), DocumentLocation.Slide(3), DocumentLocation.Slide(3)),
            collected.locations,
        )
    }

    @Test
    fun `file extension decides when the provider gives no useful mime type`() {
        val bytes = zip(listOf("word/media/image1.png" to png))

        listOf(null, "application/octet-stream").forEach { mime ->
            val collected = reader().collect(DocumentFixtures.source(bytes, mime, name = "Invoice.DOCX"))
            assertEquals(listOf<DocumentLocation>(DocumentLocation.EmbeddedImage(1)), collected.locations, "mime=$mime")
        }
    }

    @Test
    fun `emf wmf svg tiff and undecodable images are skipped silently but counted`() {
        val bytes = zip(
            listOf(
                "word/media/image1.emf" to text("x"),
                "word/media/image2.wmf" to text("x"),
                "word/media/image3.svg" to text("<svg/>"),
                "word/media/image4.tiff" to text("x"),
                "word/media/image5.png" to png,
                "word/media/image6.webp" to text("not really a webp"),
            ),
        )

        val collected = reader().collect(DocumentFixtures.source(bytes, DOCX))

        assertEquals(listOf<DocumentLocation>(DocumentLocation.EmbeddedImage(1)), collected.locations)
        assertEquals(5, finished(collected).skippedImages)
    }

    @Test
    fun `a document with only unreadable images finishes with nothing produced`() {
        val bytes = zip(listOf("word/media/image1.emf" to text("x")))

        val collected = reader().collect(DocumentFixtures.source(bytes, DOCX))

        assertTrue(collected.locations.isEmpty())
        assertEquals(1, finished(collected).skippedImages)
        assertEquals(0, finished(collected).produced)
    }

    @Test
    fun `an entry over the size cap is skipped even when it compresses to almost nothing`() {
        val big = ByteArray(5_000)
        val bytes = zip(listOf("word/media/image1.png" to big, "word/media/image2.png" to png))

        val collected = reader(DocumentLimits(maxEntryBytes = 2_000)).collect(DocumentFixtures.source(bytes, DOCX))

        assertEquals(listOf<DocumentLocation>(DocumentLocation.EmbeddedImage(2)), collected.locations)
        assertEquals(1, finished(collected).skippedImages)
    }

    @Test
    fun `the total uncompressed cap stops the read with a typed limit`() {
        val bytes = zip(listOf("word/media/image1.png" to png, "word/media/image2.png" to png, "word/media/image3.png" to png))
        val twoImages = png.size * 2L + 10

        val collected = reader(DocumentLimits(maxTotalBytes = twoImages)).collect(DocumentFixtures.source(bytes, DOCX))

        assertEquals(2, collected.locations.size)
        assertEquals(DocumentLimit.TotalSize, finished(collected).limit)
    }

    @Test
    fun `too many entries is refused before any image is read`() {
        val bytes = zip((1..20).map { "word/media/image$it.png" to png })

        val collected = reader(DocumentLimits(maxEntries = 10)).collect(DocumentFixtures.source(bytes, DOCX))

        assertEquals(DocumentReadResult.Failed(DocumentFailure.TooLarge), collected.result)
        assertTrue(collected.locations.isEmpty())
    }

    @Test
    fun `more images than the image limit stops with a typed limit`() {
        val bytes = zip((1..5).map { "word/media/image$it.png" to png })

        val collected = reader(DocumentLimits(maxImages = 3)).collect(DocumentFixtures.source(bytes, DOCX))

        assertEquals(3, collected.locations.size)
        assertEquals(DocumentLimit.Images, finished(collected).limit)
        assertEquals(3, collected.total)
    }

    @Test
    fun `entry names that climb out of the folder are inert`() {
        val bytes = zip(
            listOf(
                "word/media/../../evil.png" to png,
                "../word/media/evil2.png" to png,
                "/word/media/evil3.png" to png,
                "word/media/image1.png" to png,
            ),
        )

        val collected = reader().collect(DocumentFixtures.source(bytes, DOCX))

        assertEquals(listOf<DocumentLocation>(DocumentLocation.EmbeddedImage(1)), collected.locations)
        assertEquals(emptyList<java.io.File>(), dir.listFiles().orEmpty().toList())
    }

    @Test
    fun `a relationship target that escapes the package is ignored`() {
        val bytes = zip(
            listOf(
                "ppt/media/image1.png" to png,
                "ppt/slides/_rels/slide1.xml.rels" to relationships("rId1" to "../../../etc/image.png", "rId2" to "../media/image1.png"),
            ),
        )

        val collected = reader().collect(DocumentFixtures.source(bytes, PPTX))

        assertEquals(listOf<DocumentLocation>(DocumentLocation.Slide(1)), collected.locations)
    }

    @Test
    fun `cancelling between images stops the read and leaves no cache file`() {
        val bytes = zip((1..5).map { "word/media/image$it.png" to png })
        var cancelled = false

        val collected = reader().collect(DocumentFixtures.source(bytes, DOCX), isCancelled = { cancelled }) { count ->
            if (count == 2) cancelled = true
        }

        assertEquals(DocumentReadResult.Cancelled, collected.result)
        assertEquals(2, collected.locations.size)
        assertEquals(emptyList<java.io.File>(), dir.listFiles().orEmpty().toList())
    }

    @Test
    fun `the cache copy is removed after a normal read too`() {
        reader().collect(DocumentFixtures.source(zip(listOf("word/media/image1.png" to png)), DOCX))

        assertEquals(emptyList<java.io.File>(), dir.listFiles().orEmpty().toList())
    }

    @Test
    fun `a file that is not a zip is unreadable`() {
        val collected = reader().collect(DocumentFixtures.source(text("plain text"), DOCX))

        assertEquals(DocumentReadResult.Failed(DocumentFailure.Unreadable), collected.result)
    }

    @Test
    fun `an unknown type is unsupported`() {
        val collected = reader().collect(DocumentFixtures.source(text("x"), "text/plain", name = "a.txt"))

        assertEquals(DocumentReadResult.Failed(DocumentFailure.Unsupported), collected.result)
    }

    @Test
    fun `big embedded images are decoded within the side bound`() {
        val big = DocumentFixtures.qrPng("a much longer text ".repeat(60))
        val bytes = zip(listOf("word/media/image1.png" to big))

        val collected = reader().collect(DocumentFixtures.source(bytes, DOCX))

        assertTrue(collected.sizes.single().let { maxOf(it.first, it.second) <= DocumentLimits.MAX_SIDE })
    }

    @Test
    fun `a transparent png is flattened on white so the code stays dark on light`() {
        val bytes = zip(listOf("word/media/image1.png" to DocumentFixtures.qrPng("A", transparentBackground = true)))
        var corner = 0

        reader().read(DocumentFixtures.source(bytes, DOCX), { false }, {}) { item -> corner = item.bitmap.getPixel(0, 0) }

        assertEquals(0xFFFFFFFF.toInt(), corner)
    }

    @Test
    fun `default limits are the documented ones`() {
        assertEquals(50, DocumentLimits.MAX_PAGES)
        assertEquals(100, DocumentLimits.MAX_IMAGES)
        assertEquals(2048, DocumentLimits.MAX_SIDE)
        assertEquals(2000, DocumentLimits.PDF_RENDER_SIDE)
        assertEquals(20L * 1024 * 1024, DocumentLimits.MAX_ENTRY_BYTES)
        assertEquals(100L * 1024 * 1024, DocumentLimits.MAX_TOTAL_BYTES)
        assertEquals(DocumentLimits(DocumentLimits.MAX_PAGES, DocumentLimits.MAX_IMAGES), DocumentLimits())
    }

    @Test
    fun `two reads on the same folder never delete each other's files`() {
        val bytes = zip(listOf("word/media/image1.png" to png))
        val first = reader()
        val insideFirst = java.util.concurrent.CountDownLatch(1)
        val releaseFirst = java.util.concurrent.CountDownLatch(1)
        val filesWhileFirstIsOpen = mutableListOf<Int>()
        val worker = Thread {
            first.collect(DocumentFixtures.source(bytes, DOCX)) {
                insideFirst.countDown()
                releaseFirst.await(10, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        worker.start()
        assertTrue(insideFirst.await(10, java.util.concurrent.TimeUnit.SECONDS))

        // A newer reader (a rotation) runs to its end while the old one still holds its copy.
        reader().collect(DocumentFixtures.source(bytes, DOCX))
        filesWhileFirstIsOpen += dir.listFiles().orEmpty().size
        releaseFirst.countDown()
        worker.join(10_000)

        assertEquals(listOf(1), filesWhileFirstIsOpen)
        assertEquals(0, dir.listFiles().orEmpty().size)
    }

    @Test
    fun `the cache folder is created when it does not exist yet`() {
        val missing = java.io.File(dir, "documents")
        val collected = DocumentReader(missing, pdfOpener = { error("no") })
            .collect(DocumentFixtures.source(zip(listOf("word/media/image1.png" to png)), DOCX))

        assertEquals(1, finished(collected).produced)
        assertEquals(0, missing.listFiles().orEmpty().size)
    }
}
