package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** The wording shared by the ARCA, EPC, Swiss QR-bill and Chilean results is pinned per currency code. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InvoiceAmountTextTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    @Test
    fun `each known currency is named in English and an unknown code follows the amount`() {
        assertEquals("12,100 pesos", invoiceAmountText(resources, "12100", "PES"))
        assertEquals("12,100 US dollars", invoiceAmountText(resources, "12100", "DOL"))
        assertEquals("12,100 euros", invoiceAmountText(resources, "12100", "EUR"))
        assertEquals("12,100 Swiss francs", invoiceAmountText(resources, "12100", "CHF"))
        assertEquals("12,100 Chilean pesos", invoiceAmountText(resources, "12100", "CLP"))
        assertEquals("12,100 060", invoiceAmountText(resources, "12100", "060"))
    }

    @Config(qualifiers = "es")
    @Test
    fun `each known currency is named in Spanish with the local decimal form`() {
        assertEquals("1.500,50 pesos", invoiceAmountText(resources, "1500.50", "PES"))
        assertEquals("1.500,50 dólares estadounidenses", invoiceAmountText(resources, "1500.50", "DOL"))
        assertEquals("1.500,50 euros", invoiceAmountText(resources, "1500.50", "EUR"))
        assertEquals("1.500,50 francos suizos", invoiceAmountText(resources, "1500.50", "CHF"))
        assertEquals("1.500,50 pesos chilenos", invoiceAmountText(resources, "1500.50", "CLP"))
        assertEquals("1.500,50 060", invoiceAmountText(resources, "1500.50", "060"))
    }

    @Test
    fun `English groups thousands, pads one decimal to two and drops zero decimals`() {
        assertEquals("1,234,567.50 pesos", invoiceAmountText(resources, "1234567.5", "PES"))
        assertEquals("999 pesos", invoiceAmountText(resources, "999", "PES"))
        assertEquals("999.90 pesos", invoiceAmountText(resources, "999.9", "PES"))
    }

    @Config(qualifiers = "es")
    @Test
    fun `Spanish groups thousands with dots`() {
        assertEquals("1.234.567,50 pesos", invoiceAmountText(resources, "1234567.5", "PES"))
        assertEquals("12.100 pesos", invoiceAmountText(resources, "12100", "PES"))
    }

    @Test
    fun `an amount that does not parse is shown as given`() {
        assertEquals("abc pesos", invoiceAmountText(resources, "abc", "PES"))
    }
}
