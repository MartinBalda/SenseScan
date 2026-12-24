package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.text.PackageExpiry
import com.sensescan.guidance.text.formatPackageExpiry
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The expiry line above the package-text list picks its template from the day and from
 * today. The date itself comes from [formatPackageExpiry], whose month names are platform locale
 * data pinned on the JVM; here it is composed, so the pins hold on every platform. The exact
 * Android sentences stay pinned by `PackageExpiryWordingTest` in `:ui-android`.
 */
class PackageExpiryLineTest {

    private val today = Gs1Date(2026, 10, 18)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "AR"), today)

    private fun date(wording: ResultWording, expiry: PackageExpiry) = formatPackageExpiry(expiry, wording.locale)

    @Test
    fun `English month only and with the day`() {
        val month = PackageExpiry(2027, 8, null)
        val day = PackageExpiry(2027, 8, 31)
        assertEquals("Date read from the package: expires in ${date(english, month)}", packageExpiryLine(english, month))
        assertEquals("Date read from the package: expires on ${date(english, day)}", packageExpiryLine(english, day))
    }

    @Test
    fun `English already past and the current month not yet expired`() {
        val pastMonth = PackageExpiry(2026, 9, null)
        val pastDay = PackageExpiry(2026, 10, 17)
        val thisMonth = PackageExpiry(2026, 10, null)
        assertEquals("Date read from the package: expired in ${date(english, pastMonth)}", packageExpiryLine(english, pastMonth))
        assertEquals("Date read from the package: expired on ${date(english, pastDay)}", packageExpiryLine(english, pastDay))
        assertEquals("Date read from the package: expires in ${date(english, thisMonth)}", packageExpiryLine(english, thisMonth))
    }

    @Test
    fun `Spanish upcoming and already expired`() {
        val month = PackageExpiry(2027, 8, null)
        val day = PackageExpiry(2027, 8, 31)
        val pastMonth = PackageExpiry(2026, 9, null)
        val pastDay = PackageExpiry(2026, 10, 17)
        assertEquals("Fecha leída del producto: vence en ${date(spanish, month)}", packageExpiryLine(spanish, month))
        assertEquals("Fecha leída del producto: vence el ${date(spanish, day)}", packageExpiryLine(spanish, day))
        assertEquals("Fecha leída del producto: venció en ${date(spanish, pastMonth)}", packageExpiryLine(spanish, pastMonth))
        assertEquals("Fecha leída del producto: venció el ${date(spanish, pastDay)}", packageExpiryLine(spanish, pastDay))
    }
}
