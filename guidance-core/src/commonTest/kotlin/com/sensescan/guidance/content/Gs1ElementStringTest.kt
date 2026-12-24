package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [parseGs1ElementString] reads a GS1 DataMatrix element string offline: only
 * `01`, `17`, `15`, `10` and `21` are ever recognised, and any doubt -- an unknown or
 * repeated AI, a bad length, an invalid date, an invalid character, a missing `01`, an
 * empty variable field, or a variable field with no separator before another field --
 * rejects the whole string to plain text rather than guessing.
 */
class Gs1ElementStringTest {

    private val currentYear = 2026
    private val gtin = "07799999000124" // valid check digit, see Gs1GtinTest

    private val gs = GS_CHAR.toString()

    @Test
    fun `the tester's Data Matrix example yields gtin - expiry - batch and serial`() {
        val raw = "01${gtin}1727083110L2309A${gs}21SN0001234567"

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = gtin,
                expiry = Gs1Date(2027, 8, 31),
                bestBefore = null,
                batch = "L2309A",
                serial = "SN0001234567",
                link = null,
            ),
            parseGs1ElementString(raw, currentYear),
        )
    }

    @Test
    fun `just the GTIN alone is accepted with every other field null`() {
        val raw = "01$gtin"

        assertEquals(ScannedContent.Gs1Product(gtin = gtin), parseGs1ElementString(raw, currentYear))
    }

    @Test
    fun `a d2 symbology prefix is stripped`() {
        assertEquals(ScannedContent.Gs1Product(gtin = gtin), parseGs1ElementString("]d201$gtin", currentYear))
    }

    @Test
    fun `a Q3 symbology prefix is stripped`() {
        assertEquals(ScannedContent.Gs1Product(gtin = gtin), parseGs1ElementString("]Q301$gtin", currentYear))
    }

    @Test
    fun `a C1 symbology prefix is stripped`() {
        assertEquals(ScannedContent.Gs1Product(gtin = gtin), parseGs1ElementString("]C101$gtin", currentYear))
    }

    @Test
    fun `an e0 symbology prefix is stripped`() {
        assertEquals(ScannedContent.Gs1Product(gtin = gtin), parseGs1ElementString("]e001$gtin", currentYear))
    }

    @Test
    fun `an optional leading GS after the prefix is stripped`() {
        assertEquals(ScannedContent.Gs1Product(gtin = gtin), parseGs1ElementString("]d2$gs" + "01$gtin", currentYear))
    }

    @Test
    fun `the human-readable parenthesised form is accepted with the same rules`() {
        val raw = "(01)$gtin(17)270831(10)L2309A(21)SN0001234567"

        assertEquals(
            ScannedContent.Gs1Product(
                gtin = gtin,
                expiry = Gs1Date(2027, 8, 31),
                batch = "L2309A",
                serial = "SN0001234567",
            ),
            parseGs1ElementString(raw, currentYear),
        )
    }

    @Test
    fun `a best-before date is parsed`() {
        val raw = "01${gtin}15270831"

        assertEquals(Gs1Date(2027, 8, 31), parseGs1ElementString(raw, currentYear)?.bestBefore)
    }

    @Test
    fun `a missing 01 is rejected`() {
        assertNull(parseGs1ElementString("17270831", currentYear))
    }

    @Test
    fun `an invalid GTIN check digit is rejected`() {
        val badGtin = gtin.dropLast(1) + ((gtin.last() - '0' + 1) % 10)
        assertNull(parseGs1ElementString("01$badGtin", currentYear))
    }

    @Test
    fun `an unknown application identifier is rejected`() {
        assertNull(parseGs1ElementString("01${gtin}99SOMEVALUE", currentYear))
    }

    @Test
    fun `a repeated application identifier is rejected`() {
        // Two fixed-length AI 17 fields need no separator between them at all.
        assertNull(parseGs1ElementString("01${gtin}17270831" + "17280831", currentYear))
    }

    @Test
    fun `a truncated fixed-length field is rejected`() {
        assertNull(parseGs1ElementString("01${gtin}1727083", currentYear)) // 17 needs 6 digits, only 5 given
    }

    @Test
    fun `an invalid expiry date is rejected`() {
        assertNull(parseGs1ElementString("01${gtin}17271301", currentYear)) // month 13
    }

    @Test
    fun `a non-digit character in a date field is rejected`() {
        assertNull(parseGs1ElementString("01${gtin}1727083X", currentYear))
    }

    @Test
    fun `an empty variable field is rejected`() {
        assertNull(parseGs1ElementString("01${gtin}10$gs", currentYear))
    }

    @Test
    fun `a batch longer than 20 characters is rejected`() {
        val tooLong = "A".repeat(21)
        assertNull(parseGs1ElementString("01${gtin}10$tooLong", currentYear))
    }

    @Test
    fun `a character outside GS1 character set 82 in the batch is rejected`() {
        assertNull(parseGs1ElementString("01${gtin}10BATCH#1", currentYear)) // '#' is not in set 82
    }

    @Test
    fun `a batch immediately followed by a serial with no separator is rejected as ambiguous`() {
        // No GS between "L2309A" and "21SN0001234567": both a wrongly-swallowed batch and
        // the intended batch+serial split are individually valid, so this must never be
        // resolved by guessing which one the code actually meant.
        assertNull(parseGs1ElementString("01${gtin}10L2309A21SN0001234567", currentYear))
    }

    @Test
    fun `an expiry swallowed by a batch with no separator is rejected - not dropped`() {
        // Without the GS after the batch, "17270831" would silently become part of the batch
        // and the product would be announced with no expiry at all.
        assertNull(parseGs1ElementString("01${gtin}10ABC17270831", currentYear))
    }

    @Test
    fun `a best-before swallowed by a serial with no separator is rejected`() {
        assertNull(parseGs1ElementString("01${gtin}21SN00115270800", currentYear))
    }

    @Test
    fun `a batch that merely contains 17 followed by something that is not a date is kept`() {
        val product = parseGs1ElementString("01${gtin}10AB17XY", currentYear)

        assertEquals("AB17XY", product?.batch)
    }

    @Test
    fun `an empty string is rejected`() {
        assertNull(parseGs1ElementString("", currentYear))
    }

    @Test
    fun `a bare prefix with nothing after it is rejected`() {
        assertNull(parseGs1ElementString("]d2", currentYear))
    }

    private val kernPharma = "0108436531242879" + "21553M2VRX8D79H5" + GS_CHAR + "10B007" + GS_CHAR + "17310630" + "7126981375"

    @Test
    fun `the Kern Pharma pack with AI 712 yields the national medicine code`() {
        assertEquals(
            ScannedContent.Gs1Product(
                gtin = "08436531242879",
                expiry = Gs1Date(2031, 6, 30),
                batch = "B007",
                serial = "553M2VRX8D79H5",
                nationalMedicineCode = "6981375",
                nationalMedicineAi = "712",
            ),
            parseGs1ElementString(kernPharma, currentYear),
        )
    }

    @Test
    fun `AI 712 survives a leading GS and the d2 prefix`() {
        val expected = parseGs1ElementString(kernPharma, currentYear)
        assertEquals("6981375", expected?.nationalMedicineCode)
        assertEquals(expected, parseGs1ElementString(gs + kernPharma, currentYear))
        assertEquals(expected, parseGs1ElementString("]d2$kernPharma", currentYear))
        assertEquals(expected, parseGs1ElementString("]d2$gs$kernPharma", currentYear))
    }

    @Test
    fun `AI 712 in the human-readable form is accepted`() {
        val raw = "(01)08436531242879(21)553M2VRX8D79H5(10)B007(17)310630(712)6981375"
        assertEquals("6981375", parseGs1ElementString(raw, currentYear)?.nationalMedicineCode)
        assertEquals(parseGs1ElementString(kernPharma, currentYear), parseGs1ElementString(raw, currentYear))
    }

    @Test
    fun `a national code followed by a GS and another field ends at the GS`() {
        val raw = "01${gtin}7126981375${gs}10L1"
        assertEquals(
            ScannedContent.Gs1Product(gtin = gtin, batch = "L1", nationalMedicineCode = "6981375", nationalMedicineAi = "712"),
            parseGs1ElementString(raw, currentYear),
        )
    }

    @Test
    fun `every AI from 710 to 715 is accepted and an alphanumeric value is kept as encoded`() {
        for (ai in 710..715) {
            assertEquals(
                ScannedContent.Gs1Product(gtin = gtin, nationalMedicineCode = "AB12cd", nationalMedicineAi = "$ai"),
                parseGs1ElementString("01$gtin${ai}AB12cd", currentYear),
                "AI $ai",
            )
        }
    }

    @Test
    fun `a national code with digits that look like AI 10 or 21 is not mistaken for a missing separator`() {
        assertEquals("6101375", parseGs1ElementString("01${gtin}7126101375", currentYear)?.nationalMedicineCode)
        assertEquals("6981210", parseGs1ElementString("01${gtin}7126981210", currentYear)?.nationalMedicineCode)
    }

    @Test
    fun `a 20 character national code is accepted and 21 characters are rejected`() {
        val twenty = "1".repeat(20)
        assertEquals(twenty, parseGs1ElementString("01${gtin}712$twenty", currentYear)?.nationalMedicineCode)
        assertNull(parseGs1ElementString("01${gtin}712${twenty}1", currentYear))
        assertNull(parseGs1ElementString("01${gtin}712${twenty}1${gs}10L1", currentYear))
    }

    @Test
    fun `an unknown AI such as 91 is still rejected - with or without a national code`() {
        assertNull(parseGs1ElementString("01${gtin}91ABC", currentYear))
        assertNull(parseGs1ElementString(kernPharma + gs + "91ABC", currentYear))
        assertNull(parseGs1ElementString("01${gtin}716123", currentYear))
        assertNull(parseGs1ElementString("01${gtin}709123", currentYear))
    }

    @Test
    fun `a repeated national code AI - an empty one - or two different ones are rejected`() {
        assertNull(parseGs1ElementString("01${gtin}712123${gs}712456", currentYear))
        assertNull(parseGs1ElementString("01${gtin}712${gs}10L1", currentYear))
        assertNull(parseGs1ElementString("01${gtin}712123${gs}710456", currentYear))
    }

    @Test
    fun `a final lot that merely contains 71 plus a digit is not mistaken for a national code`() {
        val product = parseGs1ElementString("0108436531242879" + "17310630" + "10B71234", currentYear)
        assertEquals("B71234", product?.batch)
        assertNull(product?.nationalMedicineCode)
    }

    @Test
    fun `a final serial that merely contains 713 is not mistaken for a national code`() {
        val product = parseGs1ElementString(
            "0108470006773819" + "17280531" + "10BA2588" + gs + "2112L9MP713SF",
            currentYear,
        )
        assertEquals("12L9MP713SF", product?.serial)
        assertNull(product?.nationalMedicineCode)
    }


    // -- Weight and price (GS1 DataBar Expanded on weighed food) ----------------------------

    private val freshGtin = "09521234543213" // valid check digit; the tester's DataBar Expanded image

    @Test
    fun `the DataBar Expanded image with net weight and best-before is read`() {
        assertEquals(
            ScannedContent.Gs1Product(
                gtin = freshGtin,
                bestBefore = Gs1Date(2026, 12, 15),
                netWeightKg = Gs1Decimal("000750", 3),
            ),
            parseGs1ElementString("(01)$freshGtin(3103)000750(15)261215", currentYear),
        )
    }

    @Test
    fun `net weight is read in the concatenated form too`() {
        assertEquals(
            ScannedContent.Gs1Product(gtin = freshGtin, netWeightKg = Gs1Decimal("001250", 2), bestBefore = Gs1Date(2026, 12, 15)),
            parseGs1ElementString("01${freshGtin}310200125015261215", currentYear),
        )
    }

    @Test
    fun `a price in local currency is read with its decimals`() {
        assertEquals(
            ScannedContent.Gs1Product(
                gtin = freshGtin,
                netWeightKg = Gs1Decimal("000750", 3),
                price = Gs1Price(Gs1Decimal("123450", 2)),
            ),
            parseGs1ElementString("01${freshGtin}3103000750" + "3922123450", currentYear),
        )
    }

    @Test
    fun `a price with its ISO currency code is read`() {
        assertEquals(
            ScannedContent.Gs1Product(gtin = freshGtin, price = Gs1Price(Gs1Decimal("4599", 2), currencyCode = "032")),
            parseGs1ElementString("(01)$freshGtin(3932)0324599", currentYear),
        )
    }

    @Test
    fun `a price followed by a separator and a batch is read`() {
        assertEquals(
            ScannedContent.Gs1Product(gtin = freshGtin, price = Gs1Price(Gs1Decimal("1500", 0)), batch = "L7"),
            parseGs1ElementString("01${freshGtin}3920" + "1500" + gs + "10L7", currentYear),
        )
    }

    @Test
    fun `a weight with more than five decimals is rejected`() {
        assertNull(parseGs1ElementString("(01)$freshGtin(3106)000750", currentYear))
    }

    @Test
    fun `a weight that is not six digits is rejected`() {
        assertNull(parseGs1ElementString("(01)$freshGtin(3103)00075A", currentYear))
        assertNull(parseGs1ElementString("01${freshGtin}310300075", currentYear))
    }

    @Test
    fun `two weights or two prices are a doubt and are rejected`() {
        assertNull(parseGs1ElementString("(01)$freshGtin(3103)000750(3102)000075", currentYear))
        assertNull(parseGs1ElementString("(01)$freshGtin(3922)1500(3932)0321500", currentYear))
    }

    @Test
    fun `a price that is not digits or too long or without amount is rejected`() {
        assertNull(parseGs1ElementString("(01)$freshGtin(3922)12A0", currentYear))
        assertNull(parseGs1ElementString("(01)$freshGtin(3922)1234567890123456", currentYear))
        assertNull(parseGs1ElementString("(01)$freshGtin(3932)032", currentYear))
    }

    @Test
    fun `a price that swallowed a following date is rejected`() {
        assertNull(parseGs1ElementString("01${freshGtin}3922" + "1500" + "15261215", currentYear))
    }

    @Test
    fun `a price with more decimals than digits is rejected`() {
        assertNull(parseGs1ElementString("(01)$freshGtin(3925)12", currentYear))
    }

    @Test
    fun `a weight in pounds or any other measure is still rejected`() {
        assertNull(parseGs1ElementString("(01)$freshGtin(3203)001650", currentYear))
        assertNull(parseGs1ElementString("01${freshGtin}3203001650", currentYear))
    }
}

/**
 * [looksLikeGs1ElementString] is a much cheaper, non-validating shape check used only to
 * tell a GS1-looking string [parseGs1ElementString] rejected apart from ordinary plain
 * text (the "unreadable product data" wording, not read as if it were unrelated text).
 * It never checks the GTIN digit, dates or separators the real parser checks.
 */
class LooksLikeGs1ElementStringTest {

    private val gtin = "07799999000124"
    private val gs = GS_CHAR.toString()

    @Test
    fun `the tester's Data Matrix example looks like a GS1 element string`() {
        val raw = "01${gtin}1727083110L2309A${gs}21SN0001234567"
        assertTrue(looksLikeGs1ElementString(raw))
    }

    @Test
    fun `bare 01 plus 14 digits looks like a GS1 element string`() {
        assertTrue(looksLikeGs1ElementString("01$gtin"))
    }

    @Test
    fun `the parenthesised 01 form looks like a GS1 element string`() {
        assertTrue(looksLikeGs1ElementString("(01)$gtin"))
    }

    @Test
    fun `a d2 symbology prefix is still recognised`() {
        assertTrue(looksLikeGs1ElementString("]d201$gtin"))
    }

    @Test
    fun `a leading GS after the prefix is still recognised`() {
        assertTrue(looksLikeGs1ElementString("]d2$gs" + "01$gtin"))
    }

    @Test
    fun `a 13-digit EAN does not look like a GS1 element string`() {
        assertFalse(looksLikeGs1ElementString("4006381333931"))
    }

    @Test
    fun `a URL does not look like a GS1 element string`() {
        assertFalse(looksLikeGs1ElementString("https://example.com/01/$gtin"))
    }

    @Test
    fun `plain text does not look like a GS1 element string`() {
        assertFalse(looksLikeGs1ElementString("hello world"))
    }

    @Test
    fun `01 with fewer than 14 digits does not look like a GS1 element string`() {
        assertFalse(looksLikeGs1ElementString("01123"))
    }

    @Test
    fun `an empty string does not look like a GS1 element string`() {
        assertFalse(looksLikeGs1ElementString(""))
    }
}
