package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The lookup decisions both platforms took on their own:
// when a saved answer is used, what is saved and said after asking, which source answers, and
// when a request is tried again.
class ProductLookupDecisionsTest {

    private val found = ProductLookupResult.Found("Agua", null, null)
    private val savedFound = ProductLookupResult.Found("Agua vieja", null, null)

    @Test
    fun `a saved answer is fresh for 30 days and never when dated in the future`() {
        assertEquals(30L, PRODUCT_LOOKUP_FRESH_DAYS)
        assertTrue(isSavedAnswerFresh(savedEpochDay = 100, todayEpochDay = 100))
        assertTrue(isSavedAnswerFresh(savedEpochDay = 100, todayEpochDay = 130))
        assertFalse(isSavedAnswerFresh(savedEpochDay = 100, todayEpochDay = 131))
        assertFalse(isSavedAnswerFresh(savedEpochDay = 100, todayEpochDay = 99))
    }

    @Test
    fun `nothing is asked with the switch off or with a fresh saved answer`() {
        assertFalse(asksTheSource(lookupEnabled = false, savedEpochDay = null, todayEpochDay = 100))
        assertFalse(asksTheSource(lookupEnabled = false, savedEpochDay = 1, todayEpochDay = 100))
        assertFalse(asksTheSource(lookupEnabled = true, savedEpochDay = 90, todayEpochDay = 100))
        assertTrue(asksTheSource(lookupEnabled = true, savedEpochDay = 50, todayEpochDay = 100))
        assertTrue(asksTheSource(lookupEnabled = true, savedEpochDay = null, todayEpochDay = 100))
        assertTrue(asksTheSource(lookupEnabled = true, savedEpochDay = 101, todayEpochDay = 100))
    }

    @Test
    fun `only a real answer from a database is saved`() {
        assertTrue(isSavedAfterAsking(found))
        assertTrue(isSavedAfterAsking(ProductLookupResult.MedicineFound("X", null, null, null, null)))
        listOf(
            ProductLookupResult.NotFound,
            ProductLookupResult.MedicineNotFound,
            ProductLookupResult.NoConnection,
            ProductLookupResult.ServiceUnavailable,
            ProductLookupResult.LicenseeOnly("Acme"),
            ProductLookupResult.PersonalLabel("Mío"),
            ProductLookupResult.MedicineNotSearchable,
            ProductLookupResult.ProductNotSearchable,
        ).forEach { assertFalse(isSavedAfterAsking(it), "$it") }
    }

    @Test
    fun `a failed request says the saved answer whatever its age and otherwise the failure`() {
        assertEquals(savedFound, answerAfterAsking(ProductLookupResult.NoConnection, savedFound))
        assertEquals(savedFound, answerAfterAsking(ProductLookupResult.ServiceUnavailable, savedFound))
        assertEquals(ProductLookupResult.NoConnection, answerAfterAsking(ProductLookupResult.NoConnection, null))
        assertEquals(ProductLookupResult.ServiceUnavailable, answerAfterAsking(ProductLookupResult.ServiceUnavailable, null))
    }

    @Test
    fun `any other answer is said as it came even with an older answer saved`() {
        assertEquals(found, answerAfterAsking(found, savedFound))
        assertEquals(ProductLookupResult.NotFound, answerAfterAsking(ProductLookupResult.NotFound, savedFound))
        assertEquals(ProductLookupResult.LicenseeOnly("Acme"), answerAfterAsking(ProductLookupResult.LicenseeOnly("Acme"), savedFound))
    }

    @Test
    fun `GS1 Argentina's product answers alone and anything else asks Open Food Facts`() {
        val gs1Found = ProductLookupResult.Found("Colonia", null, null, ProductType.GS1_AR)
        assertFalse(asksOpenFoodFactsAfterGs1(gs1Found))
        listOf(ProductLookupResult.NotFound, ProductLookupResult.LicenseeOnly("Acme"), ProductLookupResult.ServiceUnavailable, ProductLookupResult.NoConnection)
            .forEach { assertTrue(asksOpenFoodFactsAfterGs1(it), "$it") }
    }

    @Test
    fun `the licensee GS1 named answers only when Open Food Facts has nothing`() {
        val licensee = ProductLookupResult.LicenseeOnly("Acme")
        assertEquals(licensee, answerAfterGs1AndOpenFoodFacts(licensee, ProductLookupResult.NotFound))
        assertEquals(found, answerAfterGs1AndOpenFoodFacts(licensee, found))
        assertEquals(ProductLookupResult.ServiceUnavailable, answerAfterGs1AndOpenFoodFacts(licensee, ProductLookupResult.ServiceUnavailable))
        assertEquals(ProductLookupResult.NotFound, answerAfterGs1AndOpenFoodFacts(ProductLookupResult.NotFound, ProductLookupResult.NotFound))
        assertEquals(found, answerAfterGs1AndOpenFoodFacts(ProductLookupResult.ServiceUnavailable, found))
    }

    @Test
    fun `a product is not said to be missing when GS1 Argentina never answered`() {
        listOf(ProductLookupResult.ServiceUnavailable, ProductLookupResult.NoConnection).forEach { failed ->
            assertEquals(ProductLookupResult.ServiceUnavailable, answerAfterGs1AndOpenFoodFacts(failed, ProductLookupResult.NotFound), "$failed")
            assertEquals(ProductLookupResult.NoConnection, answerAfterGs1AndOpenFoodFacts(failed, ProductLookupResult.NoConnection), "$failed")
        }
    }

    @Test
    fun `an answer given because GS1 Argentina failed is saved as already old so it is asked again`() {
        listOf(ProductLookupResult.ServiceUnavailable, ProductLookupResult.NoConnection).forEach {
            val day = savedDayAfterGs1(it, todayEpochDay = 20_000)
            assertFalse(isSavedAnswerFresh(day, todayEpochDay = 20_000), "$it")
            assertTrue(asksTheSource(lookupEnabled = true, savedEpochDay = day, todayEpochDay = 20_000), "$it")
        }
    }

    @Test
    fun `an answer is saved under today when GS1 Argentina answered or was not asked`() {
        listOf(null, found, ProductLookupResult.NotFound, ProductLookupResult.LicenseeOnly("Acme"))
            .forEach { assertEquals(20_000L, savedDayAfterGs1(it, todayEpochDay = 20_000), "$it") }
    }

    @Test
    fun `a medicine with no Spanish code says it cannot be searched only with the switch on`() {
        val french = ScannedContent.Gs1Product(gtin = "03400930000000", expiry = Gs1Date(2028, 5, 31), serial = "S1", batch = "B1")
        assertEquals(ProductLookupResult.MedicineNotSearchable, notSearchableMedicineResult(french, lookupEnabled = true))
        assertNull(notSearchableMedicineResult(french, lookupEnabled = false))
        assertNull(notSearchableMedicineResult(ScannedContent.PlainText("hola"), lookupEnabled = true))
    }

    @Test
    fun `a code that is a medicine only by its serial is worded as a product`() {
        val serialOnly = ScannedContent.Gs1Product(gtin = "07622300123456", serial = "S1")
        assertEquals(ProductLookupResult.ProductNotSearchable, notSearchableMedicineResult(serialOnly, lookupEnabled = true))
    }

    @Test
    fun `a request is tried once more after a second on a server error or too many requests`() {
        assertEquals(1_000L, PRODUCT_LOOKUP_RETRY_DELAY_MILLIS)
        assertEquals(5_000, PRODUCT_LOOKUP_TIMEOUT_MILLIS)
        listOf(429, 500, 502, 503, 599).forEach { assertTrue(retriesAfterStatus(it), "$it") }
        listOf(200, 204, 301, 400, 401, 404, 428, 430, 600).forEach { assertFalse(retriesAfterStatus(it), "$it") }
    }
}
