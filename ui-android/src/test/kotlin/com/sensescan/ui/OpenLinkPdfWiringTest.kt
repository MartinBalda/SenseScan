package com.sensescan.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.ui.links.LinkTarget
import com.sensescan.ui.links.PdfSource
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * "Open" in the open-link dialog hands the confirmed address to the PDF flow, on both
 * screens; a link that is not a PDF still reaches the browser with the same intent as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class OpenLinkPdfWiringTest {

    private val link = ScannedContent.WebLink("example.org", true, "https://example.org/a")

    private fun drainStarted(activity: Activity) {
        while (shadowOf(activity).nextStartedActivity != null) Unit
    }

    private fun tapOpen() {
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals("Open", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun assertBrowserIntent(intent: Intent?) {
        requireNotNull(intent) { "the browser was not started" }
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(Uri.parse(link.url), intent.data)
        assertTrue(Intent.CATEGORY_BROWSABLE in intent.categories.orEmpty())
    }

    @Test
    fun `image screen - Open probes the link and a non pdf reaches the browser`() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().resume().get()
        drainStarted(activity)
        val probed = mutableListOf<String>()
        activity.pdfLinkFlow = PdfLinkFlow(
            activity = activity,
            openInBrowser = activity::openLinkInBrowser,
            probe = {
                probed.add(it)
                LinkTarget.Unknown
            },
            source = PdfSource { error("not used") },
            backgroundExecutor = Executor { it.run() },
        )

        activity.showOpenLinkDialog(link)
        tapOpen()

        assertEquals(listOf(link.url), probed)
        assertBrowserIntent(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun `camera screen - Open probes the link and a non pdf reaches the browser`() {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().get()
        drainStarted(activity)
        val probed = mutableListOf<String>()
        activity.pdfLinkFlow = PdfLinkFlow(
            activity = activity,
            openInBrowser = activity::openLinkInBrowser,
            probe = {
                probed.add(it)
                LinkTarget.Other
            },
            source = PdfSource { error("not used") },
            backgroundExecutor = Executor { it.run() },
        )

        activity.showOpenLinkDialog(link)
        tapOpen()

        assertEquals(listOf(link.url), probed)
        assertBrowserIntent(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun `cancelling the confirmation probes nothing`() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().start().resume().get()
        val probed = mutableListOf<String>()
        activity.pdfLinkFlow = PdfLinkFlow(
            activity = activity,
            openInBrowser = activity::openLinkInBrowser,
            probe = {
                probed.add(it)
                LinkTarget.Unknown
            },
            source = PdfSource { error("not used") },
            backgroundExecutor = Executor { it.run() },
        )

        activity.showOpenLinkDialog(link)
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEGATIVE).let { it as Button }.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(probed.isEmpty())
    }
}
