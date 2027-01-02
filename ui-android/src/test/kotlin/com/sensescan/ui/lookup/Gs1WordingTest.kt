package com.sensescan.ui.lookup

import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The words and visible lines of a GS1 Argentina answer, in English and Spanish. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Gs1WordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources
    private val spanish: Resources
        get() {
            val context = ApplicationProvider.getApplicationContext<Application>()
            val configuration = Configuration(context.resources.configuration).apply { setLocale(Locale("es")) }
            return context.createConfigurationContext(configuration).resources
        }

    private val found = ProductLookupResult.Found(
        name = "Colonia caricia fresca",
        brand = "Caricia",
        quantity = "200 centimetros cubicos",
        productType = ProductType.GS1_AR,
    )
    private val licensee = ProductLookupResult.LicenseeOnly("Editorial Albatros")

    @Test
    fun `a GS1 product is spoken without repeating the brand and cites GS1 Argentina`() {
        assertEquals("Colonia caricia fresca, 200 centimetros cubicos", productLookupSpokenTextFor(resources, found))
        assertEquals(
            listOf(
                "Product: Colonia caricia fresca",
                "Brand: Caricia",
                "Quantity: 200 centimetros cubicos",
                "Source: GS1 Argentina",
            ),
            productLookupDetailLines(resources, found),
        )
        assertEquals("Fuente: GS1 Argentina", productLookupDetailLines(spanish, found).last())
    }

    @Test
    fun `a licensee-only answer says the product is not registered and names the company, spoken and shown`() {
        val english = "Product not registered. The prefix of the code corresponds to Editorial Albatros."
        assertEquals(english, productLookupSpokenTextFor(resources, licensee))
        assertEquals(listOf(english, "Source: GS1 Argentina"), productLookupDetailLines(resources, licensee))

        val es = "Producto no registrado. El prefijo del código corresponde a Editorial Albatros."
        assertEquals(es, productLookupSpokenTextFor(spanish, licensee))
        assertEquals(listOf(es, "Fuente: GS1 Argentina"), productLookupDetailLines(spanish, licensee))
    }

    @Test
    fun `a licensee-only answer offers to save a name and has no product name of its own`() {
        assertTrue(lookupResultHasNoName(licensee))
        assertNull(productNameFor(resources, licensee))
        assertEquals("licensee_only", licensee.diagnosticKind())
    }
}
