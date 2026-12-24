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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The announcement, details and Copy of a passkey sign-in QR (`FIDO:/` and digits). Sample digits only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasskeySignInResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources
    private val passkey = ScannedContent.PasskeySignIn
    private val raw = "FIDO:/0123456789012345678901234567890123456789"

    @Config(qualifiers = "es")
    @Test
    fun `the sentence says what the code is and what it is for, in Spanish`() {
        assertEquals(
            "Código de inicio de sesión con clave de paso. Sirve para entrar a una cuenta en una computadora " +
                "usando tu teléfono. Se usa una sola vez y vence en pocos minutos, código QR",
            contentDescriptionFor(resources, passkey, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the details hold only the format`() {
        assertEquals(listOf("Format: QR code"), detailLinesFor(resources, passkey, BarcodeFormatName.QR_CODE))
    }

    @Test
    fun `Copy is marked sensitive and never carries the digits`() {
        val lines = detailLinesFor(resources, passkey, BarcodeFormatName.QR_CODE)
        val copied = copyableResult(resources, contentDescriptionFor(resources, passkey, BarcodeFormatName.QR_CODE), lines, passkey, raw)

        assertTrue(copied.sensitive)
        assertFalse(copied.text.contains("FIDO") || copied.text.contains("0123456789"), copied.text)
    }
}
