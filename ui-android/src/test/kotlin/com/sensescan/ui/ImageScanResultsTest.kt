package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The results [ImageScanActivity] hands back, tested through the pure functions it uses
 * because ML Kit keeps the activity itself out of Robolectric (see `WifiConnectLaunchTest`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ImageScanResultsTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private fun backOut(outcome: ImageScanOutcome): ScanOutcome =
        parseScanOutcomeIntent(android.app.Activity.RESULT_CANCELED, imageScanBackOutIntentFor(resources, outcome))

    @Test
    fun `an unreadable image is an IMAGE_UNREADABLE error with the shown sentence`() {
        assertEquals(
            ScanOutcome.Error(ScanErrorReason.IMAGE_UNREADABLE, "Could not open the image."),
            backOut(ImageScanOutcome.FAILURE),
        )
    }

    @Test
    fun `an image with no code is a NO_CODE_FOUND error with the shown sentence`() {
        assertEquals(
            ScanOutcome.Error(ScanErrorReason.NO_CODE_FOUND, "No code found in the image."),
            backOut(ImageScanOutcome.NONE),
        )
    }

    @Test
    fun `a code that was read but not used is ReadNotUsed`() {
        assertEquals(ScanOutcome.ReadNotUsed, backOut(ImageScanOutcome.ONE))
    }

    @Test
    fun `reading and choosing among several leave the plain cancellation`() {
        assertNull(imageScanBackOutIntentFor(resources, ImageScanOutcome.READING))
        assertNull(imageScanBackOutIntentFor(resources, ImageScanOutcome.SEVERAL))
        assertEquals(ScanOutcome.Cancelled, backOut(ImageScanOutcome.READING))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the error sentences are in Spanish when the app is`() {
        assertEquals(
            ScanOutcome.Error(ScanErrorReason.IMAGE_UNREADABLE, "No se pudo abrir la imagen."),
            backOut(ImageScanOutcome.FAILURE),
        )
        assertEquals(
            ScanOutcome.Error(ScanErrorReason.NO_CODE_FOUND, "No se encontró ningún código en la imagen."),
            backOut(ImageScanOutcome.NONE),
        )
    }

    @Test
    fun `Accept and go back carries value, format, description and the link warnings`() {
        val url = "http://mercadopaago.example:8080/"
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = false, url = url)

        val result = imageScanUsedResult(resources, url, BarcodeFormatName.QR_CODE, "Link to mercadopaago.example, QR code", content)

        assertEquals(url, result.value)
        assertEquals("QR code", result.formatName)
        assertEquals("Link to mercadopaago.example, QR code", result.description)
        assertEquals(
            listOf(ScanWarningKind.NOT_HTTPS, ScanWarningKind.UNUSUAL_PORT, ScanWarningKind.LOOKALIKE_BRAND),
            result.warnings.map { it.kind },
        )
    }

    @Test
    fun `Accept and go back for plain text has no warnings`() {
        val result = imageScanUsedResult(resources, "hello", BarcodeFormatName.QR_CODE, "hello, QR code", ScannedContent.PlainText("hello"))

        assertEquals(emptyList(), result.warnings)
    }

    @Config(qualifiers = "es")
    @Test
    fun `Accept and go back names the format and the warnings in Spanish`() {
        val url = "http://mercadopaago.example:8080/"
        val content = ScannedContent.WebLink(host = "mercadopaago.example", secure = false, url = url)

        val result = imageScanUsedResult(resources, url, BarcodeFormatName.QR_CODE, null, content)

        assertEquals("Código QR", result.formatName)
        assertEquals(scanWarningsFor(resources, content), result.warnings)
        assertEquals(true, result.warnings.all { it.message.isNotBlank() })
    }
}
