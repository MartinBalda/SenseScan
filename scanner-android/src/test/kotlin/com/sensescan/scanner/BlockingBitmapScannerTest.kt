package com.sensescan.scanner

import android.graphics.Bitmap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BlockingBitmapScannerTest {

    private fun bitmap() = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    private fun code(value: String) = DecodedBarcode(rawValue = value, format = 256)

    private class Pass {
        var bitmap: Bitmap? = null
        var onResult: ((List<DecodedBarcode>) -> Unit)? = null
        val started = CountDownLatch(1)
    }

    private fun scannerWith(pass: Pass, timeoutMillis: Long = 5_000) =
        BlockingBitmapScanner(timeoutMillis) { bitmap, onResult, _ ->
            pass.bitmap = bitmap
            pass.onResult = onResult
            pass.started.countDown()
        }

    @Test
    fun `a result delivered by the pass is returned`() {
        val scanner = BlockingBitmapScanner(5_000) { _, onResult, _ -> onResult(listOf(code("a"))) }

        assertEquals(listOf("a"), scanner.scan(bitmap()).map { it.rawValue })
    }

    @Test
    fun `an error from the pass means nothing found`() {
        val scanner = BlockingBitmapScanner(5_000) { _, _, onError -> onError(IllegalStateException("x")) }

        assertTrue(scanner.scan(bitmap()).isEmpty())
    }

    @Test
    fun `the pass reads its own copy so the caller may recycle its bitmap`() {
        val pass = Pass()
        val original = bitmap()
        val scanner = BlockingBitmapScanner(5_000) { copy, onResult, _ ->
            pass.bitmap = copy
            onResult(emptyList())
        }

        scanner.scan(original)

        assertNotSame(original, pass.bitmap)
    }

    @Test
    fun `a timeout leaves the copy alive for the pass that may still read it`() {
        val pass = Pass()
        val scanner = scannerWith(pass, timeoutMillis = 50)

        val reads = scanner.scan(bitmap())

        assertTrue(reads.isEmpty())
        assertFalse(pass.bitmap!!.isRecycled)
        pass.onResult!!(emptyList())
        assertTrue(pass.bitmap!!.isRecycled)
    }

    @Test
    fun `a closed scanner answers at once without starting a pass`() {
        val pass = Pass()
        val scanner = scannerWith(pass)
        scanner.close()

        assertTrue(scanner.scan(bitmap()).isEmpty())
        assertNull(pass.bitmap)
    }

    @Test
    fun `closing releases a scan that is waiting`() {
        val pass = Pass()
        val scanner = scannerWith(pass, timeoutMillis = 60_000)
        val result = AtomicReference<List<DecodedBarcode>>()
        val thread = Thread { result.set(scanner.scan(bitmap())) }
        thread.start()
        assertTrue(pass.started.await(5, TimeUnit.SECONDS))

        scanner.close()
        thread.join(5_000)

        assertFalse(thread.isAlive)
        assertEquals(emptyList(), result.get())
    }

    @Test
    fun `an interrupt while waiting ends quietly and keeps the flag`() {
        val pass = Pass()
        val scanner = scannerWith(pass, timeoutMillis = 60_000)
        val failure = AtomicReference<Throwable>()
        val interruptedAfter = AtomicReference<Boolean>()
        val thread = Thread {
            try {
                scanner.scan(bitmap())
                interruptedAfter.set(Thread.currentThread().isInterrupted)
            } catch (error: Throwable) {
                failure.set(error)
            }
        }
        thread.start()
        assertTrue(pass.started.await(5, TimeUnit.SECONDS))

        thread.interrupt()
        thread.join(5_000)

        assertNull(failure.get())
        assertEquals(true, interruptedAfter.get())
    }

    @Test
    fun `a pass that cannot start means nothing found`() {
        val scanner = BlockingBitmapScanner(5_000) { _, _, _ -> throw IllegalStateException("closed client") }

        assertTrue(scanner.scan(bitmap()).isEmpty())
    }

    @Test
    fun `a copy that cannot be made is reported, not read as nothing found`() {
        val scanner = BlockingBitmapScanner(5_000, copyOf = { null }) { _, onResult, _ -> onResult(emptyList()) }

        assertFailsWith<BitmapUnavailableException> { scanner.scan(bitmap()) }
    }

    @Test
    fun `running out of memory while copying is reported the same way`() {
        val scanner = BlockingBitmapScanner(5_000, copyOf = { throw OutOfMemoryError() }) { _, onResult, _ -> onResult(emptyList()) }

        assertFailsWith<BitmapUnavailableException> { scanner.scan(bitmap()) }
    }

    @Test
    fun `a located scan returns the places, and a primary scan asks for no second decoder`() {
        val box = PixelBox(1, 2, 3, 4)
        val fallbacks = mutableListOf<Boolean>()
        val scanner = BlockingBitmapScanner(
            5_000,
            readLocatedAsync = { _, zxingFallback, onResult, _ ->
                fallbacks += zxingFallback
                onResult(listOf(LocatedRead(code("a"), box)))
            },
        ) { _, onResult, _ -> onResult(emptyList()) }

        assertEquals(listOf(LocatedRead(code("a"), box)), scanner.scanLocated(bitmap()))
        assertEquals(listOf("a"), scanner.scanPrimary(bitmap()).map { it.rawValue })
        assertEquals(listOf(true, false), fallbacks)
    }

    @Test
    fun `without a located pass, reads carry no place and primary is the plain scan`() {
        val scanner = BlockingBitmapScanner(5_000) { _, onResult, _ -> onResult(listOf(code("a"))) }

        assertEquals(listOf(LocatedRead(code("a"), null)), scanner.scanLocated(bitmap()))
        assertEquals(listOf("a"), scanner.scanPrimary(bitmap()).map { it.rawValue })
    }
}
