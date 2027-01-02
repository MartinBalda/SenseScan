package com.sensescan.ui.links

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PdfDownloadTest {

    private val dir: File = Files.createTempDirectory("pdf-download-test").toFile()
    private val pdfBytes = "%PDF-1.7\nbody".toByteArray()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun source(bytes: ByteArray, declared: Long? = bytes.size.toLong()) =
        PdfSource { PdfStream(declared, ByteArrayInputStream(bytes)) }

    private fun download(source: PdfSource, url: String = "https://a.example/p.pdf", max: Long = 1024, cancelled: () -> Boolean = { false }) =
        downloadPdf(source, url, dir, max, cancelled)

    private fun assertNoFiles() = assertTrue(dir.walkBottomUp().none { it.isFile }, "left files: ${dir.walkBottomUp().toList()}")

    @Test
    fun `a pdf is saved whole under a name taken from the address`() {
        val result = download(source(pdfBytes), "https://a.example/docs/Prospecto%20de%20uso.pdf?x=1")

        val file = (result as PdfDownloadResult.Done).file
        assertEquals(dir, file.parentFile!!.parentFile)
        assertEquals("Prospecto_de_uso.pdf", file.name)
        assertContentEquals(pdfBytes, file.readBytes())
    }

    @Test
    fun `an address without a usable name gets a plain name ending in pdf`() {
        val bare = (download(source(pdfBytes), "https://a.example/") as PdfDownloadResult.Done).file
        val noExtension = (download(source(pdfBytes), "https://a.example/download") as PdfDownloadResult.Done).file

        assertEquals("document.pdf", bare.name)
        assertEquals("download.pdf", noExtension.name)
    }

    @Test
    fun `each download gets its own folder so a reader still open on an earlier one keeps its file`() {
        val first = (download(source(pdfBytes)) as PdfDownloadResult.Done).file
        val second = (download(source(pdfBytes)) as PdfDownloadResult.Done).file

        assertTrue(first.isFile && second.isFile)
        assertTrue(first.parentFile != second.parentFile)
        assertEquals(first.name, second.name)
    }

    @Test
    fun `only downloads older than a day are pruned, never the one just made`() {
        val old = File(dir, "old").apply {
            mkdirs()
            File(this, "a.pdf").writeBytes(pdfBytes)
        }
        val recent = File(dir, "recent").apply {
            mkdirs()
            File(this, "b.pdf").writeBytes(pdfBytes)
        }
        val now = System.currentTimeMillis()
        old.setLastModified(now - 2 * 24 * 60 * 60 * 1000L)
        File(old, "a.pdf").setLastModified(now - 2 * 24 * 60 * 60 * 1000L)
        recent.setLastModified(now - 60 * 60 * 1000L)

        val done = downloadPdf(source(pdfBytes), "https://a.example/p.pdf", dir, 1024, { false }) as PdfDownloadResult.Done

        assertFalse(old.exists())
        assertTrue(recent.exists())
        assertTrue(done.file.isFile)
    }

    @Test
    fun `a download cancelled before it starts never opens the connection`() {
        var opened = false

        val result = download(
            PdfSource {
                opened = true
                PdfStream(null, ByteArrayInputStream(pdfBytes))
            },
            cancelled = { true }
        )

        assertEquals(PdfDownloadResult.Cancelled, result)
        assertFalse(opened)
    }

    @Test
    fun `a download cancelled while connecting is abandoned before any byte is read`() {
        var cancelNow = false
        var closed = false
        val stream = object : ByteArrayInputStream(pdfBytes) {
            override fun close() {
                closed = true
            }
        }

        val result = download(
            PdfSource {
                cancelNow = true
                PdfStream(null, stream)
            },
            cancelled = { cancelNow }
        )

        assertEquals(PdfDownloadResult.Cancelled, result)
        assertTrue(closed)
        assertTrue(dir.walkBottomUp().none { it.isFile })
    }

    @Test
    fun `a declared size over the cap is refused before reading anything`() {
        var opened = false
        val result = download(PdfSource { PdfStream(2048, ByteArrayInputStream(pdfBytes)).also { opened = true } }, max = 1024)

        assertEquals(PdfDownloadResult.TooLarge, result)
        assertTrue(opened)
        assertNoFiles()
    }

    @Test
    fun `a stream that grows past the cap is refused and its partial file removed`() {
        val big = "%PDF-".toByteArray() + ByteArray(5000)

        val result = download(source(big, declared = null), max = 1024)

        assertEquals(PdfDownloadResult.TooLarge, result)
        assertNoFiles()
    }

    @Test
    fun `a body that is not a pdf fails`() {
        val result = download(source("<html>nope</html>".toByteArray()))

        assertEquals(PdfDownloadResult.Failed, result)
        assertNoFiles()
    }

    @Test
    fun `a connection failure while opening or reading fails and leaves no file`() {
        val opening = download(PdfSource { throw IOException("down") })
        val reading = download(
            PdfSource {
                PdfStream(
                    null,
                    object : InputStream() {
                        private var sent = false

                        override fun read(): Int = if (!sent) {
                            sent = true
                            '%'.code
                        } else {
                            throw IOException("reset")
                        }
                    }
                )
            },
        )

        assertEquals(PdfDownloadResult.Failed, opening)
        assertEquals(PdfDownloadResult.Failed, reading)
        assertNoFiles()
    }

    @Test
    fun `cancelling stops the copy and removes the partial file`() {
        var reads = 0
        val result = download(source(pdfBytes), cancelled = { reads++ > 0 })

        assertEquals(PdfDownloadResult.Cancelled, result)
        assertNoFiles()
    }
}
