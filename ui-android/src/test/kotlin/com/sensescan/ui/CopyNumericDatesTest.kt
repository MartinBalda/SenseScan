package com.sensescan.ui

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Copy puts every date in the regional numeric form, so it pastes
 * cleanly into forms and spreadsheets; the screen and the voice keep the long or medium
 * form, which TalkBack reads well. Every other line is copied exactly as shown.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class CopyNumericDatesTest {

    private val resources: Resources get() = ApplicationProvider.getApplicationContext<android.app.Application>().resources

    private fun copiedLines(content: ScannedContent): List<String> {
        val shown = detailLinesFor(resources, content, null)
        return copyableResult(resources, "Sentence", shown, content, rawValue = null).text.split("\n").drop(1)
    }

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

    @Test
    fun `a contact birthday is copied numerically`() {
        val lines = copiedLines(contact)
        assertTrue(lines.contains("Birthday: 02/01/1990"), "$lines")
        assertTrue(lines.contains("Name: Ana"), "$lines")
    }

    @Test
    fun `an event keeps its time and gets a numeric date`() {
        val lines = copiedLines(event)
        assertTrue(lines.contains("Starts: 01/15/2026 2:30\u202FPM"), "$lines")
        assertTrue(lines.contains("Ends: 01/16/2026"), "$lines")
    }

    @Test
    fun `a GS1 expiry keeps its expired mark and best before is numeric`() {
        val lines = copiedLines(product)
        assertTrue(lines.contains("Expires: 04/03/2020, expired"), "$lines")
        assertTrue(lines.contains("Best before: 12/31/2099"), "$lines")
        assertTrue(lines.contains("Batch: L1"), "$lines")
    }

    @Test
    fun `an expiry shown before midnight and copied after it stays numeric`() {
        val shownBeforeExpiry = listOf("Product code: 07790001000012", "Expires: April 3, 2020", "Batch: L1")
        val copied = copyableResult(resources, "Sentence", shownBeforeExpiry, product, rawValue = null).text.split("\n").drop(1)
        assertEquals(listOf("Product code: 07790001000012", "Expires: 04/03/2020", "Batch: L1"), copied)
    }

    @Test
    fun `the screen keeps the long and medium dates`() {
        assertTrue(detailLinesFor(resources, contact, null).contains("Birthday: Feb 1, 1990"))
        assertTrue(detailLinesFor(resources, product, null).contains("Best before: December 31, 2099"))
    }

    @Test
    fun `only the date lines change`() {
        val shown = detailLinesFor(resources, product, null)
        assertEquals(shown.size, copiedLines(product).size)
        assertEquals(shown.filterNot { "20" in it }, copiedLines(product).filterNot { "20" in it })
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `in Spanish Argentina the day comes first`() {
        assertTrue(copiedLines(contact).contains("Cumpleaños: 01/02/1990"), "${copiedLines(contact)}")
        assertTrue(copiedLines(event).contains("Comienza: 15/01/2026 14:30"), "${copiedLines(event)}")
        assertTrue(copiedLines(product).contains("Vence: 03/04/2020, vencido"), "${copiedLines(product)}")
    }
}
