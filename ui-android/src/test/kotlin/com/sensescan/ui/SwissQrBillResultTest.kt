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

/** The announcement and details of a Swiss QR-bill. It is announced only, never paid. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SwissQrBillResultTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val bill = ScannedContent.SwissQrBill(
        creditorName = "Robert Schneider AG",
        iban = "CH4431999123000889012",
        amount = "1949.75",
        currency = "CHF",
        reference = "210000000003139471430009017",
        additionalInfo = "Instruction of 03.04.2019",
    )

    @Test
    fun `the sentence names the creditor and the amount in English`() {
        assertEquals(
            "Payment request to Robert Schneider AG, for 1,949.75 Swiss francs, QR code",
            contentDescriptionFor(resources, bill, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the sentence is in Spanish`() {
        assertEquals(
            "Solicitud de pago a Robert Schneider AG, por 1.949,75 francos suizos, código QR",
            contentDescriptionFor(resources, bill, BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `a euro bill without an amount names only the creditor`() {
        assertEquals(
            "Payment request to Robert Schneider AG, QR code",
            contentDescriptionFor(resources, bill.copy(amount = null, currency = "EUR"), BarcodeFormatName.QR_CODE),
        )
    }

    @Test
    fun `the details show the creditor, IBAN, amount, grouped reference and message`() {
        assertEquals(
            listOf(
                "Format: QR code",
                "Beneficiary: Robert Schneider AG",
                "IBAN: CH44 3199 9123 0008 8901 2",
                "Amount: 1,949.75 Swiss francs",
                "Reference: 21 00000 00003 13947 14300 09017",
                "Message: Instruction of 03.04.2019",
            ),
            detailLinesFor(resources, bill, BarcodeFormatName.QR_CODE),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the details are labelled in Spanish and skip missing fields`() {
        assertEquals(
            listOf(
                "Formato: Código QR",
                "Beneficiario: Robert Schneider AG",
                "IBAN: CH44 3199 9123 0008 8901 2",
            ),
            detailLinesFor(resources, bill.copy(amount = null, reference = null, additionalInfo = null), BarcodeFormatName.QR_CODE),
        )
    }
}
