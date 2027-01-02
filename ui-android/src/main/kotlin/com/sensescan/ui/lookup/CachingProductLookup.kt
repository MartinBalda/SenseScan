package com.sensescan.ui.lookup

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.spanishMedicineCn
import com.sensescan.guidance.result.lookup.PRODUCT_LOOKUP_FRESH_DAYS
import com.sensescan.guidance.result.lookup.answerAfterAsking
import com.sensescan.guidance.result.lookup.answerAfterGs1AndOpenFoodFacts
import com.sensescan.guidance.result.lookup.asksOpenFoodFactsAfterGs1
import com.sensescan.guidance.result.lookup.asksTheSource
import com.sensescan.guidance.result.lookup.isLookupableBarcode
import com.sensescan.guidance.result.lookup.isSavedAfterAsking
import com.sensescan.guidance.result.lookup.notSearchableMedicineResult
import com.sensescan.guidance.result.lookup.personalLabelKeyFor
import com.sensescan.guidance.result.lookup.savedDayAfterGs1

/**
 * The product lookup the scan screens use: [client] plus the on-device [cache], per the
 * agreed behaviour table.
 *
 * - **Switch on, online:** a saved product at most [FRESH_DAYS] days old (and not dated in the
 *   future, which means the clock moved back) answers with no
 *   request; otherwise [client] is asked and a [ProductLookupResult.Found] is saved.
 * - **Switch on, offline or any error:** a saved product answers whatever its age;
 *   without one, [ProductLookupResult.NoConnection] (device offline) or
 *   [ProductLookupResult.ServiceUnavailable] (service failed) is reported; neither is ever saved.
 * - **Switch off:** a saved product answers whatever its age; otherwise nothing is
 *   delivered at all. [client] is never asked and nothing is ever saved.
 *
 * A product code is asked of GS1 Argentina first when it is configured (see [askSources]), Open Food Facts after.
 * Only a real answer (`Found`, or a CIMA `MedicineFound`) is saved, so a `NotFound` is asked again later, once the source may
 * have the product. An Open Food Facts answer given because GS1 failed is saved as already old ([savedDayAfterGs1]), so it
 * answers offline and GS1 is asked again on the next scan. [epochDay] is the clock, injected so tests are deterministic.
 *
 * Token and delivery semantics are [ProductLookupClient]'s: [lookup] returns a token
 * synchronously and delivers (when it delivers) on the main thread, later, through the
 * client's own poster, so a caller can store the token before any result arrives.
 * [onNothingToShow] is called, synchronously on the caller's thread, in exactly the one case
 * where the switch is off and nothing is saved for a code that would otherwise be looked up:
 * the result screens use it to say the lookup is off. It is never called otherwise.
 *
 * A personal label ([PersonalLabelStore]) saved for the code comes before all of the above: it is
 * delivered as [ProductLookupResult.PersonalLabel] with no request, no cache read and no
 * switch-off hint, whatever the switch says.
 *
 * Tokens come from the client's own counter, so they never collide with its own. The decisions
 * themselves (freshness, what is saved and said, which source answers) live in the core
 * (`ProductLookupDecisions.kt`), shared with iOS.
 */
internal class CachingProductLookup(
    private val client: ProductLookupClient,
    private val cache: ProductCache,
    private val epochDay: () -> Long = { System.currentTimeMillis() / MILLIS_PER_DAY },
    private val labels: PersonalLabelStore? = null,
) {

    /**
     * The lookup for whatever [content] is: an ordinary product code goes to Open Food Facts
     * ([lookup]); a Spanish medicine ([spanishMedicineCn]) goes to CIMA (AEMPS), kept in the cache
     * under its own `cn:` key ([medicineCacheKey]) with the same rules as a product. Returns null
     * (nothing asked, nothing delivered) for every other kind. A medicine of any other country is
     * never looked up anywhere and a medicine is never sent to Open Food Facts; with the switch on
     * it is answered [ProductLookupResult.MedicineNotSearchable] so the screen can say why, or
     * [ProductLookupResult.ProductNotSearchable] when only its serial made it one ([isMedicineBySerialOnly]).
     */
    fun lookupFor(
        content: ScannedContent,
        preferLocalizedName: Boolean,
        lookupEnabled: Boolean,
        onNothingToShow: () -> Unit = {},
        onResult: (token: Int, result: ProductLookupResult) -> Unit,
    ): Int? {
        // The user's own name for this code is said instead of any lookup: no request, no cache,
        // with the switch on or off, for a medicine too.
        personalLabelKeyFor(content)?.let { key -> labels?.get(key) }?.let { name ->
            val token = client.newToken()
            client.postToMain { onResult(token, ProductLookupResult.PersonalLabel(name)) }
            return token
        }
        productLookupDigitsFor(content)?.let { digits ->
            return lookup(digits, preferLocalizedName, lookupEnabled, onNothingToShow, onResult)
        }
        val cn = spanishMedicineCn(content) ?: return notSearchableMedicine(content, lookupEnabled, onResult)
        return cachedLookup(medicineCacheKey(cn), false, lookupEnabled, true, onNothingToShow, onResult) { done ->
            client.lookupMedicine(cn) { token, result -> done(token, result, epochDay()) }
        }
    }

    /**
     * A medicine with no Spanish national code cannot be looked up anywhere: with the switch on, say
     * so ([ProductLookupResult.MedicineNotSearchable], no request, nothing saved); with it off, or
     * for a code that is not a medicine, nothing is delivered (null), as before.
     */
    private fun notSearchableMedicine(
        content: ScannedContent,
        lookupEnabled: Boolean,
        onResult: (token: Int, result: ProductLookupResult) -> Unit,
    ): Int? {
        val result = notSearchableMedicineResult(content, lookupEnabled)?.toClient() ?: return null
        val token = client.newToken()
        client.postToMain { onResult(token, result) }
        return token
    }

    fun lookup(
        digits: String,
        preferLocalizedName: Boolean,
        lookupEnabled: Boolean,
        onNothingToShow: () -> Unit = {},
        onResult: (token: Int, result: ProductLookupResult) -> Unit,
    ): Int = cachedLookup(digits, preferLocalizedName, lookupEnabled, isLookupableBarcode(digits), onNothingToShow, onResult) { done ->
        askSources(digits, preferLocalizedName, done)
    }

    /**
     * GS1 Argentina first, when it is configured: its product answers alone. When it has no product
     * (a message, or a licensee only) or fails, Open Food Facts is asked next; if that has nothing
     * either and GS1 named the licensee, the licensee is the answer; if GS1 failed, the failure is;
     * otherwise the usual outcome.
     * The caller gets the first request's token for the one result, so a stale-token check still works,
     * and the day to save it under ([savedDayAfterGs1]).
     */
    private fun askSources(
        digits: String,
        preferLocalizedName: Boolean,
        done: (token: Int, result: ProductLookupResult, savedDay: Long) -> Unit,
    ): Int {
        if (!client.gs1Enabled) return client.lookup(digits, preferLocalizedName) { token, result -> done(token, result, epochDay()) }
        return client.lookupGs1(digits) { token, fromGs1 ->
            if (!asksOpenFoodFactsAfterGs1(fromGs1.toCore())) {
                done(token, fromGs1, epochDay())
            } else {
                client.lookup(digits, preferLocalizedName) { _, fromOff ->
                    val answer = answerAfterGs1AndOpenFoodFacts(fromGs1.toCore(), fromOff.toCore()).toClient()
                    done(token, answer, savedDayAfterGs1(fromGs1.toCore(), epochDay()))
                }
            }
        }
    }

    /**
     * The behaviour table above for the entry saved under [key]. [askable] says whether the
     * switch-off hint applies when nothing is saved; [ask] sends the real request and says the day
     * its answer is saved under.
     */
    private fun cachedLookup(
        key: String,
        preferLocalizedName: Boolean,
        lookupEnabled: Boolean,
        askable: Boolean,
        onNothingToShow: () -> Unit,
        onResult: (token: Int, result: ProductLookupResult) -> Unit,
        ask: ((token: Int, result: ProductLookupResult, savedDay: Long) -> Unit) -> Int,
    ): Int {
        val saved = cache.get(key, preferLocalizedName)
        if (!asksTheSource(lookupEnabled, saved?.epochDay, epochDay())) {
            val token = client.newToken()
            if (saved != null) {
                client.postToMain { onResult(token, saved.product) }
            } else if (!lookupEnabled && askable) {
                onNothingToShow()
            }
            return token
        }
        val clearCountAtStart = cache.clearCount()
        return ask { token, result, savedDay ->
            // The cache keeps only a Resolved answer; the core says which answers are saved.
            (result as? ProductLookupResult.Resolved)?.takeIf { isSavedAfterAsking(it.toCore()) }?.let { resolved ->
                cache.put(key, preferLocalizedName, resolved, savedDay, clearCountAtStart)
            }
            onResult(token, answerAfterAsking(result.toCore(), saved?.product?.toCore()).toClient())
        }
    }

    companion object {
        const val MILLIS_PER_DAY = 86_400_000L
        const val FRESH_DAYS = PRODUCT_LOOKUP_FRESH_DAYS
    }
}
