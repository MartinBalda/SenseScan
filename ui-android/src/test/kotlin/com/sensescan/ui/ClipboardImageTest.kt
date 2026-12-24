package com.sensescan.ui

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The clipboard entry, tested through its pure pieces because ML Kit keeps
 * [ImageScanActivity] itself out of Robolectric (see `WifiConnectLaunchTest`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ClipboardImageTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun clipOf(mime: String, vararg uris: String): ClipData {
        val description = ClipDescription("label", arrayOf(mime))
        return ClipData(description, ClipData.Item(Uri.parse(uris.first()))).also { clip ->
            uris.drop(1).forEach { clip.addItem(ClipData.Item(Uri.parse(it))) }
        }
    }

    private val imageTypes: (Uri) -> String? = { "image/png" }

    @Test
    fun `an image Uri on the clipboard is returned`() {
        val uri = clipboardImageUriOf(clipOf("image/png", "content://media/1"), imageTypes)

        assertEquals(Uri.parse("content://media/1"), uri)
    }

    @Test
    fun `no clip is no image`() {
        assertNull(clipboardImageUriOf(null, imageTypes))
    }

    @Test
    fun `text only is no image`() {
        val clip = ClipData.newPlainText("label", "hello")

        assertNull(clipboardImageUriOf(clip, imageTypes))
    }

    @Test
    fun `an http Uri is never accepted even if it claims to be an image`() {
        assertNull(clipboardImageUriOf(clipOf("image/png", "https://example.com/a.png"), imageTypes))
    }

    @Test
    fun `a content Uri that is not an image is no image`() {
        assertNull(clipboardImageUriOf(clipOf("image/png", "content://docs/1")) { "application/pdf" })
    }

    @Test
    fun `an unresolved type falls back to the clip description`() {
        assertEquals(
            Uri.parse("content://media/2"),
            clipboardImageUriOf(clipOf("image/jpeg", "content://media/2")) { null },
        )
        assertNull(clipboardImageUriOf(clipOf("text/uri-list", "content://media/2")) { null })
    }

    @Test
    fun `the first image wins when it is not the first item`() {
        val clip = clipOf("image/png", "content://docs/1", "content://media/3")
        val typeOf: (Uri) -> String? = { if (it.authority == "media") "image/png" else "application/pdf" }

        assertEquals(Uri.parse("content://media/3"), clipboardImageUriOf(clip, typeOf))
    }

    @Test
    fun `a later image is chosen over an earlier content item with an unresolved type`() {
        val clip = clipOf("image/png", "content://docs/1", "content://media/4")
        val typeOf: (Uri) -> String? = { if (it.authority == "media") "image/png" else null }

        assertEquals(Uri.parse("content://media/4"), clipboardImageUriOf(clip, typeOf))
    }

    @Test
    fun `a single item with an unresolved type and an image description is that item`() {
        assertEquals(
            Uri.parse("content://media/5"),
            clipboardImageUriOf(clipOf("image/png", "content://media/5")) { null },
        )
    }

    @Test
    fun `a mixed clip where no type resolves is no image`() {
        assertNull(clipboardImageUriOf(clipOf("image/png", "content://docs/1", "content://docs/2")) { null })
    }

    @Test
    fun `an empty paste keeps every settled outcome and only announces`() {
        listOf(ImageScanOutcome.NONE, ImageScanOutcome.FAILURE, ImageScanOutcome.SEVERAL, ImageScanOutcome.ONE)
            .forEach { assertNull(outcomeAfterEmptyPaste(it), "$it") }
    }

    @Test
    fun `an empty paste with nothing read yet shows the no clipboard image outcome`() {
        assertEquals(ImageScanOutcome.NO_CLIPBOARD_IMAGE, outcomeAfterEmptyPaste(null))
        assertEquals(ImageScanOutcome.NO_CLIPBOARD_IMAGE, outcomeAfterEmptyPaste(ImageScanOutcome.READING))
        assertEquals(ImageScanOutcome.NO_CLIPBOARD_IMAGE, outcomeAfterEmptyPaste(ImageScanOutcome.NO_CLIPBOARD_IMAGE))
    }

    @Test
    fun `an armed gate reads once on the first focus gain and never at create`() {
        val gate = ClipboardReadGate(armed = true)

        assertTrue(gate.isArmed)
        assertFalse(gate.shouldReadOnFocus(hasFocus = false))
        assertTrue(gate.shouldReadOnFocus(hasFocus = true))
        assertFalse(gate.shouldReadOnFocus(hasFocus = true))
        assertFalse(gate.isArmed)
    }

    @Test
    fun `an unarmed gate never reads`() {
        assertFalse(ClipboardReadGate(armed = false).shouldReadOnFocus(hasFocus = true))
    }

    @Test
    fun `with no image on the clipboard backing out is a plain cancellation, not an error`() {
        val outcome = parseScanOutcomeIntent(
            Activity.RESULT_CANCELED,
            imageScanBackOutIntentFor(context.resources, ImageScanOutcome.NO_CLIPBOARD_IMAGE),
        )

        assertEquals(ScanOutcome.Cancelled, outcome)
    }

    @Test
    fun `the clipboard intent opens the image screen in clipboard mode`() {
        val intent = ImageScanActivity.intentForClipboardImage(context)

        assertEquals(ImageScanActivity::class.java.name, intent.component?.className)
        assertTrue(intent.getBooleanExtra("com.sensescan.ui.EXTRA_IMAGE_SCAN_CLIPBOARD_MODE", false))
    }

    @Test
    fun `the clipboard contract launches that intent and parses like the image contract`() {
        val contract = ClipboardImageScanContract()

        assertTrue(
            contract.createIntent(context, Unit)
                .getBooleanExtra("com.sensescan.ui.EXTRA_IMAGE_SCAN_CLIPBOARD_MODE", false),
        )
        assertEquals(ScanOutcome.Cancelled, contract.parseResult(Activity.RESULT_CANCELED, null))
    }
}
