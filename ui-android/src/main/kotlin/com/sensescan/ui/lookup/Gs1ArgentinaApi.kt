package com.sensescan.ui.lookup

import com.sensescan.ui.BuildConfig
import java.io.IOException
import java.net.URLEncoder
import org.json.JSONException
import org.json.JSONObject

/**
 * The GS1 Argentina API address and login. The text form never shows any of it, so a stray log
 * line or crash report cannot leak the credentials.
 */
internal class Gs1Credentials(val baseUrl: String, val user: String, val password: String) {

    val isConfigured: Boolean get() = baseUrl.isNotBlank() && user.isNotBlank() && password.isNotBlank()

    override fun toString(): String = "Gs1Credentials(redacted)"

    companion object {
        /**
         * What the build holds: the three `gs1ar.*` entries of the git-ignored `local.properties`
         * for a debug build, nothing at all for a release build.
         */
        fun fromBuildConfig(): Gs1Credentials =
            Gs1Credentials(BuildConfig.GS1AR_BASE_URL, BuildConfig.GS1AR_USER, BuildConfig.GS1AR_PASSWORD)
    }
}

/**
 * The GS1 Argentina product API (`POST /v2/api/Producto/ConsultaGTIN`), reached through the same
 * injectable [HttpTransport] as every other source.
 *
 * - **Token:** `POST /token` with the login as a form (`grant_type=password`), kept in memory until
 *   a minute before its `expires_in`; it is never written anywhere. A lookup answered 401 gets one
 *   new token and one retry; a second 401 is the answer.
 * - **Throttle:** the manual asks for 300 to 500 ms between requests, so each request, the token
 *   one included, waits until [MIN_GAP_MILLIS] have passed since the previous one ended
 *   ([pause] and [nowMillis] are injected so a test needs no real wait).
 * - **Failures:** a token the server refuses or cannot be read is returned as the lookup's own
 *   answer (its status, no body), so [ProductLookupClient] decides retry and wording exactly as for
 *   any other source: a 5xx or an unreadable token is transient, a refused login is not.
 *
 * Nothing here logs the barcode, the URL, the token, the credentials or any body. Calls are
 * serialized: the client runs them on one background thread anyway.
 */
internal class Gs1ArgentinaApi(
    private val transport: HttpTransport,
    private val credentials: Gs1Credentials,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val pause: (Long) -> Unit = { millis -> Thread.sleep(millis) },
) : Gs1Source {

    private var token: String? = null
    private var tokenValidUntilMillis = 0L
    private var lastRequestEndedMillis: Long? = null

    /** The raw answer for [digits]; throws [IOException] like [HttpTransport]. */
    @Synchronized
    override fun lookup(digits: String): HttpResponse {
        val first = authorize()
        if (first is Auth.Refused) return first.response
        val response = send(digits, (first as Auth.Token).value)
        if (response.statusCode != HTTP_UNAUTHORIZED) return response

        token = null
        val second = authorize()
        if (second is Auth.Refused) return second.response
        return send(digits, (second as Auth.Token).value)
    }

    private fun send(digits: String, bearer: String): HttpResponse = throttled {
        transport.post(
            url = "${credentials.baseUrl.trimEnd('/')}/v2/api/Producto/ConsultaGTIN?GTIN=$digits",
            headers = mapOf("Authorization" to "Bearer $bearer", "Accept" to "application/json"),
            body = "",
        )
    }

    private fun authorize(): Auth {
        val saved = token
        if (saved != null && nowMillis() < tokenValidUntilMillis) return Auth.Token(saved)
        token = null

        val form = listOf("username" to credentials.user, "password" to credentials.password, "grant_type" to "password")
            .joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8")}" }
        val response = throttled {
            transport.post(
                url = "${credentials.baseUrl.trimEnd('/')}/token",
                headers = mapOf("Content-Type" to "application/x-www-form-urlencoded", "Accept" to "application/json"),
                body = form,
            )
        }
        if (response.statusCode !in HTTP_OK_RANGE) return Auth.Refused(HttpResponse(response.statusCode, ""))

        val parsed = try {
            val json = JSONObject(response.body)
            val access = if (json.isNull(ACCESS_TOKEN)) "" else json.optString(ACCESS_TOKEN, "")
            val lifetimeSeconds = json.optLong(EXPIRES_IN, 0L)
            if (access.isBlank() || lifetimeSeconds <= 0L) null else access to lifetimeSeconds
        } catch (malformed: JSONException) {
            null
        } ?: return Auth.Refused(HttpResponse(HTTP_BAD_GATEWAY, ""))

        token = parsed.first
        tokenValidUntilMillis = nowMillis() + maxOf(0L, parsed.second - EXPIRY_MARGIN_SECONDS) * MILLIS_PER_SECOND
        return Auth.Token(parsed.first)
    }

    /** Runs one request after the minimum gap since the previous one ended; the gap restarts when it ends. */
    private fun <T> throttled(request: () -> T): T {
        lastRequestEndedMillis?.let { ended ->
            val wait = MIN_GAP_MILLIS - (nowMillis() - ended)
            if (wait > 0) {
                try {
                    pause(wait)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("interrupted")
                }
            }
        }
        try {
            return request()
        } finally {
            lastRequestEndedMillis = nowMillis()
        }
    }

    private sealed interface Auth {
        class Token(val value: String) : Auth

        class Refused(val response: HttpResponse) : Auth
    }

    companion object {
        /** The API for [credentials], or null -- the GS1 source is off -- unless all three entries are set. */
        fun create(transport: HttpTransport, credentials: Gs1Credentials): Gs1ArgentinaApi? =
            if (credentials.isConfigured) Gs1ArgentinaApi(transport, credentials) else null

        const val MIN_GAP_MILLIS = 300L
        private const val EXPIRY_MARGIN_SECONDS = 60L
        private const val MILLIS_PER_SECOND = 1_000L
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_BAD_GATEWAY = 502
        private val HTTP_OK_RANGE = 200..299
        private const val ACCESS_TOKEN = "access_token"
        private const val EXPIRES_IN = "expires_in"
    }
}
