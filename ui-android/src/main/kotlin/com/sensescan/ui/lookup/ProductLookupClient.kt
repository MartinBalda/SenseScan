package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.PRODUCT_LOOKUP_RETRY_DELAY_MILLIS
import com.sensescan.guidance.result.lookup.isLookupableBarcode
import com.sensescan.guidance.result.lookup.retriesAfterStatus
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Looks up one product barcode on Open Food Facts (or in GS1 Argentina, see [lookupGs1], or one
 * Spanish medicine code in CIMA, see [lookupMedicine]), off the main thread, through an
 * injectable [transport] so a JVM test never touches a real socket.
 *
 * [lookup] validates and, if valid, submits the fetch to [backgroundExecutor]
 * (single-threaded by default, per this feature's scope note), then delivers the result
 * to [onResult] through [mainThreadPoster] -- a real [Handler] posting to the main
 * looper in production, a same-thread `{ it.run() }` in tests. It returns a token
 * *synchronously*, before any of that runs; [onResult] is always called back with that
 * same token, so a caller whose screen has since moved on (a new scan, "Scan again",
 * "Choose another image", destroy -- see `ScanActivity`/`ImageScanActivity`'s own
 * wiring) can compare the token it is still waiting on and drop a late result instead of
 * showing it against the wrong scan (the same class of bug `bcf5771` fixed before).
 *
 * Per this feature's input-validation rule, digits [isLookupableBarcode] refuses are
 * never fetched at all: [lookup] still returns a token (so the caller's bookkeeping
 * stays uniform), but neither the transport nor [onResult] is ever touched for it.
 *
 * **Retry and wording:** a transient failure -- an [java.io.IOException] (timeouts
 * included), an HTTP 5xx or a 429 -- is retried once after [RETRY_DELAY_MILLIS], so two
 * attempts at most; a 404, any other 4xx, a malformed body and a device that is offline
 * are never retried. A failure is delivered as [ProductLookupResult.NoConnection] when
 * [isOnline] says the device is offline and as [ProductLookupResult.ServiceUnavailable]
 * otherwise. [isOnline] and [pause] are injected so a JVM test needs neither a network nor
 * a real wait; the pause runs on [backgroundExecutor], and an interrupt (see [shutdown])
 * cuts it short without a second attempt.
 *
 * Diagnostics: only the outcome kind, how long the lookup took, the failure's exception
 * class name, the attempt number and the HTTP status are logged -- never the barcode, the
 * URL or the body, this feature's own constraint.
 *
 * **Failure policy** (P4 review finding (1)): the background task used to catch only
 * [java.io.IOException], so anything else the transport or [parseProductLookupResponse]
 * threw -- a bug ([RuntimeException]), a host stripping the `INTERNET` permission
 * ([SecurityException]) -- escaped [execute] entirely: [onResult] was never called, and
 * the exception surfaced on [backgroundExecutor]'s own thread with nobody expecting it.
 * Every [Exception] is now caught and delivered as a failure result ([ProductLookupResult.NoConnection]
 * or [ProductLookupResult.ServiceUnavailable]), the same outcome an [java.io.IOException] already meant: from the caller's point of
 * view, "the transport misbehaved" and "the network failed" both mean the same thing --
 * this lookup could not be completed, try again.
 *
 * An [Error] is deliberately not folded into that same handling, unlike
 * `shouldRethrowLiveZxingFailure` in `scanner-android`'s `LiveZxingFailurePolicy` (whose
 * narrower boundary -- swallow only a [RuntimeException], rethrow everything else --
 * fits a decode attempt that legitimately throws checked failures ZXing itself is
 * documented to throw). Here, every checked or unchecked [Exception] is a legitimate
 * "no connection" outcome, but an [Error] such as [OutOfMemoryError] or
 * [StackOverflowError] signals a real VM-level problem, not a failed lookup, and hiding
 * it behind an ordinary failure result would be exactly the mistake
 * that KDoc warns against. A failure result is still delivered first
 * -- the caller is waiting on this token and must not be left hanging forever -- and the
 * [Error] is then rethrown so it still surfaces instead of being swallowed.
 *
 * [lookup] itself never throws on the caller's thread: after [shutdown], or if
 * [backgroundExecutor] otherwise refuses new work, [Executor.execute] throws
 * [RejectedExecutionException] synchronously, before this task ever ran -- caught here
 * so a lookup requested after teardown is simply a no-op (a token is still returned, for
 * the caller's uniform bookkeeping, but [onResult] never fires for it), the same
 * contract a digit string [isLookupableBarcode] refuses already has.
 */
internal class ProductLookupClient(
    private val transport: HttpTransport,
    private val backgroundExecutor: Executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "product-lookup").apply { isDaemon = true }
    },
    private val isOnline: () -> Boolean = { true },
    private val pause: (Long) -> Unit = { millis -> Thread.sleep(millis) },
    private val gs1: Gs1Source? = null,
    private val mainThreadPoster: (Runnable) -> Unit = { runnable -> Handler(Looper.getMainLooper()).post(runnable) },
) {

    private val nextToken = AtomicInteger(0)

    fun lookup(digits: String, preferLocalizedName: Boolean, onResult: (token: Int, result: ProductLookupResult) -> Unit): Int {
        val url = productLookupUrl(digits)
        val request = url?.let { { transport.fetch(it) } }
        return submit(request, { status, body -> parseProductLookupResponse(status, body, preferLocalizedName) }, onResult)
    }

    /** Whether the GS1 Argentina source is configured (the proxy or the login); without it [lookupGs1] asks nothing. */
    val gs1Enabled: Boolean get() = gs1 != null

    /**
     * Looks up [digits] in GS1 Argentina ([Gs1Source]: the proxy or GS1 itself), with exactly the
     * threading, token, retry and failure rules of [lookup]. Digits [isLookupableBarcode] refuses, and
     * a client without a GS1 source, are never sent: a token is still returned but [onResult] never fires.
     */
    fun lookupGs1(digits: String, onResult: (token: Int, result: ProductLookupResult) -> Unit): Int {
        val api = gs1
        val request = if (api != null && isLookupableBarcode(digits)) ({ api.lookup(digits) }) else null
        return submit(request, { status, body -> parseGs1Response(status, body) }, onResult, retries = { status -> api?.retriesAfter(status) ?: false })
    }

    /**
     * Looks up the six digit Spanish national code [cn] in CIMA (AEMPS), with exactly the
     * threading, token, retry and failure rules of [lookup]: a second endpoint, not a second
     * client. A [cn] that is not six digits is never fetched ([cimaMedicineUrl]).
     */
    fun lookupMedicine(cn: String, onResult: (token: Int, result: ProductLookupResult) -> Unit): Int =
        submit(cimaMedicineUrl(cn)?.let { url -> { transport.fetch(url) } }, { status, body -> parseMedicineResponse(status, body, cn) }, onResult)

    /** The shared body of [lookup], [lookupMedicine] and [lookupGs1]; a null [request] means the input was refused. */
    private fun submit(
        request: (() -> HttpResponse)?,
        parse: (status: Int, body: String) -> ProductLookupResult,
        onResult: (token: Int, result: ProductLookupResult) -> Unit,
        retries: (status: Int) -> Boolean = ::retriesAfterStatus,
    ): Int {
        val token = nextToken.incrementAndGet()
        if (request == null) return token

        try {
            backgroundExecutor.execute {
                val startedAtNanos = System.nanoTime()
                try {
                    deliver(token, fetchWithRetry(request, parse, retries), startedAtNanos, onResult)
                } catch (error: Error) {
                    // Deliver first -- the caller is still waiting on this token -- then
                    // rethrow: a VM-level problem must never be hidden behind an ordinary
                    // failure outcome. See this class's own KDoc for why this differs
                    // from the plain Exception handling in [attemptFetch].
                    deliver(token, Attempt(failureResult(), error.javaClass.simpleName, 1, null, false), startedAtNanos, onResult)
                    throw error
                }
            }
        } catch (rejected: RejectedExecutionException) {
            // shutdown() already happened (or backgroundExecutor otherwise refuses new
            // work): lookup() must never throw on the caller's (usually main) thread.
            // The token above is still returned for the caller's bookkeeping, but
            // neither the transport nor onResult is ever touched for it.
        }
        return token
    }

    /** A fresh token, from the same counter [lookup] uses, for a caller that answers without a request. */
    fun newToken(): Int = nextToken.incrementAndGet()

    /** Runs [runnable] on the main thread, the way a delivered result is. */
    fun postToMain(runnable: Runnable) = mainThreadPoster(runnable)

    /** Releases the background executor, when it is one this client created itself. */
    fun shutdown() {
        (backgroundExecutor as? ExecutorService)?.shutdownNow()
    }

    /**
     * One fetch and its parse, then -- for a transient failure on a device that is online -- one more
     * after a pause. [retries] says which answered statuses are transient; a connection failure always is.
     */
    private fun fetchWithRetry(
        request: () -> HttpResponse,
        parse: (Int, String) -> ProductLookupResult,
        retries: (Int) -> Boolean,
    ): Attempt {
        val first = attemptFetch(request, parse, retries, attempt = 1)
        if (!first.transient || !isOnline()) return first
        try {
            pause(RETRY_DELAY_MILLIS)
        } catch (interrupted: InterruptedException) {
            // shutdown() asked this thread to stop: no second attempt, but the caller
            // waiting on this token still hears the first one's outcome.
            Thread.currentThread().interrupt()
            return first
        }
        return attemptFetch(request, parse, retries, attempt = 2)
    }

    private fun attemptFetch(
        request: () -> HttpResponse,
        parse: (Int, String) -> ProductLookupResult,
        retries: (Int) -> Boolean,
        attempt: Int,
    ): Attempt = try {
        val response = request()
        val status = response.statusCode
        Attempt(
            result = parse(status, response.body),
            cause = null,
            attempt = attempt,
            status = status,
            transient = retries(status),
        )
    } catch (error: IOException) {
        Attempt(failureResult(), error.javaClass.simpleName, attempt, null, transient = true)
    } catch (error: Exception) {
        // See this class's own KDoc ("Failure policy"): every Exception, not only
        // IOException, means "this lookup could not be completed" -- but a bug is not retried.
        Attempt(failureResult(), error.javaClass.simpleName, attempt, null, transient = false)
    }

    /** What a transport failure means to the user: offline, or online with the service not answering. */
    private fun failureResult(): ProductLookupResult =
        if (isOnline()) ProductLookupResult.ServiceUnavailable else ProductLookupResult.NoConnection

    private fun deliver(
        token: Int,
        attempt: Attempt,
        startedAtNanos: Long,
        onResult: (token: Int, result: ProductLookupResult) -> Unit,
    ) {
        val result = attempt.result
        val durationMillis = (System.nanoTime() - startedAtNanos) / NANOS_PER_MILLI
        Log.d(LOG_TAG, lookupLogLine(result.diagnosticKind(), durationMillis, attempt.cause, attempt.attempt, attempt.status))
        mainThreadPoster(Runnable { onResult(token, result) })
    }

    /** One attempt's outcome plus what the debug log may say about it; [transient] marks a failure worth one retry. */
    private class Attempt(
        val result: ProductLookupResult,
        val cause: String?,
        val attempt: Int,
        val status: Int?,
        val transient: Boolean,
    )

    private companion object {
        const val LOG_TAG = "ProductLookupClient"
        const val NANOS_PER_MILLI = 1_000_000L
        const val RETRY_DELAY_MILLIS = PRODUCT_LOOKUP_RETRY_DELAY_MILLIS
    }
}

/**
 * The one debug line per lookup. Only the outcome kind, duration, the failure's exception
 * class name, the attempt number and the HTTP status -- never the barcode, URL or body.
 */
internal fun lookupLogLine(outcome: String, durationMillis: Long, cause: String?, attempt: Int, status: Int?): String =
    buildString {
        append("lookup finished: outcome=").append(outcome).append(" durationMs=").append(durationMillis)
        if (cause != null) append(" cause=").append(cause)
        append(" attempt=").append(attempt)
        if (status != null) append(" status=").append(status)
    }

internal fun ProductLookupResult.diagnosticKind(): String = when (this) {
    is ProductLookupResult.Found, is ProductLookupResult.MedicineFound -> "found"
    ProductLookupResult.NotFound, ProductLookupResult.MedicineNotFound -> "not_found"
    is ProductLookupResult.LicenseeOnly -> "licensee_only"
    ProductLookupResult.MedicineNotSearchable -> "not_searchable"
    ProductLookupResult.ProductNotSearchable -> "not_searchable"
    ProductLookupResult.NoConnection -> "no_connection"
    ProductLookupResult.ServiceUnavailable -> "service_unavailable"
    is ProductLookupResult.PersonalLabel -> "personal_label"
}
