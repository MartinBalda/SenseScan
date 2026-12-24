package com.sensescan.ui.lookup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.contentDescriptionFor
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The product's name, when known, replaces the generic product word in the top sentence. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class ProductNameSentenceTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val ean = ScannedContent.ProductNumber("7790895000997")
    private val gs1 = ScannedContent.Gs1Product(
        gtin = "07790895000997",
        expiry = Gs1Date(2099, 8, 31),
        batch = "L2309A",
    )

    @Test
    fun `a barcode number is replaced by the name`() {
        assertEquals(
            "Coca-Cola original 500, EAN-13 barcode",
            contentDescriptionFor(resources, ean, BarcodeFormatName.EAN_13, "Coca-Cola original 500"),
        )
        assertEquals("7790895000997, EAN-13 barcode", contentDescriptionFor(resources, ean, BarcodeFormatName.EAN_13))
    }

    @Test
    fun `a GS1 product keeps its expiry, batch and format after the name`() {
        val generic = contentDescriptionFor(resources, gs1, BarcodeFormatName.DATA_MATRIX)
        val named = contentDescriptionFor(resources, gs1, BarcodeFormatName.DATA_MATRIX, "Dove soap (your label)")

        assertTrue(generic.startsWith("Product, expires"), generic)
        assertEquals(generic.replaceFirst("Product", "Dove soap (your label)"), named)
        assertTrue(named.contains("batch L2309A"), named)
    }

    @Test
    fun `a GS1 product with only a batch reads name then batch`() {
        val onlyBatch = ScannedContent.Gs1Product(gtin = "07790895000997", batch = "L1")
        assertEquals(
            "Dove soap, batch L1, Data Matrix code",
            contentDescriptionFor(resources, onlyBatch, BarcodeFormatName.DATA_MATRIX, "Dove soap"),
        )
    }

    @Test
    fun `other content ignores a name`() {
        val text = ScannedContent.PlainText("hola")
        assertEquals(
            contentDescriptionFor(resources, text, BarcodeFormatName.QR_CODE),
            contentDescriptionFor(resources, text, BarcodeFormatName.QR_CODE, "Dove soap"),
        )
    }

    @Test
    fun `only a real name is used, a brand alone is not`() {
        assertEquals("Sprite Zero", productNameFor(resources, ProductLookupResult.Found("Sprite Zero", "Coca-Cola", null)))
        assertNull(productNameFor(resources, ProductLookupResult.Found(null, "Dove", null)))
        assertNull(productNameFor(resources, ProductLookupResult.NotFound))
        assertNull(productNameFor(resources, ProductLookupResult.NoConnection))
        assertEquals("Enalapril", productNameFor(resources, ProductLookupResult.MedicineFound("Enalapril", null, null, null, null)))
        assertEquals("Jabón (your label)", productNameFor(resources, ProductLookupResult.PersonalLabel("Jabón")))
    }

    @Test
    fun `a found product carries its quantity, so the one focused sentence says it`() {
        assertEquals("Palitos salados, 100 gramos", productNameFor(resources, ProductLookupResult.Found("Palitos salados", null, "100 gramos")))
        assertEquals("Sprite Zero", productNameFor(resources, ProductLookupResult.Found("Sprite Zero", null, " ")))
    }

    @Test
    fun `a quantity already in the name is not said twice`() {
        assertEquals("Sprite Zero 500 ml", productNameFor(resources, ProductLookupResult.Found("Sprite Zero 500 ml", null, "500 ML")))
    }

    @Config(qualifiers = "es")
    @Test
    fun `in Spanish the label is marked as the owners`() {
        assertEquals("Jabón (tu etiqueta)", productNameFor(resources, ProductLookupResult.PersonalLabel("Jabón")))
    }
}
