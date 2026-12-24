package com.sensescan.ui.lookup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class PersonalLabelWordingTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val label = ProductLookupResult.PersonalLabel("Jabón Dove")

    @Test
    fun `a label is spoken as the owners own and its source line says so`() {
        assertEquals("Your label: Jabón Dove", productLookupSpokenTextFor(resources, label))
        assertEquals(listOf("Product: Jabón Dove", "Source: your label"), productLookupDetailLines(resources, label))
    }

    @Config(qualifiers = "es")
    @Test
    fun `in Spanish`() {
        assertEquals("Tu etiqueta: Jabón Dove", productLookupSpokenTextFor(resources, label))
        assertEquals(listOf("Producto: Jabón Dove", "Fuente: tu etiqueta"), productLookupDetailLines(resources, label))
    }

    @Test
    fun `a name is wanted when nothing says one`() {
        assertTrue(lookupResultHasNoName(ProductLookupResult.NotFound))
        assertTrue(lookupResultHasNoName(ProductLookupResult.MedicineNotFound))
        assertTrue(lookupResultHasNoName(ProductLookupResult.Found(name = null, brand = "Dove", quantity = null)))
        assertTrue(lookupResultHasNoName(ProductLookupResult.Found(name = " ", brand = "Dove", quantity = null)))
        assertFalse(lookupResultHasNoName(ProductLookupResult.Found("Jabón", null, null)))
        assertFalse(lookupResultHasNoName(ProductLookupResult.MedicineFound("Enalapril", null, null, null, null)))
        assertFalse(lookupResultHasNoName(label))
        assertFalse(lookupResultHasNoName(ProductLookupResult.NoConnection))
        assertFalse(lookupResultHasNoName(ProductLookupResult.ServiceUnavailable))
    }
}
