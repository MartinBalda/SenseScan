package com.sensescan.ui.lookup

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The CIMA (AEMPS) request and how its answers become a [ProductLookupResult]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MedicineLookupParsingTest {

    private val enalapril = """
        {"nregistro":"73300","nombre":"ENALAPRIL CINFA 10 mg COMPRIMIDOS","labtitular":"Laboratorios Cinfa S.A.",
         "receta":true,
         "docs":[{"tipo":1,"url":"https://cima.aemps.es/cima/pdfs/ft/73300/FT_73300.pdf","fecha":1700000000000},
                 {"tipo":2,"url":"https://cima.aemps.es/cima/pdfs/p/73300/P_73300.pdf",
                  "urlHtml":"https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html","fecha":1752877813000}],
         "presentaciones":[{"cn":"677381","nombre":"ENALAPRIL CINFA 10 mg 28 COMPRIMIDOS"}]}
    """.trimIndent()

    private val expected = ProductLookupResult.MedicineFound(
        name = "Enalapril Cinfa 10 mg comprimidos",
        laboratory = "Laboratorios Cinfa S.A.",
        requiresPrescription = true,
        leafletUrl = "https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html",
        leafletDateMillis = 1752877813000,
    )

    @Test
    fun `the request asks CIMA for the six digit national code over https`() {
        assertEquals("https://cima.aemps.es/cima/rest/medicamento?cn=677381", cimaMedicineUrl("677381"))
    }

    @Test
    fun `anything but six digits is never requested`() {
        listOf("", "67738", "6773811", "67738A", "677 81", "../abcd").forEach { assertNull(cimaMedicineUrl(it), it) }
    }

    @Test
    fun `a found medicine has its readable name, laboratory, prescription and leaflet with its date`() {
        assertEquals(expected, parseMedicineResponse(200, enalapril, "677381"))
    }

    @Test
    fun `HTTP 204 with an empty body is not found`() {
        assertEquals(ProductLookupResult.MedicineNotFound, parseMedicineResponse(204, "", "000001"))
    }

    @Test
    fun `a medicine whose presentations do not include the code is not found`() {
        assertEquals(ProductLookupResult.MedicineNotFound, parseMedicineResponse(200, enalapril, "111111"))
    }

    @Test
    fun `a missing list of presentations is accepted`() {
        val body = """{"nombre":"HIDROCLOROTIAZIDA KERN PHARMA 25 MG COMPRIMIDOS"}"""
        assertEquals(
            ProductLookupResult.MedicineFound("Hidroclorotiazida Kern Pharma 25 mg comprimidos", null, null, null, null),
            parseMedicineResponse(200, body, "698137"),
        )
    }

    @Test
    fun `a missing prescription flag is unknown, not no prescription`() {
        val body = """{"nombre":"X 1 mg","labtitular":"Lab"}"""
        assertNull((parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound).requiresPrescription)
    }

    @Test
    fun `a prescription flag that is not a boolean is unknown, never no prescription`() {
        val body = """{"nombre":"X 1 mg","labtitular":"Lab","receta":"S"}"""
        assertNull((parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound).requiresPrescription)
    }

    @Test
    fun `a leaflet date that is not a number is dropped, not read as 1970`() {
        val body = """{"nombre":"X 1 mg","docs":[{"tipo":2,"urlHtml":"https://cima.aemps.es/cima/dochtml/p/1/P_1.html","fecha":"ayer"}]}"""
        val found = parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound
        assertEquals("https://cima.aemps.es/cima/dochtml/p/1/P_1.html", found.leafletUrl)
        assertNull(found.leafletDateMillis)
    }

    @Test
    fun `a prospecto on another host, or not over https, is dropped with its date`() {
        listOf(
            "https://evil.example/p.html",
            "http://cima.aemps.es/cima/dochtml/p/1/P_1.html",
            "https://cima.aemps.es.evil.example/p.html",
            "javascript:alert(1)",
        ).forEach { url ->
            val body = """{"nombre":"X 1 mg","docs":[{"tipo":2,"urlHtml":"$url","fecha":1752877813000}]}"""
            val found = parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound
            assertNull(found.leafletUrl, url)
            assertNull(found.leafletDateMillis, url)
        }
    }

    @Test
    fun `a prospecto with only a PDF falls back to the PDF on the CIMA host`() {
        val body = """{"nombre":"X 1 mg","docs":[{"tipo":2,"url":"https://cima.aemps.es/cima/pdfs/p/1/P_1.pdf","fecha":5}]}"""
        val found = parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound
        assertEquals("https://cima.aemps.es/cima/pdfs/p/1/P_1.pdf", found.leafletUrl)
        assertEquals(5L, found.leafletDateMillis)
    }

    @Test
    fun `only the patient leaflet document counts, not the technical sheet`() {
        val body = """{"nombre":"X 1 mg","docs":[{"tipo":1,"urlHtml":"https://cima.aemps.es/cima/dochtml/ft/1/FT_1.html","fecha":5}]}"""
        val found = parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound
        assertNull(found.leafletUrl)
    }

    @Test
    fun `a malformed body, a missing name or a server error is service unavailable`() {
        assertEquals(ProductLookupResult.ServiceUnavailable, parseMedicineResponse(200, "not json", "698137"))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseMedicineResponse(200, "", "698137"))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseMedicineResponse(200, """{"labtitular":"Lab"}""", "698137"))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseMedicineResponse(200, """{"nombre":"  "}""", "698137"))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseMedicineResponse(500, "", "698137"))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseMedicineResponse(404, "", "698137"))
    }

    // -- medicineDisplayName ----------------------------------------------------------

    @Test
    fun `the name up to the first number is capitalized and the rest lower case, units kept`() {
        assertEquals("Enalapril Cinfa 10 mg comprimidos", medicineDisplayName("ENALAPRIL CINFA 10 mg COMPRIMIDOS"))
        assertEquals(
            "Hidroclorotiazida Kern Pharma 25 mg comprimidos",
            medicineDisplayName("HIDROCLOROTIAZIDA KERN PHARMA 25 MG COMPRIMIDOS"),
        )
        assertEquals("Ibuprofeno Normon 600 mg comprimidos EFG", medicineDisplayName("IBUPROFENO NORMON 600 mg COMPRIMIDOS EFG"))
    }

    @Test
    fun `slashes and hyphens start a new capitalized word before the number, and doses with units stay`() {
        assertEquals(
            "Amoxicilina/Acido Clavulanico Cinfa 500 mg/125 mg comprimidos",
            medicineDisplayName("AMOXICILINA/ACIDO CLAVULANICO CINFA 500 MG/125 MG COMPRIMIDOS"),
        )
        assertEquals("Vitamina D3 1000 UI cápsulas", medicineDisplayName("VITAMINA D3 1000 UI CÁPSULAS"))
        assertEquals("Suero 2,5 ml solución", medicineDisplayName("SUERO 2,5 ML SOLUCIÓN"))
    }

    @Test
    fun `a name without a number is all capitalized and extra spaces are collapsed`() {
        assertEquals("Paracetamol Cinfa Comprimidos", medicineDisplayName("  PARACETAMOL   CINFA COMPRIMIDOS "))
        assertEquals("", medicineDisplayName("   "))
    }
}
