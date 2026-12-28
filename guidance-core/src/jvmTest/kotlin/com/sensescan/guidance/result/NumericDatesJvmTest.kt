package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The literal numeric dates Copy produces, copied from `CopyNumericDatesTest` in
 * `:ui-android`. The patterns are what Android's `getBestDateTimePattern(locale, "ddMMyyyy")`
 * returns for en-US and es-AR; the dates are JDK locale data, which Android shares, so they are
 * pinned on the JVM only.
 */
class NumericDatesJvmTest {

    private val today = Gs1Date(2026, 11, 25)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "AR"), today)

    private val contact = ScannedContent.Contact(name = "Ana", birthday = "1990-02-01")

    private val event = ScannedContent.CalendarEvent(
        summary = "Meeting",
        start = ScannedContent.EventTime(year = 2026, month = 1, day = 15, hour = 14, minute = 30),
        end = ScannedContent.EventTime(year = 2026, month = 1, day = 16),
    )

    private val product = ScannedContent.Gs1Product(
        gtin = "07790001000012",
        expiry = Gs1Date(2020, 4, 3),
        bestBefore = Gs1Date(2099, 12, 31),
        batch = "L1",
    )

    private fun copiedEnglish(content: ScannedContent) =
        withNumericDates(english, content, detailLinesFor(english, content, null), "MM/dd/yyyy")

    private fun copiedSpanish(content: ScannedContent) =
        withNumericDates(spanish, content, detailLinesFor(spanish, content, null), "dd/MM/yyyy")

    @Test
    fun `in US English the month comes first and times keep their form`() {
        assertTrue(copiedEnglish(contact).contains("Birthday: 02/01/1990"), "${copiedEnglish(contact)}")
        assertTrue(copiedEnglish(contact).contains("Name: Ana"), "${copiedEnglish(contact)}")
        assertTrue(copiedEnglish(event).contains("Starts: 01/15/2026 2:30\u202FPM"), "${copiedEnglish(event)}")
        assertTrue(copiedEnglish(event).contains("Ends: 01/16/2026"), "${copiedEnglish(event)}")
        assertTrue(copiedEnglish(product).contains("Expires: 04/03/2020, expired"), "${copiedEnglish(product)}")
        assertTrue(copiedEnglish(product).contains("Best before: 12/31/2099"), "${copiedEnglish(product)}")
    }

    @Test
    fun `an expiry shown before midnight and copied after it stays numeric`() {
        val shownBeforeExpiry = listOf("Product code: 07790001000012", "Expires: April 3, 2020", "Batch: L1")

        assertEquals(
            listOf("Product code: 07790001000012", "Expires: 04/03/2020", "Batch: L1"),
            withNumericDates(english, product, shownBeforeExpiry, "MM/dd/yyyy"),
        )
    }

    @Test
    fun `in Spanish Argentina the day comes first`() {
        assertTrue(copiedSpanish(contact).contains("Cumpleaños: 01/02/1990"), "${copiedSpanish(contact)}")
        assertTrue(copiedSpanish(event).contains("Comienza: 15/01/2026 14:30"), "${copiedSpanish(event)}")
        assertTrue(copiedSpanish(product).contains("Vence: 03/04/2020, vencido"), "${copiedSpanish(product)}")
    }
}
