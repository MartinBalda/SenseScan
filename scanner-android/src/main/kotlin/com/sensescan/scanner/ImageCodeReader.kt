@file:Suppress("ExifInterface")

package com.sensescan.scanner

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Reads the codes in one bitmap, blocking; see [ImageCodeReader.blockingScanner]. */
fun interface BitmapCodeScanner {
    fun scan(bitmap: Bitmap): List<DecodedBarcode>

    /** [scan] keeping where each read lies in [bitmap]; a scanner that cannot say answers null boxes. */
    fun scanLocated(bitmap: Bitmap): List<LocatedRead> = scan(bitmap).map { LocatedRead(it, null) }

    /**
     * [scan] with only the primary decoder (ML Kit): no second decoder is tried when it finds
     * nothing, so a caller that counts reads as independent votes never counts ZXing twice.
     */
    fun scanPrimary(bitmap: Bitmap): List<DecodedBarcode> = scan(bitmap)
}

/**
 * Reads barcodes from a still image, such as one picked from the system photo picker.
 *
 * The WCAG 2.5.4 alternative to live guidance -- moving the phone is not the only
 * way to read a code, since a picture that already shows one (received by message, or
 * photographed by someone else) needs no guidance at all, just a single decode.
 *
 * Its own ML Kit client, deliberately simpler than [CodeScanner]'s: a still image has no
 * next frame, so [BarcodeScannerOptions.Builder.enableAllPotentialBarcodes] -- which
 * exists to catch a marginal detection on a later frame -- has nothing to catch it on,
 * and there is no camera to steer with a zoom suggestion either.
 *
 * When the first pass finds nothing usable, [decodeWithZxing] gets one try on the same
 * image -- T6 found three of the tester's real images (contact cards, accented mixed-mode
 * UTF-8) that ML Kit (closed source) never reads at all, while ZXing reads them unpadded.
 * The retry decodes the image to a bitmap bounded to [MAX_SIDE] on its larger side,
 * upright by its EXIF orientation, and hands ZXing its raw pixels; it runs on a background
 * thread, and any failure in it (a decode error, a low-memory condition) falls back to the
 * first pass's outcome instead of crashing or hanging.
 *
 * Uses the platform `android.media.ExifInterface`, not the AndroidX one Lint suggests --
 * pulling in `androidx.exifinterface` would be a second new dependency where this feature
 * is only meant to add one (ZXing); the platform class reads the one orientation tag this
 * class needs just as well.
 */
class ImageCodeReader(private val context: Context) {

    init {
        PublicSuffixWarmUp.start()
    }

    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private var zxingExecutor: ExecutorService? = null
    private val imageDecoder = UprightImageDecoder(context)

    /**
     * Set by [close]. The ZXing retry runs on its own background thread and can still be
     * in flight when the owning screen is destroyed (a rotation, for instance, replaces
     * this instance with a new one before the old retry's callback arrives); checked right
     * before every delivery on the main thread so no callback ever reaches a caller after
     * [close] was called.
     */
    @Volatile
    private var closed = false

    /** The blocking view of [read] for a bitmap; see [blockingScanner]. */
    private val blocking = BlockingBitmapScanner(
        BITMAP_READ_TIMEOUT_MILLIS,
        readLocatedAsync = { bitmap, zxingFallback, onResult, onError -> readLocated(bitmap, zxingFallback, onResult, onError) },
    ) { bitmap, onResult, onError ->
        read(bitmap, onResult, onError)
    }

    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build(),
    )

    /**
     * Reads [uri] and delivers the usable results (see [usableReads]) through [onResult]
     * on the main thread, in the detector's order -- or, when the first pass found
     * nothing, ZXing's result instead (see the class doc). [onError] fires instead if
     * [uri] could not be opened as an image; the ZXing retry never reaches [onError], it
     * only ever falls back to "nothing found".
     */
    fun read(uri: Uri, onResult: (List<DecodedBarcode>) -> Unit, onError: (Exception) -> Unit) {
        val inputImage = try {
            InputImage.fromFilePath(context, uri)
        } catch (error: IOException) {
            onError(error)
            return
        } catch (error: SecurityException) {
            // The sender's read grant is gone or was never forwarded: "could not open", not a crash.
            onError(error)
            return
        }

        scanner.process(inputImage)
            .addOnSuccessListener { barcodes -> onScanned(uri, barcodes, onResult) }
            .addOnFailureListener { error -> mainExecutor.execute { if (!closed) onError(error) } }
    }

    /**
     * Reads one in-memory [bitmap] (a rendered document page, an image embedded in a
     * document) the way [read] reads a picked image: ML Kit first, then the ZXing retry
     * on the bitmap's own pixels. Same delivery rules as [read] -- [onResult] on the main
     * thread, never after [close].
     *
     * The caller keeps ownership: it must not recycle [bitmap] before one of the callbacks
     * has fired, since both passes read it after this call returns. [blockingScanner] is
     * the wrapper for a caller that already works on a background thread.
     */
    fun read(bitmap: Bitmap, onResult: (List<DecodedBarcode>) -> Unit, onError: (Exception) -> Unit) =
        readLocated(bitmap, zxingFallback = true, { found -> onResult(found.map { it.code }) }, onError)

    /**
     * [read] for a bitmap that keeps where ML Kit found each code (in [bitmap]'s pixels; a
     * ZXing retry carries no place). With [zxingFallback] false, ML Kit finding nothing
     * means nothing, so a caller that counts decoders as independent never gets ZXing twice.
     */
    fun readLocated(bitmap: Bitmap, zxingFallback: Boolean, onResult: (List<LocatedRead>) -> Unit, onError: (Exception) -> Unit) {
        val inputImage = try {
            InputImage.fromBitmap(bitmap, 0)
        } catch (error: IllegalArgumentException) {
            onError(error)
            return
        }

        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                onScanned(barcodes, onResult, pixels = { bitmapPixels(bitmap) }, afterRetry = {}, zxingFallback = zxingFallback)
            }
            .addOnFailureListener { error -> mainExecutor.execute { if (!closed) onError(error) } }
    }

    /**
     * [read] for a bitmap as a blocking call, for the background thread that walks a
     * document's pages (see [BlockingBitmapScanner]): the pass reads a private copy, so the caller may
     * recycle its bitmap right after. A failure, a timeout or a closed reader answer "nothing
     * found" for that bitmap. Never call it from the main thread -- the callbacks it
     * waits for are delivered there.
     */
    fun blockingScanner(): BitmapCodeScanner = blocking

    private fun onScanned(uri: Uri, barcodes: List<Barcode>, onResult: (List<DecodedBarcode>) -> Unit) =
        onScanned(barcodes, { found -> onResult(found.map { it.code }) }, pixels = { decodeUprightPixels(uri) }, afterRetry = { logPickedImage(uri) })

    private fun onScanned(
        barcodes: List<Barcode>,
        onResult: (List<LocatedRead>) -> Unit,
        pixels: () -> Triple<Int, Int, IntArray>?,
        afterRetry: () -> Unit,
        zxingFallback: Boolean = true,
    ) {
        val rawReads = toRawReads(barcodes)
        val usable = usableLocatedReads(rawReads)

        if (usable.isNotEmpty() || !zxingFallback) {
            logDiagnostics(rawReads, usable.map { it.code }, zxingRaw = null)
            mainExecutor.execute { if (!closed) onResult(usable) }
            return
        }

        zxingExecutorInstance().execute { retryWithZxing(pixels, afterRetry, rawReads, emptyList(), onResult) }
    }

    /**
     * Runs off the main thread: gets the image's pixels from [pixels] and hands them to
     * [decodeWithZxing]. [usable] is always empty here (see [onScanned]), so its only job
     * is keeping "nothing found" the delivered result on any failure.
     */
    private fun retryWithZxing(
        pixels: () -> Triple<Int, Int, IntArray>?,
        afterRetry: () -> Unit,
        rawReads: List<RawRead>,
        usable: List<DecodedBarcode>,
        onResult: (List<LocatedRead>) -> Unit,
    ) {
        val zxingReads = pixels()?.let { (width, height, pixels) -> safeDecodeWithZxing(width, height, pixels) }
        logDiagnostics(rawReads, usable, zxingRaw = zxingReads?.size ?: PIXELS_UNAVAILABLE)
        afterRetry()
        mainExecutor.execute { if (!closed) onResult(zxingReads.orEmpty().map { LocatedRead(it, null) }) }
    }

    /**
     * [decodeWithZxing] never throws for its own "nothing found" outcomes, but ZXing is a
     * third-party library given a hostile image's raw pixels: an unexpected
     * `RuntimeException` from deep inside it must not take down the process on a background
     * thread where nothing would ever catch it. Treated the same as "nothing found"; only
     * the exception's class name is logged, never the image or the decoded text.
     */
    private fun safeDecodeWithZxing(width: Int, height: Int, pixels: IntArray): List<DecodedBarcode> = try {
        decodeWithZxing(width, height, pixels)
    } catch (error: RuntimeException) {
        Log.w(TAG, "zxing retry: unexpected ${error.javaClass.simpleName}")
        emptyList()
    }

    private fun toRawReads(barcodes: List<Barcode>): List<RawRead> =
        barcodes.map { barcode ->
            RawRead(
                rawValue = barcode.readValue,
                format = barcode.format,
                typedFields = typedFieldsOf(barcode),
                box = barcode.boundingBox?.let { PixelBox(it.left, it.top, maxOf(it.left, it.right - 1), maxOf(it.top, it.bottom - 1)) },
                rawBytesLength = barcode.rawBytes?.size,
            )
        }

    /**
     * Decodes [uri] downsampled to at most [MAX_SIDE] on its larger side and rotated
     * upright by its EXIF orientation (ZXing gets raw pixels with no rotation of its own,
     * unlike [InputImage.fromFilePath]'s first pass, which corrects for it internally).
     * Returns the pixels as ARGB together with the bitmap's width and height, or null on
     * any decode failure, low-memory condition or `ContentResolver` runtime failure (a
     * permission revoked mid-read, for instance) instead of throwing, so the caller always
     * has a safe fallback -- this promise is what lets [ImageCodeReader] be relied on to
     * never propagate an exception from the retry path.
     */
    private fun decodeUprightPixels(uri: Uri): Triple<Int, Int, IntArray>? =
        guardedPixels {
            imageDecoder.decode(uri, MAX_SIDE)?.let { bitmap ->
                val result = pixelsOf(bitmap)
                bitmap.recycle()
                result
            }
        }

    /** The pixels of a caller-owned [bitmap], which stays untouched; null on any failure, like [decodeUprightPixels]. */
    private fun bitmapPixels(bitmap: Bitmap): Triple<Int, Int, IntArray>? = guardedPixels { pixelsOf(bitmap) }

    private fun pixelsOf(bitmap: Bitmap): Triple<Int, Int, IntArray> {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return Triple(bitmap.width, bitmap.height, pixels)
    }

    private fun guardedPixels(block: () -> Triple<Int, Int, IntArray>?): Triple<Int, Int, IntArray>? =
        try {
            block()
        } catch (error: OutOfMemoryError) {
            Log.w(TAG, "zxing retry: out of memory")
            null
        } catch (error: IOException) {
            Log.w(TAG, "zxing retry: ${error.javaClass.simpleName}")
            null
        } catch (error: RuntimeException) {
            // Covers IllegalArgumentException (a malformed bitmap), SecurityException (a
            // revoked content grant) and any other unexpected RuntimeException the
            // ContentResolver or BitmapFactory might throw for a hostile or unusual image.
            Log.w(TAG, "zxing retry: ${error.javaClass.simpleName}")
            null
        }

    /**
     * Identifies which image actually reached the reader when nothing was found: its type,
     * byte size and pixel size, never its name or contents. The system photo picker does
     * not speak file names to TalkBack, so the tester cannot always tell which image was
     * opened; this line lets a failed read be matched to a file.
     */
    private fun logPickedImage(uri: Uri) {
        try {
            val type = context.contentResolver.getType(uri)
            val bytes = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            val bounds = imageDecoder.bounds(uri)
            Log.d(TAG, "picked type=$type bytes=$bytes size=${bounds?.first}x${bounds?.second}")
        } catch (error: Exception) {
            Log.d(TAG, "picked unavailable: ${error.javaClass.simpleName}")
        }
    }

    /** Never logs a decoded value -- it may be a payment link or personal data; a hash and a length are enough. */
    private fun logDiagnostics(rawReads: List<RawRead>, usable: List<DecodedBarcode>, zxingRaw: Int?) {
        val formats = usable.map { barcodeFormatNameFor(it.format) }
        val reads = usable.joinToString(", ") { read -> readDiagnostic(read) }
        val zxingPart = when (zxingRaw) {
            null -> "zxingTried=false"
            PIXELS_UNAVAILABLE -> "zxingTried=false pixels=unavailable"
            else -> "zxingTried=true zxingRaw=$zxingRaw"
        }
        val dropped = rawReads.filterNot { isDecoded(it.rawValue, it.format) }.joinToString(", ") { droppedReadDiagnostic(it) }
        Log.d(TAG, "raw=${rawReads.size} usable=${usable.size} formats=$formats reads=[$reads] dropped=[$dropped] $zxingPart")
    }

    /**
     * Releases the ML Kit client and the ZXing-retry background thread, and stops any
     * result still in flight from reaching [read]'s callbacks (see [closed]). Call once,
     * when done for good.
     *
     * [ExecutorService.shutdownNow] rather than a graceful `shutdown()`: once closed there
     * is no caller left who could still want a queued or running retry's result, so there
     * is nothing to wait for -- an in-flight decode keeps running to completion regardless
     * (ZXing and `BitmapFactory` do not check for interruption), it just never gets to
     * [closed]'s guard in time to deliver anything.
     */
    fun close() {
        closed = true
        // Releases any document page still waiting on this reader's callbacks, which now never fire.
        blocking.close()
        scanner.close()
        zxingExecutor?.shutdownNow()
        zxingExecutor = null
    }

    private fun zxingExecutorInstance(): ExecutorService =
        zxingExecutor ?: Executors.newSingleThreadExecutor().also { zxingExecutor = it }

    private companion object {
        const val TAG = "SenseScanDiag"
        const val MAX_SIDE = 2048

        /** A single bitmap read that takes longer than this is given up as "nothing found". */
        const val BITMAP_READ_TIMEOUT_MILLIS = 30_000L

        /** Logged in place of a ZXing count when the image could not be turned into pixels. */
        const val PIXELS_UNAVAILABLE = -1
    }
}
