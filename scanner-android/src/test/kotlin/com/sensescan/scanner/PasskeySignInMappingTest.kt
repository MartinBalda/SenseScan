package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals

/** The passkey sign-in QR a computer shows (`FIDO:/` and digits) through every scanner path. Sample digits only. */
class PasskeySignInMappingTest {

    private val code = "FIDO:/0123456789012345678901234567890123456789"

    @Test
    fun `a passkey sign-in code is recognized on every path`() {
        assertEquals(ScannedContent.PasskeySignIn, scannedContentOf(code, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = code)))
        assertEquals(ScannedContent.PasskeySignIn, scannedContentOf(code, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)))
        assertEquals(ScannedContent.PasskeySignIn, scannedContentFromZxingText(code))
        assertEquals(ScannedContent.PasskeySignIn, scannedContentForRestored(code, BarcodeFormatName.QR_CODE))
    }
}
