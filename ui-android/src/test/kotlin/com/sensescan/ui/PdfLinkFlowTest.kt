package com.sensescan.ui

import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.ui.links.LinkTarget
import com.sensescan.ui.links.MAX_PDF_BYTES
import com.sensescan.ui.links.PdfSource
import com.sensescan.ui.links.PdfStream
import com.sensescan.ui.links.authorityOf
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * The PDF flow behind "Open" in the open-link dialog: a modal dialog with a heading title and a
 * visible, announced status line; browser as today for anything that is not a PDF; a download
 * handed to the PDF reader through the FileProvider; and the fallbacks when it cannot.
 * [ImageScanActivity] hosts the dialogs, as in the other activity tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class PdfLinkFlowTest {

    private val url = "https://s.example/abc"
    private val pdfUrl = "https://files.example/docs/prospecto.pdf"
    private val pdfBytes = "%PDF-1.7\nbody".toByteArray()

    private fun host(): ImageScanActivity {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        return Robolectric.buildActivity(ImageScanActivity::class.java).create().start().resume().get().also {
            // The screen asks for the image picker when it opens; only what the flow starts matters here.
            while (shadowOf(it).nextStartedActivity != null) Unit
        }
    }

    private class Harness(
        val activity: ImageScanActivity,
        target: LinkTarget,
        source: PdfSource,
        saver: (File) -> Boolean = { true },
    ) {
        val browserOpened = mutableListOf<String>()
        val probed = mutableListOf<String>()

        /** Runs inside the probe, i.e. while the background work is in flight. */
        var duringProbe: () -> Unit = {}
        val work = mutableListOf<Runnable>()
        val flow = PdfLinkFlow(
            activity = activity,
            openInBrowser = { browserOpened.add(it) },
            probe = {
                probed.add(it)
                duringProbe()
                target
            },
            source = source,
            // Robolectric cannot map this machine's cache path (non-ASCII user folder) through FileProvider.
            contentUriFor = { file -> Uri.parse("content://${authorityOf(activity)}/sensescan_pdf/${file.name}") },
            saveToDownloads = saver,
            backgroundExecutor = Executor { it.run() },
            mainThreadPoster = { work.add(it) },
        )

        /** Runs only the oldest queued main-thread task, to look at the screen between steps. */
        fun step() {
            work.removeAt(0).run()
        }

        /** Runs everything queued for the main thread, including what that work queues in turn. */
        fun settle() {
            while (work.isNotEmpty()) {
                val pending = work.toList()
                work.clear()
                pending.forEach { it.run() }
            }
        }
    }

    private fun pdfSource(bytes: ByteArray = pdfBytes, declared: Long? = bytes.size.toLong()) =
        PdfSource { PdfStream(declared, ByteArrayInputStream(bytes)) }

    private fun dialog(): AlertDialog = ShadowDialog.getLatestDialog() as AlertDialog

    private fun AlertDialog.message() = findViewById<TextView>(android.R.id.message)!!.text.toString()

    private fun AlertDialog.title() = findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!.text.toString()

    private fun AlertDialog.visibleButtons() =
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE)
            .map { getButton(it) }
            .filter { it != null && it.visibility == View.VISIBLE }
            .map { it.text.toString() }

    private fun AlertDialog.click(label: String) {
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE)
            .map { getButton(it) }
            .first { it != null && it.visibility == View.VISIBLE && it.text.toString() == label }
            .performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun nextIntent(activity: ImageScanActivity): Intent? = shadowOf(activity).nextStartedActivity

    // -- The progress dialog ---------------------------------------------------------

    @Test
    fun `while the link is checked a modal dialog shows a heading title and a visible announced status`() {
        val h = Harness(host(), LinkTarget.Other, pdfSource())

        h.flow.open(url)

        val dialog = dialog()
        assertTrue(dialog.isShowing)
        assertEquals("Opening link", dialog.title())
        assertTrue(ViewCompat.isAccessibilityHeading(dialog.findViewById(androidx.appcompat.R.id.alertTitle)!!))
        val status = dialog.findViewById<TextView>(android.R.id.message)!!
        assertEquals("Checking the link…", status.text.toString())
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, status.accessibilityLiveRegion)
        assertEquals(listOf("Cancel"), dialog.visibleButtons())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the status is in Spanish on a Spanish screen`() {
        val h = Harness(host(), LinkTarget.Other, pdfSource())

        h.flow.open(url)

        assertEquals("Abriendo enlace", dialog().title())
        assertEquals("Revisando el enlace…", dialog().message())
    }

    // -- Not a PDF -------------------------------------------------------------------

    @Test
    fun `an unknown target closes the dialog and opens the browser as before`() {
        val h = Harness(host(), LinkTarget.Unknown, pdfSource())

        h.flow.open(url)
        h.settle()

        assertFalse(dialog().isShowing)
        assertEquals(listOf(url), h.browserOpened)
        assertEquals(listOf(url), h.probed)
    }

    @Test
    fun `another kind of target opens the browser with the original address`() {
        val h = Harness(host(), LinkTarget.Other, pdfSource())

        h.flow.open(url)
        h.settle()

        assertFalse(dialog().isShowing)
        assertEquals(listOf(url), h.browserOpened)
    }

    // -- A PDF -----------------------------------------------------------------------

    @Test
    fun `a pdf shows its title and download status, then opens the reader with a read grant`() {
        val activity = host()
        val h = Harness(activity, LinkTarget.Pdf(pdfUrl, 13L), pdfSource())

        h.flow.open(url)
        h.step()
        assertEquals("PDF document", dialog().title())
        assertEquals("The link leads to a PDF document. Downloading…", dialog().message())

        h.step()
        assertEquals("PDF downloaded. Opening…", dialog().message())
        assertNull(nextIntent(activity), "the reader is not started before the status is shown")

        h.settle()
        val intent = assertNotNull(nextIntent(activity))
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/pdf", intent.type)
        assertEquals("content", intent.data!!.scheme)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertFalse(dialog().isShowing, "the dialog closes when the reader starts")
        assertTrue(h.browserOpened.isEmpty())
        assertTrue(File(activity.cacheDir, "pdf").walkTopDown().any { it.isFile && it.name == "prospecto.pdf" })
    }

    @Test
    fun `a pdf over the size cap says so and offers the browser`() {
        val h = Harness(host(), LinkTarget.Pdf(pdfUrl, null), pdfSource(declared = MAX_PDF_BYTES + 1))

        h.flow.open(url)
        h.settle()

        val dialog = dialog()
        assertTrue(dialog.isShowing)
        assertEquals("PDF document", dialog.title())
        assertEquals("The PDF is too large to download here (limit ${MAX_PDF_BYTES / (1024 * 1024)} MB).", dialog.message())
        assertEquals(listOf("Open in browser", "Close"), dialog.visibleButtons().sortedByDescending { it == "Open in browser" })
        dialog.click("Open in browser")
        assertEquals(listOf(url), h.browserOpened)
    }

    @Test
    fun `a failed download says so and offers the original address in the browser`() {
        val h = Harness(host(), LinkTarget.Pdf(pdfUrl, null), PdfSource { throw IOException("down") })

        h.flow.open(url)
        h.settle()

        assertEquals("The PDF could not be downloaded.", dialog().message())
        dialog().click("Open in browser")
        assertEquals(listOf(url), h.browserOpened)
    }

    @Test
    fun `the browser control in the dialog is exposed as a link`() {
        val h = Harness(host(), LinkTarget.Pdf(pdfUrl, null), PdfSource { throw IOException("down") })

        h.flow.open(url)
        h.settle()

        val button = listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE)
            .map { dialog().getButton(it) }
            .first { it.visibility == View.VISIBLE && it.text.toString() == "Open in browser" }
        val info = androidx.core.view.accessibility.AccessibilityNodeInfoCompat.wrap(button.createAccessibilityNodeInfo())
        assertEquals("Link", info.roleDescription)
    }

    // -- No PDF reader ---------------------------------------------------------------

    private fun noReaderHarness(saver: (File) -> Boolean = { true }): Harness {
        val activity = host()
        shadowOf(activity.application).checkActivities(true)
        return Harness(activity, LinkTarget.Pdf(pdfUrl, null), pdfSource(), saver)
    }

    @Test
    fun `without a pdf reader the dialog offers to save in Downloads or open the browser`() {
        val h = noReaderHarness()

        h.flow.open(url)
        h.settle()

        val dialog = dialog()
        assertEquals("There is no PDF reader app installed.", dialog.message())
        assertEquals(setOf("Save to Downloads", "Open in browser", "Close"), dialog.visibleButtons().toSet())
        assertTrue(ViewCompat.isAccessibilityHeading(dialog.findViewById(androidx.appcompat.R.id.alertTitle)!!))
    }

    @Test
    fun `saving to Downloads shows and announces the result`() {
        val saved = mutableListOf<String>()
        val h = noReaderHarness { file ->
            saved.add(file.name)
            true
        }

        h.flow.open(url)
        h.settle()
        dialog().click("Save to Downloads")
        h.settle()

        assertEquals(listOf("prospecto.pdf"), saved)
        assertEquals("PDF saved to Downloads.", dialog().message())
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, dialog().findViewById<TextView>(android.R.id.message)!!.accessibilityLiveRegion)
    }

    @Test
    fun `a failed save says so and still offers the browser`() {
        val h = noReaderHarness { false }

        h.flow.open(url)
        h.settle()
        dialog().click("Save to Downloads")
        h.settle()

        assertEquals("The PDF could not be saved to Downloads.", dialog().message())
        assertTrue("Open in browser" in dialog().visibleButtons())
        assertFalse("Save to Downloads" in dialog().visibleButtons())
    }

    @Test
    @Config(sdk = [28])
    fun `below API 29 only the browser is offered`() {
        val h = noReaderHarness()

        h.flow.open(url)
        h.settle()

        assertEquals("There is no PDF reader app installed.", dialog().message())
        assertEquals(setOf("Open in browser", "Close"), dialog().visibleButtons().toSet())
    }

    // -- Cancelling and leaving ------------------------------------------------------

    @Test
    fun `cancel closes the dialog and nothing opens afterwards`() {
        val activity = host()
        val h = Harness(activity, LinkTarget.Other, pdfSource())

        h.flow.open(url)
        dialog().click("Cancel")
        h.settle()

        assertFalse(dialog().isShowing)
        assertTrue(h.browserOpened.isEmpty())
        assertNull(nextIntent(activity))
    }

    @Test
    fun `cancel while the link is checked means no download is ever started`() {
        val activity = host()
        var opens = 0
        val h = Harness(
            activity,
            LinkTarget.Pdf(pdfUrl, null),
            PdfSource {
                opens++
                PdfStream(null, ByteArrayInputStream(pdfBytes))
            }
        )
        h.duringProbe = { h.flow.cancel() }

        h.flow.open(url)
        h.settle()

        assertEquals(0, opens)
        assertTrue(h.browserOpened.isEmpty())
        assertNull(nextIntent(activity))
        assertFalse(dialog().isShowing)
    }

    @Test
    fun `a newer open while the first link is checked stops the first download`() {
        val activity = host()
        val opened = mutableListOf<String>()
        val h = Harness(
            activity,
            LinkTarget.Pdf(pdfUrl, null),
            PdfSource {
                opened.add(it)
                PdfStream(null, ByteArrayInputStream(pdfBytes))
            }
        )
        var first = true
        h.duringProbe = {
            if (first) {
                first = false
                h.flow.open("https://two.example/")
            }
        }

        h.flow.open(url)
        h.settle()

        assertEquals(listOf(pdfUrl), opened, "only the newer open downloads")
    }

    @Test
    fun `destroying the screen closes the dialog and drops late results`() {
        val activity = host()
        val h = Harness(activity, LinkTarget.Other, pdfSource())

        h.flow.open(url)
        h.flow.destroy()
        h.settle()

        assertFalse(dialog().isShowing)
        assertTrue(h.browserOpened.isEmpty())
    }

    @Test
    fun `a second open replaces the first and only the second acts`() {
        val h = Harness(host(), LinkTarget.Other, pdfSource())

        h.flow.open("https://one.example/")
        h.flow.open("https://two.example/")
        h.settle()

        assertEquals(listOf("https://two.example/"), h.browserOpened)
    }
}
