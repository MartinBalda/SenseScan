package com.sensescan.ui.lookup

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [productLookupSpokenText] (pure, no resources) and [productLookupDetailLines] /
 * [productLookupSpokenTextFor] (resource-backed, real `values`/`values-es` strings under
 * Robolectric -- same technique as `ScannedContentWordingTest`) for all three
 * [ProductLookupResult] outcomes, in both languages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProductLookupWordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    // -- productLookupSpokenText: joining and brand de-duplication -------------------

    @Test
    fun `name, brand and quantity join with commas when the brand is not redundant`() {
        assertEquals(
            "Sprite Zero, Coca-Cola, 2.25 L",
            productLookupSpokenText(name = "Sprite Zero", brand = "Coca-Cola", quantity = "2.25 L"),
        )
    }

    @Test
    fun `an identical name and brand are not repeated`() {
        assertEquals(
            "Coca-Cola, 2.25 L",
            productLookupSpokenText(name = "Coca-Cola", brand = "Coca-Cola", quantity = "2.25 L"),
        )
    }

    @Test
    fun `a brand already contained in the name, ignoring case and punctuation, is not repeated`() {
        assertEquals(
            "coca cola, 2.25 L",
            productLookupSpokenText(name = "coca cola", brand = "Coca-Cola", quantity = "2.25 L"),
        )
    }

    @Test
    fun `a name-only result speaks only the name`() {
        assertEquals("Sparkling Water", productLookupSpokenText(name = "Sparkling Water", brand = null, quantity = null))
    }

    @Test
    fun `a brand-only result speaks only the brand`() {
        assertEquals("GenericCo", productLookupSpokenText(name = null, brand = "GenericCo", quantity = null))
    }

    @Test
    fun `a missing quantity is simply left out`() {
        assertEquals("Sprite Zero, Coca-Cola", productLookupSpokenText(name = "Sprite Zero", brand = "Coca-Cola", quantity = null))
    }

    // -- English --------------------------------------------------------------------

    @Test
    fun `found detail lines add product, brand, quantity and the source in English`() {
        val found = ProductLookupResult.Found(name = "Sprite Zero", brand = "Coca-Cola", quantity = "2.25 L")
        assertEquals(
            listOf("Product: Sprite Zero", "Brand: Coca-Cola", "Quantity: 2.25 L", "Source: Open Food Facts"),
            productLookupDetailLines(resources, found),
        )
    }

    @Test
    fun `a partial found result skips the missing fields but keeps the source line in English`() {
        val found = ProductLookupResult.Found(name = "Sparkling Water", brand = null, quantity = null)
        assertEquals(
            listOf("Product: Sparkling Water", "Source: Open Food Facts"),
            productLookupDetailLines(resources, found),
        )
    }

    @Test
    fun `a found product without a name says so, then its brand, quantity and source`() {
        val found = ProductLookupResult.Found(name = null, brand = "Dove", quantity = "500 g")
        assertEquals(
            listOf(
                "The database has this product, but without a name",
                "Brand: Dove",
                "Quantity: 500 g",
                "Source: Open Food Facts",
            ),
            productLookupDetailLines(resources, found),
        )
        assertEquals(
            "The database has this product, but without a name. Dove, 500 g",
            productLookupSpokenTextFor(resources, found),
        )
    }

    @Test
    fun `a found product with nothing but its code says it has no name and names the database`() {
        val found = ProductLookupResult.Found(name = " ", brand = null, quantity = null, productType = ProductType.PET_FOOD)
        assertEquals(
            listOf("The database has this product, but without a name", "Source: Open Pet Food Facts"),
            productLookupDetailLines(resources, found),
        )
        assertEquals("The database has this product, but without a name", productLookupSpokenTextFor(resources, found))
    }

    @Test
    fun `a found product with a name never carries the no-name line`() {
        val found = ProductLookupResult.Found(name = "Sprite Zero", brand = null, quantity = "2 L")
        assertEquals(false, productLookupDetailLines(resources, found).any { it.contains("without a name") })
        assertEquals("Sprite Zero, 2 L", productLookupSpokenTextFor(resources, found))
    }

    @Config(qualifiers = "es")
    @Test
    fun `a found product without a name reads in Spanish`() {
        val found = ProductLookupResult.Found(name = null, brand = null, quantity = "500 g")
        assertEquals(
            listOf("La base tiene este producto, pero sin nombre", "Cantidad: 500 g", "Fuente: Open Food Facts"),
            productLookupDetailLines(resources, found),
        )
        assertEquals("La base tiene este producto, pero sin nombre. 500 g", productLookupSpokenTextFor(resources, found))
    }

    @Test
    fun `not found details and spoken text read the same sentence in English`() {
        assertEquals(listOf("Product not found."), productLookupDetailLines(resources, ProductLookupResult.NotFound))
        assertEquals("Product not found.", productLookupSpokenTextFor(resources, ProductLookupResult.NotFound))
    }

    @Test
    fun `no connection details and spoken text read the same sentence in English`() {
        assertEquals(
            listOf("No internet connection, the product could not be looked up."),
            productLookupDetailLines(resources, ProductLookupResult.NoConnection),
        )
        assertEquals(
            "No internet connection, the product could not be looked up.",
            productLookupSpokenTextFor(resources, ProductLookupResult.NoConnection),
        )
    }

    @Test
    fun `service unavailable details and spoken text read the same sentence in English`() {
        val sentence = "The product database did not respond. Try again in a moment."
        assertEquals(listOf(sentence), productLookupDetailLines(resources, ProductLookupResult.ServiceUnavailable))
        assertEquals(sentence, productLookupSpokenTextFor(resources, ProductLookupResult.ServiceUnavailable))
    }

    // -- Spanish ----------------------------------------------------------------------

    @Config(qualifiers = "es")
    @Test
    fun `found detail lines are labelled in Spanish`() {
        val found = ProductLookupResult.Found(name = "Sprite Zero", brand = "Coca-Cola", quantity = "2,25 L")
        assertEquals(
            listOf("Producto: Sprite Zero", "Marca: Coca-Cola", "Cantidad: 2,25 L", "Fuente: Open Food Facts"),
            productLookupDetailLines(resources, found),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `not found reads in Spanish`() {
        assertEquals(listOf("No se encontró el producto."), productLookupDetailLines(resources, ProductLookupResult.NotFound))
        assertEquals("No se encontró el producto.", productLookupSpokenTextFor(resources, ProductLookupResult.NotFound))
    }

    @Config(qualifiers = "es")
    @Test
    fun `no connection reads in Spanish`() {
        assertEquals(
            listOf("Sin conexión a internet, no se pudo buscar el producto."),
            productLookupDetailLines(resources, ProductLookupResult.NoConnection),
        )
        assertEquals(
            "Sin conexión a internet, no se pudo buscar el producto.",
            productLookupSpokenTextFor(resources, ProductLookupResult.NoConnection),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `service unavailable reads in Spanish`() {
        val sentence = "La base de productos no respondió. Intenta de nuevo en un momento."
        assertEquals(listOf(sentence), productLookupDetailLines(resources, ProductLookupResult.ServiceUnavailable))
        assertEquals(sentence, productLookupSpokenTextFor(resources, ProductLookupResult.ServiceUnavailable))
    }

    @Test
    fun `the source line names the real database for each product type in both languages`() {
        val es = resources.configuration.let { android.content.res.Configuration(it).apply { setLocale(java.util.Locale("es")) } }
        val esResources = androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>()
            .createConfigurationContext(es).resources
        mapOf(
            ProductType.FOOD to "Open Food Facts",
            ProductType.BEAUTY to "Open Beauty Facts",
            ProductType.PET_FOOD to "Open Pet Food Facts",
            ProductType.PRODUCT to "Open Products Facts",
        ).forEach { (type, database) ->
            val found = ProductLookupResult.Found(name = "X", brand = null, quantity = null, productType = type)
            assertEquals("Source: $database", productLookupDetailLines(resources, found).last())
            assertEquals("Fuente: $database", productLookupDetailLines(esResources, found).last())
        }
    }
}
