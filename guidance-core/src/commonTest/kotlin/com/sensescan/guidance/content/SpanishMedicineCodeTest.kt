package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpanishMedicineCodeTest {

    private val kernPharmaGtin = "08436531242879"

    @Test
    fun `AI 712 gives the six digit CN by dropping the check digit`() {
        val kern = ScannedContent.Gs1Product(gtin = kernPharmaGtin, nationalMedicineCode = "6981375", nationalMedicineAi = "712")
        assertEquals("698137", spanishMedicineCn(kern))
    }

    @Test
    fun `AI 712 wins over the GTIN`() {
        val both = ScannedContent.Gs1Product(gtin = "08470006773819", nationalMedicineCode = "6981375", nationalMedicineAi = "712")
        assertEquals("698137", spanishMedicineCn(both))
    }

    @Test
    fun `a national code of another country gives no CN`() {
        listOf("710", "711", "713", "714", "715").forEach { ai ->
            val other = ScannedContent.Gs1Product(gtin = "07622300123456", nationalMedicineCode = "6981375", nationalMedicineAi = ai)
            assertNull(spanishMedicineCn(other), ai)
        }
    }

    @Test
    fun `AI 712 that is not seven digits gives no CN`() {
        listOf("698137", "69813755", "69813A5", "").forEach { code ->
            val bad = ScannedContent.Gs1Product(gtin = kernPharmaGtin, nationalMedicineCode = code, nationalMedicineAi = "712")
            assertNull(spanishMedicineCn(bad), code)
        }
    }

    @Test
    fun `the Spanish NTIN of a GS1 pack carries the CN`() {
        val enalapril = ScannedContent.Gs1Product(gtin = "08470006773819", serial = "12L9MP6SF")
        assertEquals("677381", spanishMedicineCn(enalapril))
    }

    @Test
    fun `the Spanish NTIN as a plain product number carries the CN in any GTIN length`() {
        assertEquals("677381", spanishMedicineCn(ScannedContent.ProductNumber("08470006773819")))
        assertEquals("677381", spanishMedicineCn(ScannedContent.ProductNumber("8470006773819")))
    }

    @Test
    fun `German and French medicine codes and ordinary products give no CN`() {
        assertNull(spanishMedicineCn(ScannedContent.ProductNumber("4150123456789")))
        assertNull(spanishMedicineCn(ScannedContent.ProductNumber("3400912345678")))
        assertNull(spanishMedicineCn(ScannedContent.ProductNumber("7790895000997")))
        assertNull(spanishMedicineCn(ScannedContent.Gs1Product(gtin = "07622300123456", serial = "S1")))
        assertNull(spanishMedicineCn(ScannedContent.PlainText("847000677381")))
    }
}
