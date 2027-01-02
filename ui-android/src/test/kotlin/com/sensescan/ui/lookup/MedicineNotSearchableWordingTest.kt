package com.sensescan.ui.lookup

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The one sentence for a medicine that cannot be looked up: shown and spoken the same, in both languages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MedicineNotSearchableWordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources
    private val result: ProductLookupResult = ProductLookupResult.MedicineNotSearchable

    @Test
    @Config(qualifiers = "en")
    fun `english line is shown and spoken`() {
        val sentence = "This medicine cannot be looked up for now: there is only a database of Spanish medicines."
        assertEquals(listOf(sentence), productLookupDetailLines(resources, result))
        assertEquals(sentence, productLookupSpokenTextFor(resources, result))
    }

    @Test
    @Config(qualifiers = "es")
    fun `spanish line is shown and spoken`() {
        val sentence = "Por ahora no se puede buscar este medicamento: solo hay una base de medicamentos de España."
        assertEquals(listOf(sentence), productLookupDetailLines(resources, result))
        assertEquals(sentence, productLookupSpokenTextFor(resources, result))
    }

    @Test
    fun `it leaves the code with no name, so a name is offered, and it names nothing`() {
        assertTrue(lookupResultHasNoName(result))
        assertEquals(null, productNameFor(resources, result))
        assertFalse(result is ProductLookupResult.Resolved)
    }
}
