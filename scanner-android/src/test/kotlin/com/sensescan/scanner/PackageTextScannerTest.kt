package com.sensescan.scanner

import android.graphics.Bitmap
import android.net.Uri
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A picture decode that is still running when the screen closes must clean up after itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PackageTextScannerTest {

    private class CountingSource : TextSource {
        var processed = 0
        var closed = false

        override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
            processed++
        }

        override fun close() {
            closed = true
        }
    }

    private val direct = Executor { it.run() }
    private val uri = Uri.parse("content://test/image")

    @Test
    fun `a decode finishing after close recycles the bitmap and never reaches the recognizer`() {
        val source = CountingSource()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val decoding = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val scanner = PackageTextScanner(
            RuntimeEnvironment.getApplication(),
            PackageTextRecognizer(source, direct),
            direct,
            {
                decoding.countDown()
                release.await(5, TimeUnit.SECONDS)
                bitmap
            },
        )
        var answered = false
        scanner.readImage(uri, onLines = { answered = true }, onError = { answered = true })
        assertTrue(decoding.await(5, TimeUnit.SECONDS))

        scanner.close()
        release.countDown()
        // close() let the running decode finish; wait for the worker to be done with the picture.
        val deadline = System.currentTimeMillis() + 5000
        while (!bitmap.isRecycled && System.currentTimeMillis() < deadline) Thread.sleep(10)
        finished.countDown()

        assertTrue(bitmap.isRecycled, "the picture is freed")
        assertEquals(0, source.processed, "the closed recognizer is not asked")
        assertFalse(answered, "nobody is told after close")
        assertTrue(source.closed)
    }

    /** Answers at once, like a recognizer that has the text already. */
    private class AnsweringSource : TextSource {
        var processed = 0
        var processedAfterClose = 0
        var closes = 0

        @Volatile var closed = false

        override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
            processed++
            if (closed) processedAfterClose++
            onSuccess(emptyList())
        }

        override fun close() {
            closes++
            closed = true
        }
    }

    @Test
    fun `a close landing between the stale check and the recognizer never reaches a closed recognizer`() {
        val source = AnsweringSource()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        lateinit var scanner: PackageTextScanner
        scanner = PackageTextScanner(
            RuntimeEnvironment.getApplication(),
            PackageTextRecognizer(source, direct),
            direct,
            { bitmap },
            // The screen closes on the main thread while the worker is past its check, about to recognize.
            beforeRecognize = {
                val closing = Thread { scanner.close() }
                closing.start()
                closing.join(300)
            },
        )
        scanner.readImage(uri, onLines = {}, onError = {})

        val deadline = System.currentTimeMillis() + 5000
        while (!source.closed && System.currentTimeMillis() < deadline) Thread.sleep(10)
        while (!bitmap.isRecycled && System.currentTimeMillis() < deadline) Thread.sleep(10)

        assertEquals(0, source.processedAfterClose, "the recognizer is never asked after close")
        assertTrue(bitmap.isRecycled, "the picture is freed whichever side won")
        assertTrue(source.closed)
    }

    // -- a picture that only reads turned ------------------------------------------------

    @Test
    fun `a picture that reads only upside down is delivered with its orientation`() {
        val rotations = ArrayList<Int>()
        val source = object : TextSource {
            override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
                rotations.add(request.rotationDegrees)
                onSuccess(
                    if (request.rotationDegrees == 180) {
                        listOf(
                            RawTextLine("Ibuprofeno", android.graphics.Rect(0, 0, 100, 40), null, 0.9f),
                            RawTextLine("Comprimidos recubiertos", android.graphics.Rect(0, 50, 100, 80), null, 0.9f),
                        )
                    } else {
                        emptyList()
                    },
                )
            }

            override fun close() = Unit
        }
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val scanner = PackageTextScanner(RuntimeEnvironment.getApplication(), PackageTextRecognizer(source, direct), direct, { bitmap })
        val done = CountDownLatch(1)
        var reading: com.sensescan.guidance.text.TextReading? = null
        scanner.readImage(uri, onLines = {
            reading = it
            done.countDown()
        }, onError = { done.countDown() })

        assertTrue(done.await(5, TimeUnit.SECONDS))

        assertEquals(listOf(0, 90, 180, 270), rotations, "a poor upright reading tries every orientation once")
        assertEquals(com.sensescan.guidance.text.TextOrientation.UPSIDE_DOWN, reading!!.orientation)
        assertEquals(listOf("Ibuprofeno", "Comprimidos recubiertos"), reading!!.lines.map { it.text })
        scanner.close()
    }

    // -- close() must not make the calling (main) thread wait for the worker ----------------

    @Test
    fun `close returns at once while the worker is recognizing and the worker releases the recognizer after`() {
        val source = AnsweringSource()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val recognizing = CountDownLatch(1)
        val release = CountDownLatch(1)
        val scanner = PackageTextScanner(
            RuntimeEnvironment.getApplication(),
            PackageTextRecognizer(source, direct),
            direct,
            { bitmap },
            beforeRecognize = {
                recognizing.countDown()
                release.await(5, TimeUnit.SECONDS)
            },
        )
        scanner.readImage(uri, onLines = {}, onError = {})
        assertTrue(recognizing.await(5, TimeUnit.SECONDS))

        val closing = Thread { scanner.close() }
        closing.start()
        closing.join(1000)
        val returned = !closing.isAlive
        val closedWhileRecognizing = source.closed
        release.countDown()
        closing.join(5000)

        val deadline = System.currentTimeMillis() + 5000
        while (!source.closed && System.currentTimeMillis() < deadline) Thread.sleep(10)
        while (!bitmap.isRecycled && System.currentTimeMillis() < deadline) Thread.sleep(10)
        scanner.close() // a second close is harmless

        assertTrue(returned, "close() does not wait for the recognition in flight")
        assertFalse(closedWhileRecognizing, "the recognizer is not released under the running call")
        assertTrue(source.closed, "the worker releases it once the call is done")
        assertEquals(1, source.closes, "released exactly once")
        assertTrue(bitmap.isRecycled)
    }
}
