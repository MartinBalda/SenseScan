package com.sensescan.ui

import android.content.Context
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.ui.lookup.CachingProductLookup
import com.sensescan.ui.lookup.Gs1Credentials
import com.sensescan.ui.lookup.Gs1ProxySettings
import com.sensescan.ui.lookup.HttpUrlConnectionTransport
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductCache
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.ProductLookupResult
import com.sensescan.ui.lookup.gs1Source
import com.sensescan.ui.lookup.isDeviceOnline
import com.sensescan.ui.lookup.personalLabelsFile
import com.sensescan.ui.lookup.productCacheFile
import com.sensescan.ui.lookup.productLookupUserAgent

/**
 * The product lookup of one scan screen, [ScanActivity] or [ImageScanActivity]: asks for the code
 * on screen and drops every answer that belongs to an earlier one. What an answer shows and says
 * stays with the screen.
 *
 * [context] is the activity: its resources carry the language chosen inside the app.
 */
internal class ScreenProductLookup(private val context: Context, private val isSwitchedOn: () -> Boolean) {

    /** A test replaces it with a fake client, without touching a real network. */
    var client: ProductLookupClient = clientFor(context.applicationContext)

    /**
     * The token [client] returned for the lookup currently in flight, or [NO_ACTIVE_LOOKUP] when
     * none is. An answer compares its own token against it and a mismatch is dropped -- the same
     * class of stale-result bug `bcf5771` fixed before.
     */
    private var activeToken: Int = NO_ACTIVE_LOOKUP

    /**
     * Looks [content] up when it is a kind this feature looks up ([CachingProductLookup.lookupFor]),
     * dropping any lookup still in flight for whatever was on screen before. Returns true when an
     * answer (a request's, the cache's or the user's own label) is on its way to [onAnswer].
     *
     * The switch does not stop the call: [CachingProductLookup] answers from the on-device cache
     * whatever the switch says, and with the switch off it never makes a request; [onSwitchedOff]
     * runs when nothing is saved then. [onNeverLookedUp] runs for the kinds that are never asked.
     */
    fun start(
        content: ScannedContent,
        onSwitchedOff: () -> Unit,
        onNeverLookedUp: () -> Unit,
        onAnswer: (ProductLookupResult) -> Unit,
    ): Boolean {
        cancel()
        var nothingToShow = false
        val preferLocalizedName = context.resources.configuration.locales[0].language.equals(SPANISH_LANGUAGE_TAG, ignoreCase = true)
        // lookupFor sends a Spanish medicine to CIMA and a product to Open Food Facts; it returns
        // null for every other kind (and for a medicine of any other country), so nothing is asked.
        // A name the user saved for this code is answered first, with no request (see CachingProductLookup).
        val lookup = CachingProductLookup(
            client,
            ProductCache(productCacheFile(context.applicationContext)),
            labels = PersonalLabelStore(personalLabelsFile(context.applicationContext)),
        )
        activeToken = lookup.lookupFor(
            content,
            preferLocalizedName,
            isSwitchedOn(),
            onNothingToShow = {
                nothingToShow = true
                onSwitchedOff()
            },
        ) { token, result ->
            if (token == activeToken) onAnswer(result)
        } ?: run {
            onNeverLookedUp()
            return false
        }
        return !nothingToShow
    }

    /** The scan the lookup belonged to is gone: its answer must never land on the next one. */
    fun cancel() {
        activeToken = NO_ACTIVE_LOOKUP
    }

    /** A lookup still in flight must never touch a view after the screen is gone. */
    fun shutdown() {
        cancel()
        client.shutdown()
    }

    private companion object {
        /** Never a token [ProductLookupClient.lookup] actually returns (starts at 1). */
        const val NO_ACTIVE_LOOKUP = 0
        const val SPANISH_LANGUAGE_TAG = "es"

        fun clientFor(context: Context): ProductLookupClient {
            val gs1Proxy = Gs1ProxySettings.fromBuildConfig()
            val transport = HttpUrlConnectionTransport(productLookupUserAgent(context), gs1Proxy.host)
            return ProductLookupClient(
                transport = transport,
                isOnline = { isDeviceOnline(context) },
                gs1 = gs1Source(transport, Gs1Credentials.fromBuildConfig(), gs1Proxy),
            )
        }
    }
}
