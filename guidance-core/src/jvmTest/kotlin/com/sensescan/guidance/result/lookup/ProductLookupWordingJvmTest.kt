package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.formatLongDate
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The CIMA leaflet's long date, read in Madrid, copied from `MedicineLookupWordingTest` in
 * `:ui-android`. Month names are JDK locale data, which Android shares, so they are pinned on the JVM
 * only. Robolectric's `es` has no region, hence `("es", "")`.
 */
class ProductLookupWordingJvmTest {

    // 2025-07-18T22:50:13Z, which is 19 July in Spain (the date CIMA means).
    private val leafletMillis = 1752877813000L
    private val today = Gs1Date(2026, 11, 26)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", ""), today)

    private val enalapril = ProductLookupResult.MedicineFound(
        name = "Enalapril Cinfa 10 mg comprimidos",
        laboratory = "Laboratorios Cinfa S.A.",
        requiresPrescription = true,
        leafletUrl = "https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html",
        leafletDateMillis = leafletMillis,
    )

    @Test
    fun `the long date is the calendar day in the given time zone`() {
        assertEquals("July 19, 2025", formatLongDate(leafletMillis, "Europe/Madrid", platformLocaleOf("en", "US")))
        assertEquals("July 18, 2025", formatLongDate(leafletMillis, "America/Argentina/Buenos_Aires", platformLocaleOf("en", "US")))
        assertEquals("19 de julio de 2025", formatLongDate(leafletMillis, "Europe/Madrid", platformLocaleOf("es", "")))
    }

    @Test
    fun `a found medicine shows the dated source in English`() {
        assertEquals(
            listOf(
                "Product: Enalapril Cinfa 10 mg comprimidos",
                "Laboratory: Laboratorios Cinfa S.A.",
                "With prescription",
                "Source: CIMA (AEMPS), package insert updated July 19, 2025",
            ),
            productLookupDetailLines(english, enalapril),
        )
    }

    @Test
    fun `a found medicine reads in Spanish with the regional date`() {
        assertEquals(
            listOf(
                "Producto: Enalapril Cinfa 10 mg comprimidos",
                "Laboratorio: Laboratorios Cinfa S.A.",
                "Con receta",
                "Fuente: CIMA (AEMPS), prospecto actualizado el 19 de julio de 2025",
            ),
            productLookupDetailLines(spanish, enalapril),
        )
    }
}
