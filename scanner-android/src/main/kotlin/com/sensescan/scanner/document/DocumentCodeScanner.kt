package com.sensescan.scanner.document

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import com.sensescan.scanner.BitmapCodeScanner
import com.sensescan.scanner.BitmapUnavailableException
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.findLinearCodes
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/** A code found in a document and where: the first place it appeared. */
data class LocatedCode(val code: DecodedBarcode, val location: DocumentLocation)

/** "Page [position] of [total]" -- reported just before an item is scanned; [total] is null when unknown. */
data class DocumentProgress(val position: Int, val total: Int?, val location: DocumentLocation)

/** How a document scan ended. */
sealed interface DocumentScanOutcome {
    /**
     * The scan reached the end of what the limits allow. [codes] are in document order,
     * each distinct code once with its first location; [itemsScanned] pages or images
     * were read, [skippedImages] could not be (see [DocumentReadResult.Finished]), and a
     * non-null [limit] says it stopped early. Empty [codes] with [itemsScanned] at zero
     * means nothing readable was found.
     */
    data class Done(
        val codes: List<LocatedCode>,
        val itemsScanned: Int,
        val skippedImages: Int,
        val limit: DocumentLimit?,
        /** The kind of document read, so the screen can say "pages" for a PDF and "images" for the rest; null if unknown. */
        val kind: DocumentKind? = null,
        /** A PDF whose bytes show form fields: their widgets are never rendered, so a code may be hidden in one. */
        val hasFormFields: Boolean = false,
    ) : DocumentScanOutcome

    data class Failed(val failure: DocumentFailure) : DocumentScanOutcome

    data object Cancelled : DocumentScanOutcome
}

/**
 * Runs [scanner] over every page or image [reader] produces, in order, and gathers the
 * codes. It does not stop at the first code -- several can be listed -- only at the
 * document's end or the reader's limits. An identical code (same value and format) seen
 * again keeps its first location, like [com.sensescan.scanner.usableReads] drops repeats
 * within one image. A scanner that throws for one item counts as "no code" there.
 *
 * Blocking; call it from a background thread, or use [DocumentScanRunner].
 */
class DocumentCodeScanner(
    private val reader: DocumentReader,
    private val scanner: BitmapCodeScanner,
    private val cropReader: CropReader,
) {

    /** Band codes are confirmed on a tight crop by [scanner]'s primary decoder (ML Kit) and by ZXing. */
    constructor(reader: DocumentReader, scanner: BitmapCodeScanner) : this(reader, scanner, CropReader { crop -> scanner.scanPrimary(crop) })

    private val confirmer = BandCandidateConfirmer(cropReader)

    /**
     * A band of the detail pass: the scanner for everything but 1D codes, and both decoders
     * nominating 1D codes: ZXing (which finds several, rotated ones too) and the scanner's own
     * located reads (ML Kit). Nominations [BandPassPolicy] allows are merged by place
     * ([mergeNominations]), and [BandCandidateConfirmer] votes over each place's band reads and
     * its reads on a crop rendered from the PDF; whatever the scanner read as 1D on the band
     * is never trusted on its own. A failure costs only that band.
     */
    private fun scanDetail(bitmap: Bitmap, band: DetailBand?): List<DecodedBarcode> {
        val reads = try {
            scanner.scanLocated(bitmap)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            emptyList()
        } catch (error: RuntimeException) {
            emptyList()
        }
        val fromScanner = reads.filterNot { BandPassPolicy.isLinear(it.code.format) }.map { it.code }
        val mlKitNominations = reads.mapNotNull { read ->
            val box = read.box
            if (box == null || !BandPassPolicy.isLinear(read.code.format) || !BandPassPolicy.allows(read.code)) {
                null
            } else {
                BandNomination(read.code, box, vertical = box.bottom - box.top > box.right - box.left, by = Nominator.MlKit)
            }
        }
        val fromRegions = try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val zxingNominations = findLinearCodes(bitmap.width, bitmap.height, pixels)
                .filter { BandPassPolicy.allows(it.code) }
                .map { BandNomination(it.code, it.box, it.vertical, Nominator.Zxing) }
            // ZXing first: its box and direction lead a merged region.
            mergeNominations(zxingNominations + mlKitNominations).mapNotNull { confirmer.confirm(bitmap, it, band) }
        } catch (error: RuntimeException) {
            emptyList()
        } catch (error: OutOfMemoryError) {
            emptyList()
        }
        return fromScanner + fromRegions
    }

    fun scan(
        source: DocumentSource,
        isCancelled: () -> Boolean,
        onProgress: (DocumentProgress) -> Unit,
    ): DocumentScanOutcome {
        val found = LinkedHashMap<Pair<String, Int>, LocatedCode>()
        var scanned = 0
        var unprepared = 0
        val result = reader.read(source, isCancelled, onTotal = {}) { item ->
            if (item.detail) {
                // More of a page already counted and announced: only its codes matter.
                scanDetail(item.bitmap, item.band).forEach { code -> found.getOrPut(code.rawValue to code.format) { LocatedCode(code, item.location) } }
                return@read
            }
            onProgress(DocumentProgress(item.position, item.total, item.location))
            val codes = try {
                scanner.scan(item.bitmap).also { scanned++ }
            } catch (error: BitmapUnavailableException) {
                // Never looked at (no memory for the scanner's copy): reported, not "nothing found".
                unprepared++
                emptyList()
            } catch (error: InterruptedException) {
                scanned++
                // The owner is stopping this run (the runner was closed): keep the flag so
                // the reader notices, and treat the item as read.
                Thread.currentThread().interrupt()
                emptyList()
            } catch (error: RuntimeException) {
                scanned++
                emptyList()
            }
            codes.forEach { code -> found.getOrPut(code.rawValue to code.format) { LocatedCode(code, item.location) } }
        }
        return when (result) {
            // Nothing could be prepared for reading at all: too big for this phone, not "no code".
            is DocumentReadResult.Finished ->
                if (scanned == 0 && unprepared > 0) {
                    DocumentScanOutcome.Failed(DocumentFailure.TooLarge)
                } else {
                    DocumentScanOutcome.Done(
                        found.values.toList(),
                        scanned,
                        result.skippedImages + unprepared,
                        result.limit,
                        DocumentKind.of(source.mimeType, source.name),
                        result.hasFormFields,
                    )
                }

            is DocumentReadResult.Failed -> DocumentScanOutcome.Failed(result.failure)

            DocumentReadResult.Cancelled -> DocumentScanOutcome.Cancelled
        }
    }
}

/**
 * Starts a [DocumentCodeScanner] run off the main thread and delivers progress and the
 * outcome through [poster] (the main thread by default), mirroring the link flow's
 * pattern: one run at a time, a newer [start] or a [cancel] flips the old run's cancel
 * flag so the worker stops between items, and anything the old run still reports is
 * dropped -- a late answer never reaches a screen that moved on.
 */
class DocumentScanRunner(
    private val scanner: DocumentCodeScanner,
    private val executor: Executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "document-scan").apply { isDaemon = true }
    },
    private val poster: (Runnable) -> Unit = { runnable -> Handler(Looper.getMainLooper()).post(runnable) },
) {

    @Volatile
    private var currentRun = 0

    @Volatile
    private var cancelFlag = AtomicBoolean(false)

    @Volatile
    private var closed = false

    /** Starts scanning [source], replacing any run in flight; both callbacks arrive through the poster. */
    fun start(source: DocumentSource, onProgress: (DocumentProgress) -> Unit, onOutcome: (DocumentScanOutcome) -> Unit) {
        cancelFlag.set(true)
        val flag = AtomicBoolean(false)
        cancelFlag = flag
        val run = ++currentRun

        fun current() = !closed && run == currentRun && !flag.get()

        try {
            executor.execute {
                val outcome = try {
                    scanner.scan(source, { flag.get() }) { progress -> poster(Runnable { if (current()) onProgress(progress) }) }
                } catch (error: Exception) {
                    // Any failure, interruption by close() included, must end the task quietly: an
                    // exception escaping the executor would reach the thread handler and kill the process.
                    if (error is InterruptedException) Thread.currentThread().interrupt()
                    DocumentScanOutcome.Failed(DocumentFailure.Unreadable)
                } catch (error: OutOfMemoryError) {
                    DocumentScanOutcome.Failed(DocumentFailure.TooLarge)
                }
                poster(Runnable { if (current()) onOutcome(outcome) })
            }
        } catch (rejected: RejectedExecutionException) {
            // close() already happened: nobody is waiting for an answer.
        }
    }

    /** Stops the work in flight; its callbacks are dropped. The cancelled outcome is not delivered. */
    fun cancel() {
        currentRun++
        cancelFlag.set(true)
    }

    /** For the screen's `onDestroy`: [cancel] and release the worker thread. */
    fun close() {
        closed = true
        cancel()
        (executor as? java.util.concurrent.ExecutorService)?.shutdownNow()
    }
}
