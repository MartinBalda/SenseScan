package com.sensescan.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.sensescan.guidance.text.RecognizedLine
import com.sensescan.guidance.text.TextOrientation
import com.sensescan.guidance.text.TextReading
import com.sensescan.guidance.text.chooseOrientation
import com.sensescan.guidance.text.orderPackageLines
import com.sensescan.guidance.text.orientationFromAngles
import com.sensescan.guidance.text.uprightReadsWell
import java.io.Closeable
import java.util.concurrent.Executor
import kotlin.math.hypot
import kotlin.math.roundToInt

/** One line as the recognizer reports it, before it becomes a [RecognizedLine]. */
internal class RawTextLine(
    val text: String,
    val boundingBox: Rect?,
    val cornerPoints: Array<Point>?,
    val confidence: Float?,
    /** ML Kit's line angle in degrees, clockwise positive, on the sensor image, before the rotation given to the recognizer (see [uprightAngle]); null when unknown. */
    val angle: Float? = null,
)

/**
 * A picture to read, turned into the recognizer's own image type only when the recognizer runs it.
 * [rotationDegrees] is the clockwise rotation that image will carry, known without building it.
 */
internal class TextRequest(val rotationDegrees: Int, private val create: () -> InputImage) {
    fun toInputImage(): InputImage = create()
}

/** The recognizer behind [PackageTextRecognizer]; a fake in the JVM tests. */
internal interface TextSource : Closeable {
    fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit)
}

/**
 * [angle] (ML Kit's line angle, clockwise positive) moved onto the upright picture: the request's total
 * [rotationDegrees] (the rotation given to [InputImage], including any extra turn of a rotated attempt) is
 * added and the result normalized to (-180, 180].
 *
 * Why: on the Samsung A21s back camera (rotationDegrees 90, phone in portrait) an upright medicine box was
 * reported as "turn right", and each clockwise quarter turn of the box shifted the hint by one step
 * (upright -> none, then "turn left", then "upside down"). All four hints were consistent but 90 degrees
 * off, which fits reported = true - 90: `Line.getAngle()` is measured on the un-rotated sensor image, not on
 * the image uprighted by rotationDegrees. This is inferred from that one phone; other devices and ML Kit
 * versions are unverified. A still picture with rotation 0 is unchanged.
 */
internal fun uprightAngle(angle: Float, rotationDegrees: Int): Float {
    var total = (angle + rotationDegrees) % 360f
    if (total > 180f) total -= 360f
    if (total <= -180f) total += 360f
    return total
}

/**
 * The line's height in pixels, the proxy for its font size: the left edge of its corner points
 * when the recognizer gave them (true for a tilted line), otherwise the bounding box's height.
 */
internal fun toRecognizedLine(raw: RawTextLine, rotationDegrees: Int = 0): RecognizedLine {
    val box = raw.boundingBox
    val corners = raw.cornerPoints
    val height = if (corners != null && corners.size == 4) {
        hypot((corners[3].x - corners[0].x).toDouble(), (corners[3].y - corners[0].y).toDouble()).roundToInt()
    } else {
        box?.height() ?: 0
    }
    return RecognizedLine(text = raw.text, height = height, top = box?.top ?: 0, left = box?.left ?: 0, confidence = raw.confidence, angle = raw.angle?.let { uprightAngle(it, rotationDegrees) })
}

/**
 * Reads the text printed on a package on the phone, with ML Kit's bundled Latin recognizer
 * (nothing is sent anywhere). Each request answers with the lines already ordered largest
 * first (see [orderPackageLines]); an empty list means no text was found.
 *
 * Results arrive through [deliver] (the main thread for the public constructor). [cancel] drops
 * every request still in flight; [close] does too and also releases the recognizer, after which
 * the instance answers nothing. The recognized text is never logged.
 */
class PackageTextRecognizer internal constructor(
    private val source: TextSource,
    private val deliver: Executor,
) : Closeable {

    constructor(context: Context) : this(MlKitTextSource(), ContextCompat.getMainExecutor(context))

    @Volatile
    private var closed = false

    @Volatile
    private var generation = 0

    /** Reads one still [bitmap], turned [rotationDegrees] clockwise to be upright. The caller keeps ownership of it. */
    fun recognize(
        bitmap: Bitmap,
        rotationDegrees: Int = 0,
        onResult: (List<RecognizedLine>) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        submit(TextRequest(rotationDegrees) { InputImage.fromBitmap(bitmap, rotationDegrees) }, onResult, onError)
    }

    /** Reads one live camera frame. The caller closes [imageProxy] once [onResult] or [onError] fires. */
    @ExperimentalGetImage
    fun recognize(
        imageProxy: ImageProxy,
        onResult: (List<RecognizedLine>) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            if (closed) return
            val mine = generation
            // Like every other answer: on the delivery executor, unless closed or cancelled meanwhile.
            deliver.execute { if (!closed && mine == generation) onError(IllegalStateException("frame has no image")) }
            return
        }
        val rotation = imageProxy.imageInfo.rotationDegrees
        submit(TextRequest(rotation) { InputImage.fromMediaImage(mediaImage, rotation) }, onResult, onError)
    }

    fun recognize(
        image: InputImage,
        onResult: (List<RecognizedLine>) -> Unit,
        onError: (Exception) -> Unit,
    ) = submit(TextRequest(image.rotationDegrees) { image }, onResult, onError)

    /**
     * Reads one still [bitmap] (see [recognize]), and when the upright reading is poor ([uprightReadsWell])
     * also the picture turned to each orientation [rotationsToTry] names (asked only then). The lines come
     * from the orientation that clearly reads best ([chooseOrientation]), with that orientation, so the
     * person can be told which way the text is turned. A turned attempt that fails counts as empty; only the
     * upright one reports an error. Attempts run one after the other, and a [cancel] or [close] stops the chain.
     */
    fun recognizeAnyOrientation(
        bitmap: Bitmap,
        rotationDegrees: Int = 0,
        rotationsToTry: () -> List<TextOrientation>,
        onResult: (TextReading) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        readOriented(
            { extra ->
                val total = (rotationDegrees + extra) % 360
                TextRequest(total) { InputImage.fromBitmap(bitmap, total) }
            },
            rotationsToTry,
            onResult,
            onError,
        )
    }

    /** As [recognizeAnyOrientation] for one live camera frame; the caller closes [imageProxy] once the answer fires. */
    @ExperimentalGetImage
    fun recognizeAnyOrientation(
        imageProxy: ImageProxy,
        rotationsToTry: () -> List<TextOrientation>,
        onResult: (TextReading) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            reportFrameWithoutImage(onError)
            return
        }
        val rotation = imageProxy.imageInfo.rotationDegrees
        readOriented(
            { extra ->
                val total = (rotation + extra) % 360
                TextRequest(total) { InputImage.fromMediaImage(mediaImage, total) }
            },
            rotationsToTry,
            onResult,
            onError,
        )
    }

    private fun readOriented(
        requestFor: (extraDegrees: Int) -> TextRequest,
        rotationsToTry: () -> List<TextOrientation>,
        onResult: (TextReading) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        submit(
            requestFor(0),
            onResult = { upright ->
                val turns = if (uprightReadsWell(upright)) emptyList() else rotationsToTry().filter { it != TextOrientation.UPRIGHT }
                // A good reading can still be turned (ML Kit reads rotated text): the lines' own angles tell.
                if (turns.isEmpty()) onResult(TextReading(upright, orientationFromAngles(upright))) else readTurns(requestFor, turns, upright, emptyMap(), onResult)
            },
            onError = onError,
        )
    }

    private fun readTurns(
        requestFor: (Int) -> TextRequest,
        remaining: List<TextOrientation>,
        upright: List<RecognizedLine>,
        done: Map<TextOrientation, List<RecognizedLine>>,
        onResult: (TextReading) -> Unit,
    ) {
        if (remaining.isEmpty()) {
            onResult(chooseOrientation(upright, done))
            return
        }
        val turn = remaining.first()
        val next = { lines: List<RecognizedLine> -> readTurns(requestFor, remaining.drop(1), upright, done + (turn to lines), onResult) }
        submit(requestFor(turn.rotationDegrees), onResult = next, onError = { next(emptyList()) })
    }

    private fun reportFrameWithoutImage(onError: (Exception) -> Unit) {
        if (closed) return
        val mine = generation
        // Like every other answer: on the delivery executor, unless closed or cancelled meanwhile.
        deliver.execute { if (!closed && mine == generation) onError(IllegalStateException("frame has no image")) }
    }

    private fun submit(
        request: TextRequest,
        onResult: (List<RecognizedLine>) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        if (closed) return
        val mine = generation

        fun current() = !closed && mine == generation
        source.process(
            request,
            onSuccess = { raw ->
                if (current()) {
                    val lines = orderPackageLines(raw.map { toRecognizedLine(it, request.rotationDegrees) })
                    deliver.execute { if (current()) onResult(lines) }
                }
            },
            onFailure = { error -> if (current()) deliver.execute { if (current()) onError(error) } },
        )
    }

    /** Drops every request still in flight; later requests work normally. */
    fun cancel() {
        generation++
    }

    override fun close() {
        if (closed) return
        closed = true
        source.close()
    }
}

private class MlKitTextSource : TextSource {
    private val recognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    override fun process(request: TextRequest, onSuccess: (List<RawTextLine>) -> Unit, onFailure: (Exception) -> Unit) {
        val image = try {
            request.toInputImage()
        } catch (error: RuntimeException) {
            onFailure(error)
            return
        }
        recognizer.process(image)
            .addOnSuccessListener { text ->
                onSuccess(
                    text.textBlocks.flatMap { it.lines }.map { line ->
                        RawTextLine(line.text, line.boundingBox, line.cornerPoints, line.confidence, line.angle)
                    },
                )
            }
            .addOnFailureListener { error -> onFailure(error) }
    }

    override fun close() {
        recognizer.close()
    }
}
