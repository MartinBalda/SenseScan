package com.sensescan.guidance.text

import com.sensescan.guidance.content.Gs1Date
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PackageExpiryParserTest {

    private fun find(vararg lines: String) = findPackageExpiry(lines.toList())

    private fun assertMonth(year: Int, month: Int, actual: PackageExpiry?) {
        assertEquals(PackageExpiry(year, month, null), actual)
        assertFalse(actual!!.dayKnown)
    }

    private fun assertDay(year: Int, month: Int, day: Int, actual: PackageExpiry?) {
        assertEquals(PackageExpiry(year, month, day), actual)
        assertTrue(actual!!.dayKnown)
    }

    // -- keywords ---------------------------------------------------------------------------

    @Test
    fun `VTO with month and year`() = assertMonth(2027, 8, find("VTO 08/2027"))

    @Test
    fun `VTO with a dot and a colon`() = assertMonth(2027, 8, find("VTO.: 08/2027"))

    @Test
    fun `lowercase keyword`() = assertMonth(2027, 8, find("vto 08/2027"))

    @Test
    fun `VENCE`() = assertDay(2027, 8, 31, find("VENCE 31/08/2027"))

    @Test
    fun `VENC`() = assertDay(2027, 8, 31, find("VENC 31/08/27"))

    @Test
    fun `VENCIMIENTO`() = assertMonth(2027, 8, find("VENCIMIENTO 08/27"))

    @Test
    fun `FECHA DE VENCIMIENTO`() = assertDay(2027, 8, 31, find("FECHA DE VENCIMIENTO: 31-08-27"))

    @Test
    fun `CAD with a dot`() = assertDay(2027, 8, 31, find("Cad. 31/08/27"))

    @Test
    fun `CADUCIDAD`() = assertMonth(2027, 8, find("Caducidad: 08/2027"))

    @Test
    fun `CONSUMIR ANTES DE`() = assertDay(2027, 8, 31, find("CONSUMIR ANTES DE 31/08/2027"))

    @Test
    fun `CONSUMIR PREFERENTEMENTE ANTES DEL`() =
        assertMonth(2027, 8, find("Consumir preferentemente antes del 08/2027"))

    @Test
    fun `EXP`() = assertMonth(2027, 8, find("EXP 2027-08"))

    @Test
    fun `EXP dot`() = assertMonth(2027, 8, find("EXP. 08.2027"))

    @Test
    fun `EXPIRY`() = assertDay(2027, 8, 31, find("EXPIRY 2027-08-31"))

    @Test
    fun `EXPIRES`() = assertMonth(2027, 8, find("Expires 08 2027"))

    @Test
    fun `BEST BEFORE`() = assertMonth(2027, 8, find("BEST BEFORE END 08/2027"))

    @Test
    fun `BB`() = assertMonth(2027, 8, find("BB 08/27"))

    @Test
    fun `USE BY`() = assertDay(2027, 8, 31, find("USE BY 31 AUG 27"))

    @Test
    fun `VAL`() = assertMonth(2027, 8, find("VAL 08/2027"))

    @Test
    fun `VAL dot`() = assertMonth(2027, 8, find("Val. 08/2027"))

    @Test
    fun `VALIDADE`() = assertDay(2027, 8, 31, find("VALIDADE 31/08/2027"))

    // -- date shapes ------------------------------------------------------------------------

    @Test
    fun `dd-mm-yy`() = assertDay(2027, 8, 31, find("VTO 31-08-27"))

    @Test
    fun `dd dot mm dot yyyy`() = assertDay(2027, 8, 31, find("VTO 31.08.2027"))

    @Test
    fun `mm slash yy`() = assertMonth(2027, 8, find("VTO 08/27"))

    @Test
    fun `yyyy-mm-dd`() = assertDay(2027, 8, 31, find("EXP 2027-08-31"))

    @Test
    fun `yyyy slash mm`() = assertMonth(2027, 8, find("EXP 2027/08"))

    @Test
    fun `month and year separated by a space`() = assertMonth(2027, 8, find("VTO 08 2027"))

    @Test
    fun `a single digit month`() = assertMonth(2027, 8, find("VTO 8/2027"))

    @Test
    fun `leap day in a leap year`() = assertDay(2028, 2, 29, find("VTO 29/02/2028"))

    @Test
    fun `the first date after the keyword wins over an earlier lot date`() =
        assertMonth(2027, 8, find("ELAB 01/2026 VTO 08/2027"))

    // -- month names ------------------------------------------------------------------------

    @Test
    fun `Spanish abbreviation with four digit year`() = assertMonth(2027, 8, find("VTO AGO 2027"))

    @Test
    fun `English abbreviation with two digit year`() = assertMonth(2027, 8, find("EXP AUG 27"))

    @Test
    fun `day plus Spanish abbreviation plus two digit year`() = assertDay(2027, 8, 31, find("VTO 31 AGO 27"))

    @Test
    fun `Spanish full name`() = assertMonth(2027, 8, find("Vence: agosto 2027"))

    @Test
    fun `Spanish full name with de`() = assertDay(2027, 8, 31, find("Vence 31 de agosto de 2027"))

    @Test
    fun `English full name`() = assertMonth(2027, 12, find("Best before December 2027"))

    @Test
    fun `Portuguese full name with accent`() = assertDay(2027, 3, 15, find("Validade 15 março 2027"))

    @Test
    fun `Portuguese abbreviations differ from Spanish`() {
        assertMonth(2027, 12, find("VAL DEZ 2027"))
        assertMonth(2027, 9, find("VAL SET 2027"))
        assertMonth(2027, 10, find("VAL OUT 2027"))
        assertMonth(2027, 5, find("VAL MAI 2027"))
        assertMonth(2027, 2, find("VAL FEV 2027"))
    }

    @Test
    fun `Spanish December and January`() {
        assertMonth(2027, 12, find("VTO DIC 27"))
        assertMonth(2027, 1, find("VTO ENE 27"))
    }

    @Test
    fun `English September variants`() {
        assertMonth(2027, 9, find("EXP SEP 27"))
        assertMonth(2027, 9, find("EXP SEPT 27"))
        assertMonth(2027, 9, find("EXP SEPTEMBER 2027"))
    }

    // -- ambiguity --------------------------------------------------------------------------

    @Test
    fun `first number above twelve is the day`() = assertDay(2027, 8, 25, find("VTO 25/08/27"))

    @Test
    fun `both readable prefers day then month`() = assertDay(2027, 3, 4, find("VTO 04/03/2027"))

    @Test
    fun `only month first is readable falls back to month then day`() =
        assertDay(2027, 8, 31, find("EXP 08/31/2027"))

    // -- keyword placement ------------------------------------------------------------------

    @Test
    fun `the keyword on the line before is enough`() = assertMonth(2027, 8, find("CONSUMIR ANTES DE", "08/2027"))

    @Test
    fun `a keyword two lines before is not enough`() =
        assertNull(find("VTO", "Leche entera", "08/2027"))

    @Test
    fun `the date on the keyword line wins over the next line`() =
        assertMonth(2027, 8, find("VTO 08/2027", "09/2028"))

    @Test
    fun `a keyword with no date anywhere returns nothing`() = assertNull(find("VTO", "Leche entera"))

    @Test
    fun `a bare date without any keyword returns nothing`() = assertNull(find("08/2027", "Leche entera"))

    @Test
    fun `a date before the keyword on a line does not count`() = assertNull(find("08/2027 VTO"))

    @Test
    fun `a keyword inside a longer word does not count`() {
        assertNull(find("CADENA 08/2027"))
        assertNull(find("VALOR 08/2027"))
        assertNull(find("EXPRESS 08/2027"))
        assertNull(find("LBB 08/2027"))
    }

    // -- negatives --------------------------------------------------------------------------

    @Test
    fun `a lot number is not a date`() {
        assertNull(find("LOTE 123456"))
        assertNull(find("VTO L123456"))
        assertNull(find("VTO LOTE 2027A"))
    }

    @Test
    fun `a price after a keyword is not a date`() {
        assertNull(find("VAL \$12.50"))
        assertNull(find("VAL 12.50"))
        assertNull(find("EXP 12,50"))
    }

    @Test
    fun `a phone number is not a date`() {
        assertNull(find("VAL 11-4567-8901"))
        assertNull(find("CAD 0800-222-3333"))
    }

    @Test
    fun `invalid dates return nothing`() {
        assertNull(find("VTO 30/02/2027"))
        assertNull(find("VTO 31/04/2027"))
        assertNull(find("VTO 29/02/2027"))
        assertNull(find("VTO 13/2027"))
        assertNull(find("VTO 00/2027"))
        assertNull(find("VTO 2027-13"))
        assertNull(find("VTO 32 AGO 27"))
    }

    @Test
    fun `a year outside the plausible range returns nothing`() {
        assertNull(find("VTO 08/1899"))
        assertNull(find("VTO 08/2105"))
        assertNull(find("VTO 08/4567"))
    }

    @Test
    fun `a month name without a year returns nothing`() = assertNull(find("VTO AGO"))

    @Test
    fun `empty input`() {
        assertNull(find())
        assertNull(find("", "  "))
    }

    @Test
    fun `a longer number sequence is not read as a date`() {
        assertNull(find("VTO 1508202712"))
        assertNull(find("VTO 08/2027/99"))
    }

    // -- production dates are never the expiry date ------------------------------------------

    @Test
    fun `two keywords over two dates take the second date (es)`() =
        assertDay(2027, 3, 1, find("ELAB. VTO.", "01/03/26 01/03/27"))

    @Test
    fun `two keywords over two dates take the second date (en)`() =
        assertDay(2027, 3, 1, find("MFG EXP", "01/03/26 01/03/27"))

    @Test
    fun `two keywords over two dates take the second date (pt)`() =
        assertDay(2027, 3, 1, find("FAB. VAL.", "01/03/26 01/03/27"))

    @Test
    fun `three words in the keyword line still map by order`() =
        assertDay(2027, 3, 1, find("LOTE ELAB VENCE", "L123 01/03/26 01/03/27"))

    @Test
    fun `expiry first then production maps by order`() =
        assertDay(2026, 3, 1, find("VTO ELAB", "01/03/26 01/03/25"))

    @Test
    fun `FAB VTO over two month dates`() =
        assertMonth(2027, 8, find("FAB VTO", "08/2026 08/2027"))

    @Test
    fun `two keywords and a different number of dates say nothing`() {
        assertNull(find("ELAB. VTO.", "01/03/27"))
        assertNull(find("ELAB. VTO.", "01/03/25 01/03/26 01/03/27"))
    }

    /**
     * T3b: 'ELAB ENV VTO' names two production words and the expiry. Mapping by full keyword order
     * (production, production, expiry) would return the third date, but one misread keyword or a
     * layout where "ENV" is not a column header would then announce a production date as expiry,
     * the mistake T1b removed. Saying nothing is the safe answer; the person reads the package.
     */
    @Test
    fun `two production words then VTO over three dates say nothing`() {
        assertNull(find("ELAB ENV VTO", "01/03/25 02/03/25 01/03/27"))
        assertNull(find("ELAB ENV VTO 01/03/25 02/03/25 01/03/27"))
    }

    @Test
    fun `two keywords on one line with both dates after them`() =
        assertDay(2027, 3, 1, find("ELAB. VTO. 01/03/26 01/03/27"))

    @Test
    fun `two keywords with one date on the same line say nothing`() =
        assertNull(find("ELAB. VTO. 01/03/27"))

    @Test
    fun `each keyword with its own date on one line`() =
        assertDay(2027, 3, 1, find("ELAB 01/03/26 VTO 01/03/27"))

    @Test
    fun `a keyword followed by text that is not a date does not look at the next line`() =
        assertNull(find("VTO ver tapa", "01/03/27"))

    @Test
    fun `a production only line says nothing`() {
        assertNull(find("ELAB 01/03/26"))
        assertNull(find("ELABORADO", "01/03/26"))
        assertNull(find("MFG", "01/03/26"))
        assertNull(find("FAB. EM", "01/03/26"))
        assertNull(find("FABRICAÇÃO 01/03/26"))
        assertNull(find("ENVASADO 01/03/26"))
        assertNull(find("Produced 01/03/26"))
        assertNull(find("PROD 01/03/26"))
        assertNull(find("MFD 01/03/26"))
        assertNull(find("FABRICACIÓN: 03/2026"))
    }

    @Test
    fun `a production line before the expiry line does not leak`() =
        assertMonth(2027, 8, find("ELAB 03/2026", "VTO 08/2027"))

    // -- formatting and expiry ---------------------------------------------------------------

    @Test
    fun `month only is formatted in Spanish`() {
        assertEquals("agosto de 2027", formatPackageExpiry(PackageExpiry(2027, 8, null), Locale("es", "AR")))
    }

    @Test
    fun `month only is formatted in English`() {
        assertEquals("August 2027", formatPackageExpiry(PackageExpiry(2027, 8, null), Locale.US))
    }

    @Test
    fun `a known day is formatted like the GS1 date`() {
        assertEquals("31 de agosto de 2027", formatPackageExpiry(PackageExpiry(2027, 8, 31), Locale("es", "AR")))
        assertEquals("August 31, 2027", formatPackageExpiry(PackageExpiry(2027, 8, 31), Locale.US))
    }

    @Test
    fun `a month-only date is valid through the end of that month`() {
        val expiry = PackageExpiry(2027, 8, null)

        assertFalse(isPackageExpiryPast(expiry, Gs1Date(2027, 8, 31)))
        assertTrue(isPackageExpiryPast(expiry, Gs1Date(2027, 9, 1)))
        assertFalse(isPackageExpiryPast(expiry, Gs1Date(2026, 12, 31)))
    }

    @Test
    fun `a known day expires after that day`() {
        val expiry = PackageExpiry(2027, 8, 15)

        assertFalse(isPackageExpiryPast(expiry, Gs1Date(2027, 8, 15)))
        assertTrue(isPackageExpiryPast(expiry, Gs1Date(2027, 8, 16)))
    }
}
