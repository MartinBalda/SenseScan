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

/** The announcement and details of an EPC payment request. It is announced only, never paid. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EpcPaymentResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val payment = ScannedContent.EpcPayment(
        beneficiary = "Red Cross Sample",
        iban = "DE89370400440532013000",
        amount = "12.34",
        currency = "EUR",
        remittance = "Invoice 42",
    )

    @Test
    fun `the sentence names the beneficiary and the amount in English`() {
        assertEquals(
            "Payment request to Red Cross Sample, for 12.34 euros, QR code",
            contentDescriptionFor(resources, payment, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals(
            "Solicitud de pago a Red Cross Sample, por 12,34 euros, código QR",
            contentDescriptionFor(resources, payment, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `without an amount only the beneficiary is named, and the IBAN is never spoken`() {
        val sentence = contentDescriptionFor(resources, payment.copy(amount = null), BarcodeFormatName.QR_CODE)

        assertEquals("Payment request to Red Cross Sample, QR code", sentence)
    }

    @Test
    fun `the details show the beneficiary, the IBAN in groups, the amount and the reference`() {
        assertEquals(
            listOf(
                "Format: QR code",
                "Beneficiary: Red Cross Sample",
                "IBAN: DE89 3704 0044 0532 0130 00",
                "Amount: 12.34 euros",
                "Reference: Invoice 42",
            ),
            detailLinesFor(resources, payment, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish`() {
        assertEquals(
            listOf(
                "Formato: Código QR",
                "Beneficiario: Red Cross Sample",
                "IBAN: DE89 3704 0044 0532 0130 00",
                "Monto: 12,34 euros",
                "Referencia: Invoice 42",
            ),
            detailLinesFor(resources, payment, BarcodeFormatName.QR_CODE),
        )
    }
}
