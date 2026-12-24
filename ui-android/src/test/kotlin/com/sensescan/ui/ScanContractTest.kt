package com.sensescan.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseScanResultIntent] and [parseScanOutcomeIntent] are the one shared place
 * [ScanContract], [ImageScanContract], [ScanOutcomeContract] and [ImageScanOutcomeContract]
 * all parse an activity result through (see [ScanContract]'s own KDoc) -- a real
 * `android.content.Intent` under Robolectric exercises the exact extras a device
 * would carry, rather than a hand-rolled fake.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScanContractTest {

    // -- parseScanResultIntent -----------------------------------------------------------

    @Test
    fun `parses value, format and description on RESULT_OK`() {
        val result = ScanResult(value = "https://example.com", formatName = "QR code", description = "Link to example.com, QR code")

        val parsed = parseScanResultIntent(Activity.RESULT_OK, ScanContract.resultIntent(result))

        assertEquals(result, parsed)
    }

    @Test
    fun `parses a result with no description extra at all, backward compatible`() {
        val intent = Intent()
            .putExtra(ScanContract.EXTRA_VALUE, "12345")
            .putExtra(ScanContract.EXTRA_FORMAT_NAME, "EAN-13 barcode")

        val parsed = parseScanResultIntent(Activity.RESULT_OK, intent)

        assertEquals(ScanResult("12345", "EAN-13 barcode", description = null), parsed)
    }

    @Test
    fun `is null when the value extra is missing, even on RESULT_OK`() {
        val intent = Intent().putExtra(ScanContract.EXTRA_FORMAT_NAME, "QR code")

        assertNull(parseScanResultIntent(Activity.RESULT_OK, intent))
    }

    @Test
    fun `is null when the format extra is missing, even on RESULT_OK`() {
        val intent = Intent().putExtra(ScanContract.EXTRA_VALUE, "12345")

        assertNull(parseScanResultIntent(Activity.RESULT_OK, intent))
    }

    @Test
    fun `is null on a plain RESULT_CANCELED`() {
        assertNull(parseScanResultIntent(Activity.RESULT_CANCELED, Intent()))
    }

    @Test
    fun `is null when the intent itself is null`() {
        assertNull(parseScanResultIntent(Activity.RESULT_OK, null))
    }

    // -- parseScanOutcomeIntent ------------------------------------------------------------

    @Test
    fun `outcome is Used when a confirmed value is present`() {
        val result = ScanResult("v", "QR code", "d")

        val outcome = parseScanOutcomeIntent(Activity.RESULT_OK, ScanContract.resultIntent(result))

        assertEquals(ScanOutcome.Used(result), outcome)
    }

    @Test
    fun `outcome is ReadNotUsed when a code was read but the caller backed out without confirming`() {
        val intent = Intent().putExtra(ScanContract.EXTRA_READ_NOT_USED, true)

        val outcome = parseScanOutcomeIntent(Activity.RESULT_CANCELED, intent)

        assertEquals(ScanOutcome.ReadNotUsed, outcome)
    }

    @Test
    fun `outcome is Cancelled on a plain cancellation with no read at all`() {
        assertEquals(ScanOutcome.Cancelled, parseScanOutcomeIntent(Activity.RESULT_CANCELED, Intent()))
    }

    @Test
    fun `outcome is Cancelled when the intent itself is null`() {
        assertEquals(ScanOutcome.Cancelled, parseScanOutcomeIntent(Activity.RESULT_CANCELED, null))
    }

    @Test
    fun `outcome is Cancelled, not ReadNotUsed, when the read-not-used extra is explicitly false`() {
        val intent = Intent().putExtra(ScanContract.EXTRA_READ_NOT_USED, false)

        assertEquals(ScanOutcome.Cancelled, parseScanOutcomeIntent(Activity.RESULT_CANCELED, intent))
    }

    // -- Warnings ride inside the successful result ------------------------------------

    @Test
    fun `warnings round-trip through the result intent in order`() {
        val result = ScanResult(
            value = "https://mercadopaago.example/",
            formatName = "QR code",
            description = "Link to mercadopaago.example, QR code",
            warnings = listOf(
                ScanWarning(ScanWarningKind.NOT_HTTPS, "It does not use a secure connection."),
                ScanWarning(ScanWarningKind.LOOKALIKE_BRAND, "Its name looks like Mercado Pago, but it is not its official site."),
            ),
        )

        val parsed = parseScanResultIntent(Activity.RESULT_OK, ScanContract.resultIntent(result))

        assertEquals(result, parsed)
    }

    @Test
    fun `a result without any warning extras parses with no warnings, backward compatible`() {
        val intent = Intent()
            .putExtra(ScanContract.EXTRA_VALUE, "12345")
            .putExtra(ScanContract.EXTRA_FORMAT_NAME, "EAN-13 barcode")
            .putExtra(ScanContract.EXTRA_DESCRIPTION, "12345, EAN-13 barcode")

        val parsed = parseScanResultIntent(Activity.RESULT_OK, intent)

        assertEquals(emptyList(), parsed?.warnings)
    }

    @Test
    fun `a result with no warnings round-trips as an empty list`() {
        val result = ScanResult("v", "QR code", "d")

        assertEquals(result, parseScanResultIntent(Activity.RESULT_OK, ScanContract.resultIntent(result)))
    }

    @Test
    fun `a warning whose kind this version does not know is skipped, the rest are kept`() {
        val intent = ScanContract.resultIntent(
            ScanResult("v", "QR code", "d", listOf(ScanWarning(ScanWarningKind.PUNYCODE, "p"))),
        )
        intent.putExtra(ScanContract.EXTRA_WARNING_KINDS, arrayOf("FROM_THE_FUTURE", "PUNYCODE"))
        intent.putExtra(ScanContract.EXTRA_WARNING_MESSAGES, arrayOf("future", "p"))

        val parsed = parseScanResultIntent(Activity.RESULT_OK, intent)

        assertEquals(listOf(ScanWarning(ScanWarningKind.PUNYCODE, "p")), parsed?.warnings)
    }

    @Test
    fun `a kind without a matching message is kept with an empty message`() {
        val intent = ScanContract.resultIntent(ScanResult("v", "QR code", "d"))
        intent.putExtra(ScanContract.EXTRA_WARNING_KINDS, arrayOf("NOT_HTTPS", "PUNYCODE"))
        intent.putExtra(ScanContract.EXTRA_WARNING_MESSAGES, arrayOf("not secure"))

        val parsed = parseScanResultIntent(Activity.RESULT_OK, intent)

        assertEquals(
            listOf(ScanWarning(ScanWarningKind.NOT_HTTPS, "not secure"), ScanWarning(ScanWarningKind.PUNYCODE, "")),
            parsed?.warnings,
        )
    }

    @Test
    fun `kinds without any messages array are all kept with empty messages`() {
        val intent = Intent()
            .putExtra(ScanContract.EXTRA_VALUE, "v")
            .putExtra(ScanContract.EXTRA_FORMAT_NAME, "QR code")
            .putExtra(ScanContract.EXTRA_WARNING_KINDS, arrayOf("NOT_HTTPS", "PUNYCODE"))

        val parsed = parseScanResultIntent(Activity.RESULT_OK, intent)

        assertEquals(
            listOf(ScanWarning(ScanWarningKind.NOT_HTTPS, ""), ScanWarning(ScanWarningKind.PUNYCODE, "")),
            parsed?.warnings,
        )
    }

    @Test
    fun `messages beyond the kinds are ignored`() {
        val intent = ScanContract.resultIntent(ScanResult("v", "QR code", "d"))
        intent.putExtra(ScanContract.EXTRA_WARNING_KINDS, arrayOf("PUNYCODE"))
        intent.putExtra(ScanContract.EXTRA_WARNING_MESSAGES, arrayOf("p", "orphan"))

        val parsed = parseScanResultIntent(Activity.RESULT_OK, intent)

        assertEquals(listOf(ScanWarning(ScanWarningKind.PUNYCODE, "p")), parsed?.warnings)
    }

    // -- Errors -----------------------------------------------------------------------------

    @Test
    fun `every error reason round-trips as ScanOutcome Error`() {
        ScanErrorReason.values().forEach { reason ->
            val intent = ScanContract.errorIntent(reason, "message for ${reason.name}")

            val outcome = parseScanOutcomeIntent(Activity.RESULT_CANCELED, intent)

            assertEquals(ScanOutcome.Error(reason, "message for ${reason.name}"), outcome)
        }
    }

    @Test
    fun `an error reason this version does not know parses as Cancelled`() {
        val intent = Intent()
            .putExtra(ScanContract.EXTRA_ERROR_REASON, "FROM_THE_FUTURE")
            .putExtra(ScanContract.EXTRA_ERROR_MESSAGE, "future")

        assertEquals(ScanOutcome.Cancelled, parseScanOutcomeIntent(Activity.RESULT_CANCELED, intent))
    }

    @Test
    fun `the value-only parser returns null on an error, as before`() {
        val intent = ScanContract.errorIntent(ScanErrorReason.NO_CODE_FOUND, "No code found in the image.")

        assertNull(parseScanResultIntent(Activity.RESULT_CANCELED, intent))
    }

    @Test
    fun `ScanContract and ImageScanContract return null on an error`() {
        val intent = ScanContract.errorIntent(ScanErrorReason.CAMERA_PERMISSION_DENIED, "denied")

        assertNull(ScanContract().parseResult(Activity.RESULT_CANCELED, intent))
        assertNull(ImageScanContract().parseResult(Activity.RESULT_CANCELED, intent))
    }

    @Test
    fun `the outcome contracts return the error`() {
        val intent = ScanContract.errorIntent(ScanErrorReason.IMAGE_UNREADABLE, "Could not open the image.")
        val expected = ScanOutcome.Error(ScanErrorReason.IMAGE_UNREADABLE, "Could not open the image.")

        assertEquals(expected, ScanOutcomeContract().parseResult(Activity.RESULT_CANCELED, intent))
        assertEquals(expected, ImageScanOutcomeContract().parseResult(Activity.RESULT_CANCELED, intent))
    }

    @Test
    fun `a used result still wins over stray error extras`() {
        val intent = ScanContract.resultIntent(ScanResult("v", "QR code", "d"))
            .putExtra(ScanContract.EXTRA_ERROR_REASON, ScanErrorReason.NO_CAMERA.name)

        assertEquals(ScanOutcome.Used(ScanResult("v", "QR code", "d")), parseScanOutcomeIntent(Activity.RESULT_OK, intent))
    }

    // -- Contracts wire the same activity and the same parsing --------------------------

    @Test
    fun `ScanContract and ImageScanContract each target their own activity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val scanIntent = ScanContract().createIntent(context, Unit)
        val imageIntent = ImageScanContract().createIntent(context, Unit)

        assertEquals(ScanActivity::class.java.name, scanIntent.component?.className)
        assertEquals(ImageScanActivity::class.java.name, imageIntent.component?.className)
    }

    @Test
    fun `ScanOutcomeContract and ImageScanOutcomeContract target the same activities as their plain counterparts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertEquals(ScanActivity::class.java.name, ScanOutcomeContract().createIntent(context, Unit).component?.className)
        assertEquals(ImageScanActivity::class.java.name, ImageScanOutcomeContract().createIntent(context, Unit).component?.className)
    }

    @Test
    fun `ScanOutcomeContract and ImageScanOutcomeContract parse the outcome, not the plain nullable result`() {
        val result = ScanResult("v", "QR code", "d")
        val intent = ScanContract.resultIntent(result)

        assertEquals(ScanOutcome.Used(result), ScanOutcomeContract().parseResult(Activity.RESULT_OK, intent))
        assertEquals(ScanOutcome.Used(result), ImageScanOutcomeContract().parseResult(Activity.RESULT_OK, intent))
    }

    // -- ImageScanActivity.intentForSharedImage ------------------------------------------

    @Test
    fun `intentForSharedImage carries the image uri, shared mode, the image count and a read grant`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri: Uri = "content://com.example.provider/image/1".toUri()

        val intent = ImageScanActivity.intentForSharedImage(context, uri, sharedImageCount = 3)

        assertEquals(ImageScanActivity::class.java.name, intent.component?.className)
        assertEquals(uri, IntentCompat.getParcelableExtra(intent, ImageScanActivity.EXTRA_IMAGE_URI, Uri::class.java))
        assertTrue(intent.getBooleanExtra(ImageScanActivity.EXTRA_SHARED_MODE, false))
        assertEquals(3, intent.getIntExtra(ImageScanActivity.EXTRA_SHARED_IMAGE_COUNT, 1))
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(uri, intent.clipData?.getItemAt(0)?.uri)
    }

    @Test
    fun `intentForSharedImage defaults to a shared count of one`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri: Uri = "content://com.example.provider/image/1".toUri()

        val intent = ImageScanActivity.intentForSharedImage(context, uri)

        assertEquals(1, intent.getIntExtra(ImageScanActivity.EXTRA_SHARED_IMAGE_COUNT, -1))
    }
}
