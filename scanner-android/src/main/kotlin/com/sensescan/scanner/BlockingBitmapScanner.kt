package com.sensescan.scanner

import android.graphics.Bitmap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * [ImageCodeReader.read] for a bitmap as a blocking call, for the background thread that
 * walks a document's pages.
 *
 * **Bitmap lifetime.** The asynchronous pass (ML Kit, then ZXing) can still be reading its
 * input after a timeout has given up waiting, so it is never handed the caller's bitmap:
 * it gets a private copy that the pass's own callback recycles once it is done. The caller
 * may therefore recycle its bitmap as soon as [scan] returns, whatever happened. A copy
 * whose callback never fires (a closed reader, a stuck pass) is left to the garbage
 * collector rather than recycled under a reader that may still use it.
 *
 * **Never hangs.** A bitmap that cannot be copied throws [BitmapUnavailableException] so the
 * caller can report that page as unreadable. Otherwise it never throws: a failure, a timeout,
 * a closed scanner and an interrupt all answer "nothing found" for that bitmap; an interrupt
 * keeps the thread's interrupt flag so its owner can stop. [close] releases every scan that is waiting. Never call [scan] from
 * the main thread: the pass delivers its callbacks there.
 */
internal class BlockingBitmapScanner(
    private val timeoutMillis: Long,
    private val copyOf: (Bitmap) -> Bitmap? = { it.copy(Bitmap.Config.ARGB_8888, false) },
    /** Reads with places, and with ML Kit alone when its flag is false; without it, reads carry no place. */
    private val readLocatedAsync: ((Bitmap, Boolean, (List<LocatedRead>) -> Unit, (Exception) -> Unit) -> Unit)? = null,
    private val readAsync: (Bitmap, (List<DecodedBarcode>) -> Unit, (Exception) -> Unit) -> Unit,
) : BitmapCodeScanner {

    @Volatile
    private var closed = false
    private val waiting = ConcurrentHashMap.newKeySet<CountDownLatch>()

    override fun scan(bitmap: Bitmap): List<DecodedBarcode> = await(bitmap, readAsync)

    override fun scanLocated(bitmap: Bitmap): List<LocatedRead> {
        val located = readLocatedAsync ?: return super.scanLocated(bitmap)
        return await(bitmap) { copy, onResult, onError -> located(copy, true, onResult, onError) }
    }

    override fun scanPrimary(bitmap: Bitmap): List<DecodedBarcode> {
        val located = readLocatedAsync ?: return super.scanPrimary(bitmap)
        return await(bitmap) { copy, onResult: (List<LocatedRead>) -> Unit, onError -> located(copy, false, onResult, onError) }.map { it.code }
    }

    private fun <T> await(
        bitmap: Bitmap,
        start: (Bitmap, (List<T>) -> Unit, (Exception) -> Unit) -> Unit,
    ): List<T> {
        if (closed) return emptyList()
        val copy = try {
            copyOf(bitmap)
        } catch (error: OutOfMemoryError) {
            null
        } ?: throw BitmapUnavailableException()

        val latch = CountDownLatch(1)
        val reads = AtomicReference<List<T>>(emptyList())
        waiting.add(latch)
        try {
            if (closed) return emptyList()
            try {
                start(
                    copy,
                    { found ->
                        reads.set(found)
                        copy.recycle()
                        latch.countDown()
                    },
                    { _ ->
                        copy.recycle()
                        latch.countDown()
                    },
                )
            } catch (error: RuntimeException) {
                // The pass never started, so nothing else can be reading the copy.
                copy.recycle()
                return emptyList()
            }
            val delivered = try {
                latch.await(timeoutMillis, TimeUnit.MILLISECONDS)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
            return if (delivered) reads.get() else emptyList()
        } finally {
            waiting.remove(latch)
        }
    }

    /** Answers "nothing found" from now on and releases every scan that is waiting. */
    fun close() {
        closed = true
        waiting.forEach { it.countDown() }
    }
}
