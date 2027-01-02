package com.sensescan.scanner

import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import com.sensescan.guidance.text.RecognizedLine
import com.sensescan.guidance.text.TextOrientation
import com.sensescan.guidance.text.TextReading
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The adapter around ML Kit's text recognizer, with the recognizer itself replaced by a fake: what
 * ML Kit really reads from a picture needs the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PackageTextRecognizerTest {

    private class FakeSource : TextSource {
        var onSuccess: ((List<RawTextLine>) -> Unit)? = null
        var onFailure: ((Exception) -> Unit)? = null
        var processed = 0
        var closed = false

        override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
            processed++
            this.onSuccess = onSuccess
            this.onFailure = onFailure
        }

        override fun close() {
            closed = true
        }
    }

    private val direct = Executor { it.run() }
    private val source = FakeSource()
    private val recognizer = PackageTextRecognizer(source, direct)

    private fun bitmap() = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

    private fun raw(text: String, top: Int = 0, height: Int = 20) =
        RawTextLine(text, Rect(5, top, 105, top + height), cornerPoints = null, confidence = 0.9f)

    // -- line mapping -----------------------------------------------------------------------

    @Test
    fun `a bounding box gives height, top and left`() {
        val line = toRecognizedLine(RawTextLine("Leche", Rect(7, 30, 207, 80), null, 0.75f))

        assertEquals("Leche", line.text)
        assertEquals(50, line.height)
        assertEquals(30, line.top)
        assertEquals(7, line.left)
        assertEquals(0.75f, line.confidence)
    }

    @Test
    fun `corner points give the true height of a tilted line`() {
        // Left edge from (10,10) to (14,40): length 30.27, while the axis-aligned box is much taller.
        val corners = arrayOf(Point(10, 10), Point(110, 0), Point(114, 30), Point(14, 40))
        val line = toRecognizedLine(RawTextLine("Arroz", Rect(10, 0, 114, 40), corners, null))

        assertEquals(30, line.height)
        assertNull(line.confidence)
    }

    @Test
    fun `a line with no geometry still maps`() {
        val line = toRecognizedLine(RawTextLine("Sal", null, null, null))

        assertEquals(0, line.height)
        assertEquals(0, line.top)
        assertEquals(0, line.left)
    }

    // -- recognition ------------------------------------------------------------------------

    @Test
    fun `lines are delivered ordered largest first`() {
        var delivered: List<RecognizedLine>? = null
        recognizer.recognize(bitmap(), onResult = { delivered = it }, onError = { throw it })

        source.onSuccess!!(listOf(raw("small", 0, 10), raw("", 20, 10), raw("BIG", 40, 60)))

        assertEquals(listOf("BIG", "small"), delivered!!.map { it.text })
    }

    @Test
    fun `no text gives an empty list, not an error`() {
        var delivered: List<RecognizedLine>? = null
        recognizer.recognize(bitmap(), onResult = { delivered = it }, onError = { throw it })

        source.onSuccess!!(emptyList())

        assertTrue(delivered!!.isEmpty())
    }

    @Test
    fun `a recognizer failure reaches onError`() {
        var failure: Exception? = null
        recognizer.recognize(bitmap(), onResult = { error("unexpected") }, onError = { failure = it })

        source.onFailure!!(IllegalStateException("model missing"))

        assertEquals("model missing", failure!!.message)
    }

    @Test
    fun `a cancelled request delivers nothing`() {
        var delivered = false
        recognizer.recognize(bitmap(), onResult = { delivered = true }, onError = { delivered = true })

        recognizer.cancel()
        source.onSuccess!!(listOf(raw("late")))

        assertFalse(delivered)
    }

    @Test
    fun `a request made after a cancel is delivered`() {
        var delivered: List<RecognizedLine>? = null
        recognizer.recognize(bitmap(), onResult = { error("stale") }, onError = { error("stale") })
        val stale = source.onSuccess!!
        recognizer.cancel()

        recognizer.recognize(bitmap(), onResult = { delivered = it }, onError = { throw it })
        stale(listOf(raw("old")))
        source.onSuccess!!(listOf(raw("new")))

        assertEquals(listOf("new"), delivered!!.map { it.text })
    }

    @Test
    fun `after close nothing is delivered and nothing is processed`() {
        var delivered = false
        recognizer.recognize(bitmap(), onResult = { delivered = true }, onError = { delivered = true })

        recognizer.close()
        source.onSuccess!!(listOf(raw("late")))
        recognizer.recognize(bitmap(), onResult = { delivered = true }, onError = { delivered = true })

        assertFalse(delivered)
        assertTrue(source.closed)
        assertEquals(1, source.processed)
    }

    @Test
    fun `closing twice is harmless`() {
        recognizer.close()
        recognizer.close()

        assertTrue(source.closed)
    }

    @Test
    fun `results arrive on the delivery executor`() {
        val queued = ArrayList<Runnable>()
        val queueing = PackageTextRecognizer(source, Executor { queued.add(it) })
        var delivered = false
        queueing.recognize(bitmap(), onResult = { delivered = true }, onError = { delivered = true })

        source.onSuccess!!(listOf(raw("Yerba")))
        assertFalse(delivered)
        queued.forEach { it.run() }

        assertTrue(delivered)
    }

    @Test
    fun `closing before a queued delivery runs drops it`() {
        val queued = ArrayList<Runnable>()
        val queueing = PackageTextRecognizer(source, Executor { queued.add(it) })
        var delivered = false
        queueing.recognize(bitmap(), onResult = { delivered = true }, onError = { delivered = true })

        source.onSuccess!!(listOf(raw("Yerba")))
        queueing.close()
        queued.forEach { it.run() }

        assertFalse(delivered)
    }

    // -- turned text --------------------------------------------------------------------

    /** Answers each request synchronously by the rotation it carries; null makes that attempt fail. */
    private class RotatingSource(private val answer: (Int) -> List<RawTextLine>?) : TextSource {
        val rotations = ArrayList<Int>()
        var closed = false

        override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
            val rotation = request.rotationDegrees
            rotations.add(rotation)
            val lines = answer(rotation)
            if (lines == null) onFailure(IllegalStateException("fail")) else onSuccess(lines)
        }

        override fun close() {
            closed = true
        }
    }

    private val readableText = listOf(raw("Ibuprofeno", 0, 40), raw("Comprimidos recubiertos", 50, 30))
    private val allTurns = { TextOrientation.entries.filter { it != TextOrientation.UPRIGHT } }

    private fun readAnyOrientation(
        source: TextSource,
        rotationsToTry: () -> List<TextOrientation> = allTurns,
        baseRotation: Int = 0,
    ): Pair<TextReading?, Exception?> {
        var reading: TextReading? = null
        var failure: Exception? = null
        PackageTextRecognizer(source, direct)
            .recognizeAnyOrientation(bitmap(), baseRotation, rotationsToTry, onResult = { reading = it }, onError = { failure = it })
        return reading to failure
    }

    @Test
    fun `the line angle is carried into the recognized line`() {
        val line = toRecognizedLine(RawTextLine("Sal", Rect(0, 0, 10, 10), null, null, angle = -88.5f))

        assertEquals(-88.5f, line.angle)
        assertNull(toRecognizedLine(RawTextLine("Sal", null, null, null)).angle)
    }

    // -- angles are measured on the sensor image ------------------------------------------

    private fun boxReadAt(baseRotation: Int, reported: Float): TextOrientation {
        val source = RotatingSource { listOf(angled("Ibuprofeno", reported), angled("Comprimidos recubiertos", reported, top = 50)) }
        return readAnyOrientation(source, baseRotation = baseRotation).first!!.orientation
    }

    @Test
    fun `on a camera frame needing 90 degrees the four box positions are told apart`() {
        // A21s evidence: ML Kit reports -90 for an upright box, then 0 / 90 / 180 after each clockwise quarter turn of the box.
        assertEquals(TextOrientation.UPRIGHT, boxReadAt(90, -90f))
        assertEquals(TextOrientation.QUARTER_TURN_LEFT, boxReadAt(90, 0f))
        assertEquals(TextOrientation.UPSIDE_DOWN, boxReadAt(90, 90f))
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, boxReadAt(90, 180f))
    }

    @Test
    fun `on a camera frame needing 270 degrees the angles are corrected the same way`() {
        assertEquals(TextOrientation.UPRIGHT, boxReadAt(270, 90f))
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, boxReadAt(270, 0f))
        assertEquals(TextOrientation.UPSIDE_DOWN, boxReadAt(270, -90f))
    }

    @Test
    fun `a picture needing no rotation keeps its angles`() {
        assertEquals(TextOrientation.UPRIGHT, boxReadAt(0, 0f))
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, boxReadAt(0, -90f))
        assertEquals(TextOrientation.QUARTER_TURN_LEFT, boxReadAt(0, 90f))
    }

    @Test
    fun `the angle is corrected by the total rotation of the request`() {
        val line = RawTextLine("Sal", Rect(0, 0, 10, 10), null, null, angle = -90f)

        assertEquals(0f, toRecognizedLine(line, 90).angle)
        assertEquals(90f, toRecognizedLine(line, 180).angle)
        assertEquals(180f, toRecognizedLine(line, 270).angle)
        assertEquals(-90f, toRecognizedLine(line, 0).angle)
        assertNull(toRecognizedLine(RawTextLine("Sal", null, null, null), 90).angle)
    }

    @Test
    fun `a rotated attempt adds its extra rotation to the corrected angle`() {
        val turned = RotatingSource { if (it == 180) listOf(angled("Ibuprofeno", -90f), angled("Comprimidos recubiertos", -90f, top = 50)) else emptyList() }

        val (reading, _) = readAnyOrientation(turned, baseRotation = 90)

        assertEquals(listOf(90f, 90f), reading!!.lines.map { it.angle })
    }

    // -- orientation from line angles-----------------------------------------------------

    private fun angled(text: String, angle: Float?, top: Int = 0) =
        RawTextLine(text, Rect(5, top, 105, top + 40), cornerPoints = null, confidence = 0.9f, angle = angle)

    @Test
    fun `a good upright reading whose lines run upward is reported as a quarter turn to the right without more attempts`() {
        val turned = RotatingSource { listOf(angled("Ibuprofeno", -90f), angled("Comprimidos recubiertos", -91f, top = 50)) }

        val (reading, _) = readAnyOrientation(turned)

        assertEquals(listOf(0), turned.rotations)
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, reading!!.orientation)
        assertEquals(listOf("Ibuprofeno", "Comprimidos recubiertos").sorted(), reading.lines.map { it.text }.sorted())
    }

    @Test
    fun `a good upright reading whose lines are upside down is reported as upside down`() {
        val turned = RotatingSource { listOf(angled("Ibuprofeno", 179f), angled("Comprimidos recubiertos", -179f, top = 50)) }

        assertEquals(TextOrientation.UPSIDE_DOWN, readAnyOrientation(turned).first!!.orientation)
    }

    @Test
    fun `a good upright reading without angles stays upright`() {
        val turned = RotatingSource { listOf(angled("Ibuprofeno", null), angled("Comprimidos recubiertos", null, top = 50)) }

        assertEquals(TextOrientation.UPRIGHT, readAnyOrientation(turned).first!!.orientation)
    }

    @Test
    fun `a good upright reading makes no rotated attempt`() {
        val turned = RotatingSource { if (it == 0) readableText else null }

        val (reading, _) = readAnyOrientation(turned)

        assertEquals(listOf(0), turned.rotations)
        assertEquals(TextOrientation.UPRIGHT, reading!!.orientation)
        assertEquals(listOf("Ibuprofeno", "Comprimidos recubiertos"), reading.lines.map { it.text })
    }

    @Test
    fun `a poor upright reading tries the other three rotations and an upside-down winner is reported`() {
        val turned = RotatingSource {
            if (it == 180) {
                readableText
            } else if (it == 0) {
                listOf(raw("ll I1"))
            } else {
                emptyList()
            }
        }

        val (reading, _) = readAnyOrientation(turned)

        assertEquals(listOf(0, 90, 180, 270), turned.rotations)
        assertEquals(TextOrientation.UPSIDE_DOWN, reading!!.orientation)
        assertEquals(listOf("Ibuprofeno", "Comprimidos recubiertos"), reading.lines.map { it.text })
    }

    @Test
    fun `the rotation read is added to the rotation the picture already needs`() {
        // The picture already needs 90 (a camera frame); a further 90 reads it, so the product is a quarter turn off.
        val turned = RotatingSource { if (it == 180) readableText else emptyList() }

        val (reading, _) = readAnyOrientation(turned, baseRotation = 90)

        assertEquals(listOf(90, 180, 270, 0), turned.rotations)
        assertEquals(TextOrientation.QUARTER_TURN_RIGHT, reading!!.orientation)
    }

    @Test
    fun `nothing in any rotation gives no lines`() {
        val turned = RotatingSource { emptyList() }

        val (reading, failure) = readAnyOrientation(turned)

        assertEquals(4, turned.rotations.size)
        assertTrue(reading!!.lines.isEmpty())
        assertNull(failure)
    }

    @Test
    fun `when the policy allows no rotation only the upright reading runs`() {
        val turned = RotatingSource { emptyList() }

        val (reading, _) = readAnyOrientation(turned, rotationsToTry = { emptyList() })

        assertEquals(listOf(0), turned.rotations)
        assertTrue(reading!!.lines.isEmpty())
    }

    @Test
    fun `only the rotations the policy names are tried`() {
        val turned = RotatingSource { if (it == 180) readableText else emptyList() }

        val (reading, _) = readAnyOrientation(turned, rotationsToTry = { listOf(TextOrientation.UPSIDE_DOWN) })

        assertEquals(listOf(0, 180), turned.rotations)
        assertEquals(TextOrientation.UPSIDE_DOWN, reading!!.orientation)
    }

    @Test
    fun `a rotated attempt that fails counts as empty`() {
        val turned = RotatingSource {
            if (it == 270) {
                readableText
            } else if (it == 90) {
                null
            } else {
                emptyList()
            }
        }

        val (reading, failure) = readAnyOrientation(turned)

        assertNull(failure)
        assertEquals(TextOrientation.QUARTER_TURN_LEFT, reading!!.orientation)
    }

    @Test
    fun `an upright failure is an error and no rotation is tried`() {
        val turned = RotatingSource { null }

        val (reading, failure) = readAnyOrientation(turned)

        assertNull(reading)
        assertEquals("fail", failure!!.message)
        assertEquals(listOf(0), turned.rotations)
    }

    @Test
    fun `closing between attempts stops the chain and delivers nothing`() {
        val pending = ArrayList<(List<RawTextLine>) -> Unit>()
        val processed = ArrayList<Int>()
        val manual = object : TextSource {
            override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
                processed.add(request.rotationDegrees)
                pending.add(onSuccess)
            }

            override fun close() = Unit
        }
        val closing = PackageTextRecognizer(manual, direct)
        var delivered = false
        closing.recognizeAnyOrientation(bitmap(), 0, allTurns, onResult = { delivered = true }, onError = { delivered = true })

        pending[0](emptyList())
        closing.close()
        pending[1](readableText)

        assertEquals(listOf(0, 90), processed)
        assertFalse(delivered)
    }

    @Test
    fun `cancelling between attempts stops the chain`() {
        val pending = ArrayList<(List<RawTextLine>) -> Unit>()
        val manual = object : TextSource {
            override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
                pending.add(onSuccess)
            }

            override fun close() = Unit
        }
        val recognizer = PackageTextRecognizer(manual, direct)
        var delivered = false
        recognizer.recognizeAnyOrientation(bitmap(), 0, allTurns, onResult = { delivered = true }, onError = { delivered = true })

        pending[0](emptyList())
        recognizer.cancel()
        pending[1](readableText)

        assertEquals(2, pending.size)
        assertFalse(delivered)
    }

    // -- a frame without an image ----------------------------------------------------------

    private fun emptyProxy(): androidx.camera.core.ImageProxy =
        java.lang.reflect.Proxy.newProxyInstance(
            androidx.camera.core.ImageProxy::class.java.classLoader,
            arrayOf(androidx.camera.core.ImageProxy::class.java),
        ) { _, method, _ -> if (method.name == "getImage") null else error("unexpected ${method.name}") } as androidx.camera.core.ImageProxy

    @OptIn(androidx.camera.core.ExperimentalGetImage::class)
    @Test
    fun `a frame without an image reports the error through the delivery executor`() {
        val queued = ArrayList<Runnable>()
        val queueing = PackageTextRecognizer(source, Executor { queued.add(it) })
        var errors = 0
        queueing.recognize(emptyProxy(), onResult = {}, onError = { errors++ })

        assertEquals(0, errors)
        queued.forEach { it.run() }

        assertEquals(1, errors)
        assertEquals(0, source.processed)
    }

    @OptIn(androidx.camera.core.ExperimentalGetImage::class)
    @Test
    fun `a frame without an image after cancel or close delivers nothing`() {
        val queued = ArrayList<Runnable>()
        val queueing = PackageTextRecognizer(source, Executor { queued.add(it) })
        var errors = 0
        queueing.recognize(emptyProxy(), onResult = {}, onError = { errors++ })
        queueing.cancel()
        queued.forEach { it.run() }
        assertEquals(0, errors)

        queued.clear()
        queueing.recognize(emptyProxy(), onResult = {}, onError = { errors++ })
        queueing.close()
        queued.forEach { it.run() }
        assertEquals(0, errors)
    }
}
