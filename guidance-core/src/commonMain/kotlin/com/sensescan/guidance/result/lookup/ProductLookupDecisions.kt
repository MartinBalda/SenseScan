package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.isMedicineBySerialOnly
import com.sensescan.guidance.content.isMedicineIdentifier
import com.sensescan.guidance.content.spanishMedicineCn

/*
 * The product lookup's decisions, one copy for Android and iOS.
 * The network, the connectivity check, the cache file and the GS1 sign-in stay on each platform;
 * these say what to do with what they report.
 */

/** How many days a saved answer is used without asking again. */
const val PRODUCT_LOOKUP_FRESH_DAYS: Long = 30L

/** The connect and read timeout of one lookup request. */
const val PRODUCT_LOOKUP_TIMEOUT_MILLIS: Int = 5_000

/** The pause before the one retry of a request that failed for a passing reason. */
const val PRODUCT_LOOKUP_RETRY_DELAY_MILLIS: Long = 1_000L

/**
 * True when an answer saved on [savedEpochDay] is at most [PRODUCT_LOOKUP_FRESH_DAYS] days old.
 * One dated after [todayEpochDay] means the clock moved back, so it is not fresh.
 */
fun isSavedAnswerFresh(savedEpochDay: Long, todayEpochDay: Long): Boolean =
    todayEpochDay - savedEpochDay in 0..PRODUCT_LOOKUP_FRESH_DAYS

/**
 * True when the source is asked: the lookup switch is on and there is no fresh saved answer
 * ([savedEpochDay] is null when nothing is saved). Otherwise the saved answer, if any, is said
 * whatever its age, and nothing is asked.
 */
fun asksTheSource(lookupEnabled: Boolean, savedEpochDay: Long?, todayEpochDay: Long): Boolean =
    lookupEnabled && (savedEpochDay == null || !isSavedAnswerFresh(savedEpochDay, todayEpochDay))

/**
 * True only for a real answer from a database ([ProductLookupResult.Resolved]). A "not found" is
 * not saved, so the code is asked again later, once the source may have the product; a failure is
 * never saved.
 */
fun isSavedAfterAsking(result: ProductLookupResult): Boolean = result is ProductLookupResult.Resolved

/**
 * What is said after asking: when the request failed (no connection, or the service did not
 * answer), the [saved] answer whatever its age if there is one; otherwise [result] as it came.
 */
fun answerAfterAsking(result: ProductLookupResult, saved: ProductLookupResult?): ProductLookupResult = when (result) {
    ProductLookupResult.NoConnection, ProductLookupResult.ServiceUnavailable -> saved ?: result
    else -> result
}

/** GS1 Argentina is asked first when configured; only its product answers alone, anything else asks Open Food Facts. */
fun asksOpenFoodFactsAfterGs1(fromGs1: ProductLookupResult): Boolean = fromGs1 !is ProductLookupResult.Found

/**
 * The one answer once GS1 Argentina had no product: Open Food Facts' answer, except when it has
 * nothing. Then the licensee GS1 named, if any, is the answer; and when GS1 never answered, nobody
 * knows whether the product exists, so the answer is that the database did not respond, never "not found".
 */
fun answerAfterGs1AndOpenFoodFacts(fromGs1: ProductLookupResult, fromOpenFoodFacts: ProductLookupResult): ProductLookupResult {
    if (fromOpenFoodFacts != ProductLookupResult.NotFound) return fromOpenFoodFacts
    return when (fromGs1) {
        is ProductLookupResult.LicenseeOnly -> fromGs1
        ProductLookupResult.NoConnection, ProductLookupResult.ServiceUnavailable -> ProductLookupResult.ServiceUnavailable
        else -> fromOpenFoodFacts
    }
}

/**
 * The day an answer is saved under, given what GS1 Argentina said ([fromGs1], null when it was not
 * asked): today, except that when GS1 failed the answer is saved as already old. It still answers
 * offline and with the switch off, but the next scan asks GS1 again instead of 30 days later.
 */
fun savedDayAfterGs1(fromGs1: ProductLookupResult?, todayEpochDay: Long): Long = when (fromGs1) {
    ProductLookupResult.NoConnection, ProductLookupResult.ServiceUnavailable -> todayEpochDay - PRODUCT_LOOKUP_FRESH_DAYS - 1
    else -> todayEpochDay
}

/**
 * For a medicine no database here can look up (no Spanish national code), what the screen says
 * with the switch on: [ProductLookupResult.ProductNotSearchable] when only its serial made it a
 * medicine ([isMedicineBySerialOnly]), otherwise [ProductLookupResult.MedicineNotSearchable].
 * Null with the switch off, for a Spanish medicine, and for anything that is not a medicine.
 */
fun notSearchableMedicineResult(content: ScannedContent, lookupEnabled: Boolean): ProductLookupResult? = when {
    !lookupEnabled || !isMedicineIdentifier(content) || spanishMedicineCn(content) != null -> null
    isMedicineBySerialOnly(content) -> ProductLookupResult.ProductNotSearchable
    else -> ProductLookupResult.MedicineNotSearchable
}

/** True for an answer worth one more try after [PRODUCT_LOOKUP_RETRY_DELAY_MILLIS]: a server error or "too many requests". */
fun retriesAfterStatus(status: Int): Boolean = status == HTTP_TOO_MANY_REQUESTS || status in HTTP_SERVER_ERRORS

private const val HTTP_TOO_MANY_REQUESTS = 429
private val HTTP_SERVER_ERRORS = 500..599
