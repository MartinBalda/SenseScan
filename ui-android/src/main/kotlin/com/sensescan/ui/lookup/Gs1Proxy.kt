package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.retriesAfterStatus
import com.sensescan.ui.BuildConfig
import java.net.MalformedURLException
import java.net.URL

/**
 * Where GS1 Argentina's answer comes from: straight from GS1 ([Gs1ArgentinaApi], with the login in
 * the build) or through SenseScan's proxy ([Gs1ProxyApi], with no login in the app). Either way the
 * answer is GS1's own status and body, read by the core's `parseGs1Response`.
 */
internal fun interface Gs1Source {
    /** The raw answer for [digits]; throws [java.io.IOException] like [HttpTransport]. */
    fun lookup(digits: String): HttpResponse

    /** Whether an answer with [status] is worth one more try; by default the rule of every source. */
    fun retriesAfter(status: Int): Boolean = retriesAfterStatus(status)
}

/**
 * The proxy's address and its optional app key. The text form never shows either, so a stray log
 * line or crash report cannot leak them.
 */
internal class Gs1ProxySettings(val url: String, val key: String) {

    /** The proxy's host, only for an `https` address that has one; null otherwise. */
    val host: String? = try {
        URL(url.trim()).takeIf { it.protocol == "https" && it.host.isNotBlank() }?.host
    } catch (malformed: MalformedURLException) {
        null
    }

    val isConfigured: Boolean get() = host != null

    override fun toString(): String = "Gs1ProxySettings(redacted)"

    companion object {
        /**
         * What the build holds: the `gs1ar.proxyUrl` and `gs1ar.proxyKey` entries of the
         * git-ignored `local.properties` for a debug build, nothing at all for a release build.
         */
        fun fromBuildConfig(): Gs1ProxySettings = Gs1ProxySettings(BuildConfig.GS1AR_PROXY_URL, BuildConfig.GS1AR_PROXY_KEY)
    }
}

/**
 * GS1 Argentina through SenseScan's proxy (`proxy/` in this repository): `GET /v1/gtin/<digits>`,
 * with the app key in `X-SenseScan-Key` when one is set. The proxy holds the GS1 login, the token,
 * the throttle and the time limits; its own answers carry no body, so the core reads every one of
 * them as «service unavailable». Nothing here logs the number, the address or the key.
 */
internal class Gs1ProxyApi(
    private val transport: HttpTransport,
    private val settings: Gs1ProxySettings,
) : Gs1Source {

    override fun lookup(digits: String): HttpResponse {
        val headers = buildMap {
            if (settings.key.isNotBlank()) put(APP_KEY_HEADER, settings.key)
            put("Accept", "application/json")
        }
        return transport.get("${settings.url.trim().trimEnd('/')}/v1/gtin/$digits", headers)
    }

    /**
     * A 503 means the proxy is overloaded and shed the lookup, and a 429 that this address is over
     * its limit: asking again would only add load. A 502 means GS1 did not answer the proxy, which
     * already waited for it: asking again only keeps the person waiting for Open Food Facts. None of
     * them is retried; other server errors get the usual one more try.
     */
    override fun retriesAfter(status: Int): Boolean = status !in NOT_RETRIED && retriesAfterStatus(status)

    private companion object {
        const val APP_KEY_HEADER = "X-SenseScan-Key"

        /** Over its limit, GS1 out of reach, overloaded. */
        val NOT_RETRIED = setOf(429, 502, 503)
    }
}

/**
 * The GS1 source for this build: the proxy when its address is set, else GS1 itself when the login
 * is, else none (the GS1 source is off).
 */
internal fun gs1Source(transport: HttpTransport, credentials: Gs1Credentials, proxy: Gs1ProxySettings): Gs1Source? =
    if (proxy.isConfigured) Gs1ProxyApi(transport, proxy) else Gs1ArgentinaApi.create(transport, credentials)
