package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Two-step verification setup codes and Google Authenticator exports through the scanner. Sample secrets only. */
class TwoFactorMappingTest {

    private val setup = "otpauth://totp/Google:ana%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=Google"
    private val export = "otpauth-migration://offline?data=CjEKCkhlbGxvIQ%3D%3D"

    @Test
    fun `an ML Kit URL or text read of a setup code is a two-step verification code`() {
        val expected = ScannedContent.TwoFactorSetup(issuer = "Google", account = "ana@example.com", hasSecret = true)

        assertEquals(expected, scannedContentOf(setup, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = setup)))
        assertEquals(expected, scannedContentOf(setup, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
    }

    @Test
    fun `a ZXing read and a restored QR are a two-step verification code too`() {
        assertIs<ScannedContent.TwoFactorSetup>(scannedContentFromZxingText(setup))
        assertIs<ScannedContent.TwoFactorSetup>(scannedContentForRestored(setup, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `a Google Authenticator export is recognized on every path`() {
        assertEquals(ScannedContent.TwoFactorExport, scannedContentOf(export, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = export)))
        assertEquals(ScannedContent.TwoFactorExport, scannedContentOf(export, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertEquals(ScannedContent.TwoFactorExport, scannedContentFromZxingText(export))
    }

    @Test
    fun `both are logged as personal data, never as a hash and a length`() {
        assertEquals("personalData", valueDiagnostic(setup))
        assertEquals("personalData", valueDiagnostic(export))
    }
}
