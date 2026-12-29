package com.sensescan.scanner

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.view.OrientationEventListener
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.sensescan.guidance.text.RotationAttemptPolicy
import com.sensescan.guidance.text.TextOrientation
import com.sensescan.guidance.text.TextReading
import java.io.Closeable
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * The package-text screen's reading: a live camera preview whose frames are recognized one at a
 * time, or one picked image decoded bounded ([UprightImageDecoder]) and recognized. Everything
 * answers on the main thread with the lines already ordered (see [PackageTextRecognizer]); the
 * recognized text is never logged. The camera path needs a phone to be exercised.
 */
class PackageTextScanner internal constructor(
    private val context: Context,
    private val recognizer: PackageTextRecognizer,
    private val mainExecutor: Executor,
    private val decode: (Uri) -> Bitmap?,
    /** Test seam: runs after the stale check, right before the recognizer is called. */
    private val beforeRecognize: () -> Unit = {},
    /** Test seam: milliseconds on a monotonic clock, for throttling the turned-picture attempts. */
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : Closeable {

    constructor(context: Context) : this(
        context,
        PackageTextRecognizer(context),
        ContextCompat.getMainExecutor(context),
        UprightImageDecoder(context)::decode,
    )

    private val generation = AtomicInteger()
    private val rotationPolicy = RotationAttemptPolicy()
    private val closeLock = Any()

    // Both guarded by closeLock. [recognizing]: a picture worker is inside the recognizer.
    private var closed = false
    private var recognizing = false
    private var provider: ProcessCameraProvider? = null
    private var cameraControl: CameraControl? = null

    /** Called on the main thread each time the camera starts to run, with whether it has a flashlight for [setTorch]. */
    var onCameraRuns: (hasTorch: Boolean) -> Unit = {}

    private var analysisExecutor: ExecutorService? = null
    private var orientationListener: OrientationEventListener? = null
    private var decodeExecutor: ExecutorService? = null

    /**
     * Binds the back camera to [owner] with a preview in [previewView] and recognizes frames, one
     * at a time, until [stopCamera]. [onLines] gets each result (possibly empty); [onError] only
     * when the camera cannot start.
     */
    @SuppressLint("UnsafeOptInUsageError")
    fun startCamera(
        owner: LifecycleOwner,
        previewView: PreviewView,
        onLines: (TextReading) -> Unit,
        onError: () -> Unit,
    ) {
        stopCamera()
        rotationPolicy.reset()
        val mine = generation.incrementAndGet()
        val executor = Executors.newSingleThreadExecutor().also { analysisExecutor = it }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                if (mine != generation.get()) return@addListener
                try {
                    val cameraProvider = future.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(AnalysisResolution.selector())
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    val busy = AtomicBoolean(false)
                    analysis.setAnalyzer(executor) { frame ->
                        // One frame in recognition at a time; the rest are dropped.
                        if (mine != generation.get() || !busy.compareAndSet(false, true)) {
                            frame.close()
                        } else {
                            // Turned pictures are tried only when the upright reading is poor, and throttled (see policy).
                            recognizer.recognizeAnyOrientation(
                                frame,
                                rotationsToTry = { rotationPolicy.rotationsToTry(clock()) },
                                onResult = { reading ->
                                    rotationPolicy.record(reading.orientation)
                                    frame.close()
                                    busy.set(false)
                                    if (mine == generation.get()) onLines(reading)
                                },
                                onError = {
                                    frame.close()
                                    busy.set(false)
                                },
                            )
                        }
                    }
                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    provider = cameraProvider
                    cameraControl = camera.cameraControl
                    // The picture rotation, and so the orientation hints, follows how the phone is held and not the
                    // screen (which stays portrait with auto-rotate off). The preview keeps the display rotation.
                    orientationListener?.disable()
                    orientationListener = heldRotationListener(context) { analysis.targetRotation = it }.also { it.enable() }
                    onCameraRuns(camera.cameraInfo.hasFlashUnit())
                } catch (error: Exception) {
                    onError()
                }
            },
            mainExecutor,
        )
    }

    /** Lights or puts out the flashlight of the running camera; nothing while it is stopped. */
    fun setTorch(on: Boolean) {
        cameraControl?.enableTorch(on)
    }

    /** Unbinds the camera, which also puts its flashlight out; frames still in recognition are dropped. */
    fun stopCamera() {
        generation.incrementAndGet()
        orientationListener?.disable()
        orientationListener = null
        cameraControl?.enableTorch(false)
        cameraControl = null
        provider?.unbindAll()
        provider = null
        analysisExecutor?.shutdown()
        analysisExecutor = null
    }

    /** Decodes [uri] (bounded, upright) and recognizes it. [onError] when it cannot be opened or read. */
    fun readImage(uri: Uri, onLines: (TextReading) -> Unit, onError: () -> Unit) {
        val mine = generation.incrementAndGet()
        val executor = decodeExecutor ?: Executors.newSingleThreadExecutor().also { decodeExecutor = it }
        executor.execute {
            val bitmap: Bitmap? = try {
                decode(uri)
            } catch (error: Exception) {
                null
            }
            // The check and the claim share a lock with close(): a close either lands before it (nothing is
            // asked, the picture is freed) or sees the claim and leaves releasing the recognizer to this worker.
            synchronized(closeLock) {
                // Closed or replaced while decoding: free the picture and ask the (possibly closed) recognizer nothing.
                if (mine != generation.get()) {
                    bitmap?.recycle()
                    return@execute
                }
                if (bitmap == null) {
                    mainExecutor.execute { if (mine == generation.get()) onError() }
                    return@execute
                }
                recognizing = true
            }
            val picture: Bitmap = bitmap ?: return@execute
            try {
                beforeRecognize()
                // A picture is tried in every orientation once, when the upright reading is poor.
                recognizer.recognizeAnyOrientation(
                    picture,
                    0,
                    rotationsToTry = { ALL_TURNS },
                    onResult = { reading ->
                        picture.recycle()
                        if (mine == generation.get()) onLines(reading)
                    },
                    onError = {
                        picture.recycle()
                        if (mine == generation.get()) onError()
                    },
                )
            } finally {
                val releaseNow = synchronized(closeLock) {
                    recognizing = false
                    closed
                }
                if (releaseNow) recognizer.close()
            }
        }
    }

    /**
     * Never waits for a recognition in flight, so the main thread is never blocked. If the worker is inside
     * the recognizer, it releases the recognizer when its call returns; otherwise it is released here, once.
     */
    override fun close() {
        val releaseNow = synchronized(closeLock) {
            if (closed) return
            closed = true
            stopCamera()
            decodeExecutor?.shutdown()
            decodeExecutor = null
            !recognizing
        }
        if (releaseNow) recognizer.close()
    }
}

/** Every orientation but the upright one, for a still picture read once. */
private val ALL_TURNS = TextOrientation.entries.filter { it != TextOrientation.UPRIGHT }
