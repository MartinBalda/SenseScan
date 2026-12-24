package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The CIMA (AEMPS) request and its response reading,
// moved from :ui-android's MedicineLookupParsingTest so the iOS simulator runs them too.
class CimaTest {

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
        listOf("", "67738", "6773811", "67738A", "677 81", "../abcd", "６７７３８１").forEach { assertNull(cimaMedicineUrl(it), it) }
    }

    @Test
    fun `a medicine is cached under its own key space`() {
        assertEquals("cn:677381", medicineCacheKey("677381"))
    }

    @Test
    fun `a found medicine has its readable name and laboratory and prescription and leaflet with its date`() {
        assertEquals(expected, parseMedicineResponse(200, enalapril, "677381"))
    }

    @Test
    fun `HTTP 204 is not found`() {
        assertEquals(ProductLookupResult.MedicineNotFound, parseMedicineResponse(204, "", "000001"))
    }

    @Test
    fun `a medicine whose presentations do not include the code is not found`() {
        assertEquals(ProductLookupResult.MedicineNotFound, parseMedicineResponse(200, enalapril, "111111"))
    }

    @Test
    fun `a missing or empty list of presentations is accepted`() {
        listOf("", ""","presentaciones":[]""").forEach { extra ->
            assertEquals(
                ProductLookupResult.MedicineFound("Hidroclorotiazida Kern Pharma 25 mg comprimidos", null, null, null, null),
                parseMedicineResponse(200, """{"nombre":"HIDROCLOROTIAZIDA KERN PHARMA 25 MG COMPRIMIDOS"$extra}""", "698137"),
            )
        }
    }

    @Test
    fun `a prescription flag that is missing or not a boolean is unknown and never no prescription`() {
        listOf("", ""","receta":"S"""", ""","receta":"false"""", ""","receta":0""", ""","receta":null""").forEach { extra ->
            val found = parseMedicineResponse(200, """{"nombre":"X 1 mg"$extra}""", "698137") as ProductLookupResult.MedicineFound
            assertNull(found.requiresPrescription, extra)
        }
        val without = parseMedicineResponse(200, """{"nombre":"X 1 mg","receta":false}""", "698137") as ProductLookupResult.MedicineFound
        assertEquals(false, without.requiresPrescription)
    }

    @Test
    fun `a leaflet date that is not a number is dropped and not read as 1970`() {
        val body = """{"nombre":"X 1 mg","docs":[{"tipo":2,"urlHtml":"https://cima.aemps.es/cima/dochtml/p/1/P_1.html","fecha":"ayer"}]}"""
        val found = parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound
        assertEquals("https://cima.aemps.es/cima/dochtml/p/1/P_1.html", found.leafletUrl)
        assertNull(found.leafletDateMillis)
    }

    @Test
    fun `a prospecto on another host or not over https is dropped with its date`() {
        listOf(
            "https://evil.example/p.html",
            "http://cima.aemps.es/cima/dochtml/p/1/P_1.html",
            "https://cima.aemps.es.evil.example/p.html",
            "https://user@cima.aemps.es/p.html",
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
    fun `only the patient leaflet document counts and not the technical sheet`() {
        val body = """{"nombre":"X 1 mg","docs":[{"tipo":1,"urlHtml":"https://cima.aemps.es/cima/dochtml/ft/1/FT_1.html","fecha":5}]}"""
        assertNull((parseMedicineResponse(200, body, "698137") as ProductLookupResult.MedicineFound).leafletUrl)
    }

    @Test
    fun `a malformed body or a missing name or a server error is service unavailable`() {
        listOf(200 to "not json", 200 to "", 200 to "[]", 200 to """{"labtitular":"Lab"}""", 200 to """{"nombre":"  "}""", 200 to """{"nombre":null}""", 500 to "", 404 to "")
            .forEach { (status, body) ->
                assertEquals(ProductLookupResult.ServiceUnavailable, parseMedicineResponse(status, body, "698137"), "$status $body")
            }
    }

    @Test
    fun `the name up to the first number is capitalized and the rest lower case with units kept`() {
        assertEquals("Enalapril Cinfa 10 mg comprimidos", medicineDisplayName("ENALAPRIL CINFA 10 mg COMPRIMIDOS"))
        assertEquals("Ibuprofeno Normon 600 mg comprimidos EFG", medicineDisplayName("IBUPROFENO NORMON 600 mg COMPRIMIDOS EFG"))
        assertEquals(
            "Amoxicilina/Acido Clavulanico Cinfa 500 mg/125 mg comprimidos",
            medicineDisplayName("AMOXICILINA/ACIDO CLAVULANICO CINFA 500 MG/125 MG COMPRIMIDOS"),
        )
        assertEquals("Vitamina D3 1000 UI cápsulas", medicineDisplayName("VITAMINA D3 1000 UI CÁPSULAS"))
        assertEquals("Paracetamol Cinfa Comprimidos", medicineDisplayName("  PARACETAMOL   CINFA COMPRIMIDOS "))
        assertEquals("", medicineDisplayName("   "))
    }

    @Test
    fun `only an https address on the CIMA host with no user part is a CIMA address`() {
        assertTrue(isCimaUrl("https://cima.aemps.es/cima/dochtml/p/1/P_1.html"))
        assertTrue(isCimaUrl("https://cima.aemps.es:443/cima/p.pdf"))
        assertTrue(isCimaUrl("https://cima.aemps.es"))
        assertTrue(isCimaUrl("https://cima.aemps.es?x=1#top"))
        listOf(
            "http://cima.aemps.es/p.html",
            "HTTPS://cima.aemps.es/p.html",
            "https://CIMA.aemps.es/p.html",
            "https://user@cima.aemps.es/p.html",
            "https://cima.aemps.es.evil.example/p.html",
            "https://evil.example/cima.aemps.es",
            "https://cima.aemps.es/a b.html",
            "https://cima.aemps.es/%zz",
            "https://cima.aemps.es:x/p.html",
            "https:/cima.aemps.es/p.html",
            "javascript:alert(1)",
            "",
        ).forEach { assertFalse(isCimaUrl(it), it) }
    }

    @Test
    fun `the leaflet link names the CIMA host only for a CIMA address`() {
        val link = medicineLeafletLink(expected)
        assertEquals(
            ScannedContent.WebLink(host = "cima.aemps.es", secure = true, url = expected.leafletUrl!!, registrableDomain = "aemps.es"),
            link,
        )
        assertNull(medicineLeafletLink(expected.copy(leafletUrl = "https://evil.example/p.html")))
        assertNull(medicineLeafletLink(expected.copy(leafletUrl = null)))
    }
}
