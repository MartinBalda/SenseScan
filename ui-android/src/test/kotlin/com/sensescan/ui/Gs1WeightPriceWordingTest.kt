package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.Gs1Decimal
import com.sensescan.guidance.content.Gs1Price
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The net weight (AI 310n) and price (AI 392n/393n) of a GS1 DataBar Expanded on weighed
 * food are spoken at the end of the product sentence and shown in the details. A price
 * without a currency code never names a currency.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Gs1WeightPriceWordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private val weighed = ScannedContent.Gs1Product(
        gtin = "09521234543213",
        bestBefore = Gs1Date(2026, 12, 15),
        netWeightKg = Gs1Decimal("000750", 3),
        price = Gs1Price(Gs1Decimal("123450", 2)),
    )

    @Config(qualifiers = "es")
    @Test
    fun `weight and price close the sentence in Spanish`() {
        assertEquals(
            "Producto, consumir preferentemente antes del 15 de diciembre de 2026, peso neto 0,750 kg, precio 1.234,50, código de barras GS1 DataBar Expanded",
            contentDescriptionFor(resources, weighed, BarcodeFormatName.GS1_DATABAR_EXPANDED),
        )
    }

    @Test
    fun `weight and price close the sentence in English`() {
        assertEquals(
            "Product, best before December 15, 2026, net weight 0.750 kg, price 1,234.50, GS1 DataBar Expanded barcode",
            contentDescriptionFor(resources, weighed, BarcodeFormatName.GS1_DATABAR_EXPANDED),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a weight with no date follows the generic product word`() {
        val product = ScannedContent.Gs1Product(gtin = "09521234543213", netWeightKg = Gs1Decimal("001250", 2))

        assertEquals("Producto, peso neto 12,50 kg, código de barras GS1 DataBar Expanded", contentDescriptionFor(resources, product, BarcodeFormatName.GS1_DATABAR_EXPANDED))
    }

    @Config(qualifiers = "es")
    @Test
    fun `a price with the Argentine currency code says pesos`() {
        val product = ScannedContent.Gs1Product(gtin = "09521234543213", price = Gs1Price(Gs1Decimal("4599", 2), currencyCode = "032"))

        assertEquals("Producto, precio 45,99 pesos, código de barras GS1 DataBar Expanded", contentDescriptionFor(resources, product, BarcodeFormatName.GS1_DATABAR_EXPANDED))
    }

    @Config(qualifiers = "es")
    @Test
    fun `weight and price are in the details in Spanish`() {
        val lines = detailLinesFor(resources, weighed, null)

        assertTrue(lines.contains("Peso neto: 0,750 kg"), lines.toString())
        assertTrue(lines.contains("Precio: 1.234,50"), lines.toString())
    }

    @Test
    fun `weight and price are in the details in English`() {
        val lines = detailLinesFor(resources, weighed, null)

        assertTrue(lines.contains("Net weight: 0.750 kg"), lines.toString())
        assertTrue(lines.contains("Price: 1,234.50"), lines.toString())
    }

    @Config(qualifiers = "es")
    @Test
    fun `a product with only a batch keeps its sentence`() {
        val product = ScannedContent.Gs1Product(gtin = "07622300123456", batch = "L2309A")

        assertEquals("Producto, lote L2309A, código de barras GS1 DataBar Expanded", contentDescriptionFor(resources, product, BarcodeFormatName.GS1_DATABAR_EXPANDED))
    }
}
