package com.sensescan.guidance.result

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [withNumericDates], the lines Copy puts on the clipboard. Expectations are
 * copied from `CopyNumericDatesTest` in `:ui-android`. Month names and numeric forms are
 * platform locale data, so dates are composed here with [formatGs1Date]; the literal dates are
 * pinned on the JVM by `NumericDatesJvmTest`.
 */
class NumericDatesTest {

    private val locale = platformLocaleOf("en", "US")
    private val english = ResultWording(WordingLanguage.ENGLISH, locale, Gs1Date(2026, 11, 25))
    private val numericPattern = "MM/dd/yyyy"

    private val expiry = Gs1Date(2020, 4, 3)
    private val product = ScannedContent.Gs1Product(
        gtin = "07790001000012",
        expiry = expiry,
        bestBefore = Gs1Date(2099, 12, 31),
        batch = "L1",
    )

    private fun copied(content: ScannedContent, lines: List<String>) = withNumericDates(english, content, lines, numericPattern)

    @Test
    fun `a GS1 expiry keeps its expired mark and best before is numeric`() {
        val shown = detailLinesFor(english, product, null)

        val lines = copied(product, shown)

        val numericExpiry = formatGs1Date(expiry, locale, numericPattern)
        val numericBestBefore = formatGs1Date(Gs1Date(2099, 12, 31), locale, numericPattern)
        assertEquals(shown.first(), lines.first())
        assertEquals(
            listOf(
                "Product code: 07790001000012",
                "Expires: $numericExpiry, expired",
                "Best before: $numericBestBefore",
                "Batch: L1",
            ),
            lines.drop(1),
        )
    }

    @Test
    fun `an expiry shown before midnight and copied after it stays numeric`() {
        val longExpiry = formatGs1Date(expiry, locale)
        val shownBeforeExpiry = listOf("Product code: 07790001000012", "Expires: $longExpiry", "Batch: L1")

        assertEquals(
            listOf("Product code: 07790001000012", "Expires: ${formatGs1Date(expiry, locale, numericPattern)}", "Batch: L1"),
            copied(product, shownBeforeExpiry),
        )
    }

    @Test
    fun `only the date lines change`() {
        val shown = detailLinesFor(english, product, BarcodeFormat.EAN_13)
        val lines = copied(product, shown)

        assertEquals(shown.size, lines.size)
        assertEquals(shown.filterNot { "20" in it }, lines.filterNot { "20" in it })
    }

    @Test
    fun `lines of a kind without dates and lines it does not own are copied as shown`() {
        val shown = listOf("Format: QR code", "Content: hello", "Product: Tea")

        assertEquals(shown, copied(ScannedContent.PlainText("hello"), shown))
    }
}
