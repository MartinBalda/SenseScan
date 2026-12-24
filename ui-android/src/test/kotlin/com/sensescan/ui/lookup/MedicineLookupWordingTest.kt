package com.sensescan.ui.lookup

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a CIMA answer says and shows, in both languages, and the leaflet link it offers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MedicineLookupWordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    // 2025-07-18T22:50:13Z, which is 19 July in Spain (the date CIMA means).
    private val leafletMillis = 1752877813000L
    private val leafletUrl = "https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html"

    private val enalapril = ProductLookupResult.MedicineFound(
        name = "Enalapril Cinfa 10 mg comprimidos",
        laboratory = "Laboratorios Cinfa S.A.",
        requiresPrescription = true,
        leafletUrl = leafletUrl,
        leafletDateMillis = leafletMillis,
    )

    @Test
    fun `a found medicine shows product, laboratory, prescription and the dated source in English`() {
        assertEquals(
            listOf(
                "Product: Enalapril Cinfa 10 mg comprimidos",
                "Laboratory: Laboratorios Cinfa S.A.",
                "With prescription",
                "Source: CIMA (AEMPS), package insert updated July 19, 2025",
            ),
            productLookupDetailLines(resources, enalapril),
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `a found medicine reads in Spanish with the regional date`() {
        assertEquals(
            listOf(
                "Producto: Enalapril Cinfa 10 mg comprimidos",
                "Laboratorio: Laboratorios Cinfa S.A.",
                "Con receta",
                "Fuente: CIMA (AEMPS), prospecto actualizado el 19 de julio de 2025",
            ),
            productLookupDetailLines(resources, enalapril),
        )
    }

    @Test
    fun `without a leaflet date the source line is only the source, and unknown fields are left out`() {
        val bare = ProductLookupResult.MedicineFound("Dolor 5 mg", null, false, null, null)
        assertEquals(
            listOf("Product: Dolor 5 mg", "Without prescription", "Source: CIMA (AEMPS)"),
            productLookupDetailLines(resources, bare),
        )
        val unknown = bare.copy(requiresPrescription = null)
        assertEquals(listOf("Product: Dolor 5 mg", "Source: CIMA (AEMPS)"), productLookupDetailLines(resources, unknown))
    }

    @Test
    fun `the spoken text is the name, the laboratory and the prescription`() {
        assertEquals(
            "Enalapril Cinfa 10 mg comprimidos, Laboratorios Cinfa S.A., With prescription",
            productLookupSpokenTextFor(resources, enalapril),
        )
        assertEquals(
            "Dolor 5 mg",
            productLookupSpokenTextFor(resources, ProductLookupResult.MedicineFound("Dolor 5 mg", null, null, null, null)),
        )
    }

    @Test
    fun `not found names CIMA in English, as lines and as speech`() {
        val sentence = "The medicine was not found in CIMA."
        assertEquals(listOf(sentence), productLookupDetailLines(resources, ProductLookupResult.MedicineNotFound))
        assertEquals(sentence, productLookupSpokenTextFor(resources, ProductLookupResult.MedicineNotFound))
    }

    @Config(qualifiers = "es")
    @Test
    fun `not found names CIMA in Spanish, as lines and as speech`() {
        val sentence = "No se encontró el medicamento en CIMA."
        assertEquals(listOf(sentence), productLookupDetailLines(resources, ProductLookupResult.MedicineNotFound))
        assertEquals(sentence, productLookupSpokenTextFor(resources, ProductLookupResult.MedicineNotFound))
    }

    // -- the leaflet link -------------------------------------------------------------

    @Test
    fun `the leaflet link is a secure web link on the CIMA host`() {
        val link = medicineLeafletLink(enalapril)
        assertEquals("cima.aemps.es", link?.host)
        assertTrue(link?.secure == true)
        assertEquals(leafletUrl, link?.url)
    }

    @Test
    fun `no leaflet gives no link, and a foreign address is refused even if one got through`() {
        assertNull(medicineLeafletLink(enalapril.copy(leafletUrl = null)))
        listOf(
            "https://evil.example/p.html",
            "http://cima.aemps.es/p.html",
            "https://cima.aemps.es.evil.example/p.html",
            "https://user@evil.example/p.html",
        ).forEach { assertNull(medicineLeafletLink(enalapril.copy(leafletUrl = it)), it) }
    }

    @Test
    fun `only cima dot aemps dot es over https is a CIMA address`() {
        assertTrue(isCimaUrl("https://cima.aemps.es/cima/dochtml/p/1/P_1.html"))
        assertFalse(isCimaUrl("https://aemps.es/x"))
        assertFalse(isCimaUrl("not a url"))
    }
}
