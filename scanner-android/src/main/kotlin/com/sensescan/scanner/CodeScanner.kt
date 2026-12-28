package com.sensescan.scanner

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.ZoomSuggestionOptions
import com.sensescan.guidance.speech.ZoomChange
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.geometry.ImageRect
import com.sensescan.guidance.geometry.NormalizedRect
import com.sensescan.guidance.geometry.mapUprightBarcodeBox
import com.sensescan.guidance.read.CodeGatherer
import com.sensescan.guidance.read.FrameDecider
import com.sensescan.guidance.read.GatheredCode
import com.sensescan.guidance.state.DetectionFrame
import com.sensescan.guidance.target.TargetSelector
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** A barcode's decoded payload, delivered alongside the [DetectionFrame] that decoded it. */
data class DecodedBarcode(
    val rawValue: String,
    /** One of `Barcode.FORMAT_*`. */
    val format: Int,
    /**
     * What this code *is*, mapped by [scannedContentOf] from ML Kit's value type and
     * typed fields (see [typedFieldsOf]); see `:guidance-core`'s `ScannedContent`. The
     * default keeps every call site that only cares about the raw value compiling.
     */
    val content: ScannedContent = ScannedContent.PlainText(rawValue),
)

/**
 * Binds CameraX to a [LifecycleOwner] and ML Kit together, turning each analysed camera
 * frame into a [DetectionFrame] for `:guidance-core`.
 *
 * Every analysed frame is delivered through [onFrame], including empty ones (`box =
 * null`) -- [com.sensescan.guidance.state.GuidanceStateMachine] needs that steady
 * stream to run its detection-loss grace period correctly. [onFrame]'s second parameter
 * is that frame's mean luma (see [meanLuma]), delivered for every analysed frame
 * including ones ML Kit failed on or had no image for, since `:guidance-core`'s
 * `TorchPolicy` needs a steady luma stream to decide when to light the rear flash, not
 * just a stream of successful decodes. When several codes are in view, a single
 * [TargetSelector] instance owned by this class picks which one the guidance follows,
 * so the caller never has to reconcile several candidates itself. [onDecoded] fires once
 * per successful decode, delivered before the [DetectionFrame] that carries `decoded =
 * true` so a listener can have the value in hand by the time it observes the state
 * transition.
 *
 * **Several codes in view.** The target lock above follows one code, but every frame's
 * distinct readable codes also feed a [CodeGatherer]. The first frame with two or more opens
 * a window of about a second during which no single-code decision is made; when it closes,
 * one confirmed code is delivered through [onDecoded] like any other read, and two or more
 * through [onSeveralDecoded]. The guidance (tones, haptics, the target lock) is untouched.
 * Values are never logged.
 *
 * Both callbacks always run on the main thread, regardless of which thread analysis
 * happens on.
 *
 * The live ZXing fallback (see [liveZxingScheduler], [attemptLiveZxing]) relies on one
 * more fact about this class's own threading, not just [onFrame]/[onDecoded]'s: ML Kit's
 * `Task` listeners in [analyze] (`addOnSuccessListener`/`addOnFailureListener`/
 * `addOnCompleteListener`) are given [mainExecutor] explicitly, so this does not depend on
 * the library default (documented as the application main thread)
 * (https://developers.google.com/android/guides/tasks). So [handleResult] -- and with it
 * [targetSelector], [frameDecider] and [liveZxingScheduler] -- only ever runs on
 * the main thread; [mainExecutor] also delivers [onDecoded]/[onFrame]. The live ZXing
 * decode itself is the one piece of real work that
 * happens off that thread, on [liveZxingExecutor]; its result is always posted back
 * through [mainExecutor] before touching [frameDecider] or [liveZxingScheduler] again
 * (see [onLiveZxingResult]), so neither is ever touched from two threads.
 *
 * Back camera only: ask [hasBackCamera] before [start]. A camera that is there but does not
 * start is told through [onStartFailed].
 */
class CodeScanner(
    private val context: Context,
    private val onFrame: (DetectionFrame, Int) -> Unit,
    private val onDecoded: (DecodedBarcode) -> Unit = {},
    /**
     * M5: fires once, after the [onFrame] that closed the gathering window, when two or
     * more different codes were read in view together (see [CodeGatherer]): every one that
     * repeated in the window, distinct by format and value, in the order first seen. No
     * [onDecoded] and no `decoded = true` frame accompany it; the caller stops scanning and
     * lets the person choose. Never fires for one code, which is read through [onDecoded]
     * exactly as before. The default keeps every existing caller compiling and behaving as
     * it did.
     */
    private val onSeveralDecoded: (List<DecodedBarcode>) -> Unit = {},
    /**
     * Z1: fires, on the main thread, each time ML Kit's zoom suggestion changes the camera's
     * zoom, classified against the ratio before it ([ZoomChangeClassifier]). Never fires for
     * the initial 1x state or for [resetZoom].
     */
    private val onZoomChange: (ZoomChange) -> Unit = {},
    /** Fires, on the main thread, when the camera could not be started. Another [start] tries again. */
    private val onStartFailed: () -> Unit = {},
) {

    init {
        PublicSuffixWarmUp.start()
    }

    private val targetSelector = TargetSelector()

    /**
     * Decides, per frame, whether a read ends the scan: a code must repeat ([ReadConfirmer]),
     * and while two or more different codes are in view a window of about a second gathers them
     * and ends in one result or a list ([CodeGatherer]). Confined to the main thread, see [FrameDecider].
     */
    private val frameDecider = FrameDecider<Barcode>(::gatheredCodeOf)
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val framePerfMeter = FramePerfMeter()
    private var analysisExecutor: ExecutorService? = null

    /** Decides when a live ZXing retry may run; see this class's threading note above. */
    private val liveZxingScheduler = LiveZxingScheduler()

    /** Runs the live ZXing decode itself, off the main thread; see [attemptLiveZxing]. */
    private var liveZxingExecutor: ExecutorService? = null

    /**
     * Counts reserved attempts across the scanner's lifetime, for the `attempt=<n>`
     * diagnostic -- incremented once [attemptLiveZxing] confirms it has somewhere to run
     * (past the [closed] guard), before it is known whether [prepareLiveZxingCrop] even
     * finds something to crop.
     */
    private var liveZxingAttemptCount = 0

    /**
     * Set by [close]. A live ZXing decode runs on its own background thread and can
     * still be in flight when the scanner is closed; checked right before every delivery
     * that touches [frameDecider] or fires [onDecoded]/[onFrame] from
     * [onLiveZxingResult], on the main thread -- the same guard [ImageCodeReader] uses for
     * its own background retry (see commit bcf5771). Also checked before ever reserving a
     * new live ZXing attempt or creating [liveZxingExecutor] (see [handleResult] and
     * [liveZxingExecutorInstance]): an ML Kit `Task` listener already in flight when
     * [close] runs can still call [handleResult] afterwards (listeners are posted to the
     * main thread, see this class's threading note above), and without this guard it
     * would create a fresh executor nothing ever shuts down -- [close] already shut the old one down with `shutdownNow()`, and there is no
     * caller left who wants a decode's result.
     */
    @Volatile
    private var closed = false

    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraControl: CameraControl? = null
    private val zoomGate = ZoomSuggestionGate(
        applyZoom = { ratio -> cameraControl?.setZoomRatio(ratio) },
        post = { task -> mainExecutor.execute(task) },
        onChange = { change -> onZoomChange(change) },
    )

    /** Test seam: the zoom ratio the gate last applied (1x after a reset). */
    val zoomRatioForTest: Float get() = zoomGate.currentRatio

    /** Test seam: how many times the zoom was reset. */
    val zoomResetCountForTest: Int get() = zoomGate.resetCount

    /** Test seam: the same path an ML Kit zoom suggestion takes. */
    fun suggestZoomForTest(ratio: Float) = zoomGate.suggest(ratio)

    private var barcodeScanner: com.google.mlkit.vision.barcode.BarcodeScanner? = null

    private var lastDiagnosticLogMillis: Long = 0L

    /**
     * Whether the currently bound camera has a rear flash unit. False before the first
     * successful bind, and after [stop] until the next one -- there is no camera bound
     * to ask in between.
     */
    var hasTorch: Boolean = false
        private set

    /**
     * The torch state last requested through [setTorch], applied to the camera as soon
     * as one with a flash unit is bound; see [bindCamera]. Kept even while unbound so a
     * caller does not have to sequence its own torch calls around binding completing
     * asynchronously.
     */
    private var requestedTorchOn: Boolean = false

    /** Whether the device has the camera this class reads with. A front camera alone is not enough. */
    val hasBackCamera: Boolean get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA)

    /** Counts the calls to [start] and [stop]: the camera answers later, and by then it may not be wanted. */
    private var startAttempt = 0

    /**
     * Binds the camera to [lifecycleOwner] and starts delivering frames. Safe to call
     * again after [stop] to resume; a no-op while already bound.
     *
     * @param previewView optional camera preview surface. Low-vision users benefit from
     *   seeing the live image even while the app is primarily audio/haptic driven, but
     *   guidance works without it.
     */
    fun start(lifecycleOwner: LifecycleOwner, previewView: PreviewView? = null) {
        if (cameraProvider != null) return

        val executor = analysisExecutor ?: Executors.newSingleThreadExecutor().also { analysisExecutor = it }
        val attempt = ++startAttempt
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (attempt == startAttempt) {
                    try {
                        bindCamera(providerFuture.get(), lifecycleOwner, previewView, executor)
                    } catch (error: Exception) {
                        Log.e(TAG, "The camera could not be started", error)
                        onStartFailed()
                    }
                }
            },
            mainExecutor,
        )
    }

    /**
     * Unbinds the camera. The ML Kit client and its executor are kept alive so [start]
     * can resume cheaply.
     *
     * Turns the torch off explicitly, first: unbinding the camera also turns it off as
     * a side effect, but a caller such as `LiveGuidanceActivity` needs that to be a
     * deterministic part of stopping, not an incidental consequence of unbinding it
     * happens not to rely on. [setTorch]'s remembered request is cleared too, so a
     * later [start] begins unlit rather than reapplying a stale request from before this
     * [stop] -- the caller (see `TorchPolicy.reset`) decides afresh what the new session
     * starts with.
     */
    fun stop() {
        startAttempt++
        cameraControl?.enableTorch(false)
        requestedTorchOn = false
        cameraProvider?.unbindAll()
        cameraProvider = null
        cameraControl = null
        hasTorch = false
    }

    /**
     * Requests the rear flash on or off. Safe to call at any time: while unbound, or
     * while bound to a camera with no flash unit ([hasTorch] false), the request is
     * simply remembered ([requestedTorchOn]) and applied the next time a camera with a
     * flash unit is bound, in [bindCamera].
     */
    fun setTorch(on: Boolean) {
        requestedTorchOn = on
        if (hasTorch) cameraControl?.enableTorch(on)
    }

    /**
     * Drops the current target lock, so the next detection acquires fresh from the frame
     * centre, and forgets any read still waiting for confirmation.
     */
    fun resetTarget() {
        targetSelector.reset()
        frameDecider.reset()
    }

    /** Z1: puts the camera back at 1x without reporting a [ZoomChange]; a new scan starts there. */
    fun resetZoom() {
        zoomGate.reset()
    }

    /**
     * [stop]s, then closes the ML Kit client and shuts down the analysis and live-ZXing
     * executors. Call once, when done for good.
     *
     * [liveZxingExecutor] is shut down with `shutdownNow()`, not a graceful `shutdown()`:
     * once closed there is no caller left who could want an in-flight decode's result
     * (see [closed]), so there is nothing to wait for -- mirroring [ImageCodeReader.close].
     */
    fun close() {
        closed = true
        stop()
        barcodeScanner?.close()
        barcodeScanner = null
        analysisExecutor?.shutdown()
        analysisExecutor = null
        liveZxingExecutor?.shutdownNow()
        liveZxingExecutor = null
    }

    private fun bindCamera(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView?,
        executor: ExecutorService,
    ) {
        val previewUseCase = Preview.Builder().build().also { preview ->
            previewView?.let { view -> preview.surfaceProvider = view.surfaceProvider }
        }

        val analysisUseCase = ImageAnalysis.Builder()
            .setResolutionSelector(AnalysisResolution.selector())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        provider.unbindAll()
        val camera = provider.bindToLifecycle(
            lifecycleOwner,
            CameraSelector.DEFAULT_BACK_CAMERA,
            previewUseCase,
            analysisUseCase,
        )
        cameraControl = camera.cameraControl
        zoomGate.reset()
        hasTorch = camera.cameraInfo.hasFlashUnit()
        // Re-apply whatever setTorch last requested -- it may have been called before
        // this bind finished, or this may be a rebind after a previous stop().
        if (hasTorch && requestedTorchOn) cameraControl?.enableTorch(true)

        val scanner = barcodeScanner ?: BarcodeScanning.getClient(buildScannerOptions(camera)).also {
            barcodeScanner = it
        }

        analysisUseCase.setAnalyzer(executor) { imageProxy -> analyze(imageProxy, scanner) }
        cameraProvider = provider
    }

    /**
     * Builds ML Kit's options with every format enabled -- this app has no reason to
     * prefer one symbology over another -- and a zoom suggestion wired to the bound
     * camera's own [CameraControl], so ML Kit can ask the camera to zoom in on a code
     * that is too small to decode rather than the user having to guess how much closer
     * to move.
     */
    private fun buildScannerOptions(camera: androidx.camera.core.Camera): BarcodeScannerOptions {
        val maxZoomRatio = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
        val zoomSuggestionOptions = ZoomSuggestionOptions.Builder { zoomRatio ->
            zoomGate.suggest(zoomRatio)
            true
        }
            .setMaxSupportedZoomRatio(maxZoomRatio)
            .build()

        return BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .enableAllPotentialBarcodes()
            .setZoomSuggestionOptions(zoomSuggestionOptions)
            .build()
    }

    @SuppressLint("UnsafeOptInUsageError")
    private fun analyze(imageProxy: ImageProxy, scanner: com.google.mlkit.vision.barcode.BarcodeScanner) {
        // Read before ML Kit processing and before the image is closed: ImageProxy.close()
        // invalidates the plane buffer meanLuma reads. Computed for every analysed frame,
        // regardless of what happens to it afterwards, so the torch decision downstream
        // sees a steady stream rather than gaps whenever ML Kit has nothing to say.
        val lumaPlane = imageProxy.planes[0]
        val luma = meanLuma(lumaPlane.buffer, imageProxy.width, imageProxy.height, lumaPlane.rowStride)

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            deliverEmptyFrame(luma)
            return
        }

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val width = imageProxy.width
        val height = imageProxy.height
        val startedNanos = SystemClock.elapsedRealtimeNanos()
        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)

        scanner.process(inputImage)
            .addOnSuccessListener(mainExecutor) { barcodes ->
                // lumaPlane.buffer/rowStride are only valid until imageProxy.close(),
                // below in addOnCompleteListener -- safe here because this listener (see
                // this class's threading note) runs and returns before that listener
                // fires, and handleResult only ever reads them synchronously, before it
                // returns too (see attemptLiveZxing).
                handleResult(barcodes, width, height, rotationDegrees, luma, lumaPlane.buffer, lumaPlane.rowStride)
            }
            .addOnFailureListener(mainExecutor) { error ->
                Log.e(TAG, "ML Kit barcode processing failed", error)
                deliverEmptyFrame(luma)
            }
            .addOnCompleteListener(mainExecutor) {
                imageProxy.close()
                // M6: on the main executor, so the meter needs no lock. Sizes and times only, never content.
                framePerfMeter.record(width, height, SystemClock.elapsedRealtimeNanos() - startedNanos)
                    ?.let { line -> Log.d(PERF_LOG_TAG, line) }
            }
    }

    private fun handleResult(
        barcodes: List<Barcode>,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        luma: Int,
        lumaBuffer: ByteBuffer,
        lumaRowStride: Int,
    ) {
        val candidates = barcodes.mapNotNull { barcode ->
            val box = barcode.boundingBox ?: return@mapNotNull null
            val rawBox = ImageRect(box.left, box.top, box.right, box.bottom)
            val normalized = mapUprightBarcodeBox(
                box = rawBox,
                imageProxyWidth = width,
                imageProxyHeight = height,
                rotationDegrees = rotationDegrees,
            )
            Triple(barcode, normalized, rawBox)
        }

        val selectedIndex = targetSelector.select(candidates.map { it.second })
        val selected = selectedIndex?.let { candidates[it] }

        val nowMillis = SystemClock.elapsedRealtime()
        val rawValue = selected?.first?.readValue
        val format = selected?.first?.format ?: Barcode.FORMAT_UNKNOWN
        // A single read is not enough: decorative drawings have been read as Code 39 with
        // different content on each attempt. Only a confirmed read ends the scan.
        val read = isDecoded(rawValue, format)

        // M5: every distinct code ML Kit actually read in this frame, not just the one the
        // guidance follows; FrameDecider holds back the single-code decision while a window
        // gathers several, then closes it with one code or a list.
        val readable = barcodes.filter { isDecoded(it.readValue, it.format) }
        val decision = frameDecider.onFrame(readable, target = selected?.first?.takeIf { read }, nowMillis = nowMillis)
        val gatheredOne = (decision as? FrameDecider.Decision.Single)?.takeIf { it.fromGathering }?.barcode
        val gatheredSeveral = (decision as? FrameDecider.Decision.Several)?.barcodes
        val decoded = decision is FrameDecider.Decision.Single

        logDiagnostics(
            rotationDegrees = rotationDegrees,
            width = width,
            height = height,
            rawBox = selected?.third,
            normalized = selected?.second,
            decoded = decoded,
            format = selected?.first?.format,
            readValue = if (read) rawValue else null,
            readValueType = selected?.first?.valueType,
            luma = luma,
            boxes = candidates.map { (barcode, _, raw) -> FrameBox(raw, barcode.format, isDecoded(barcode.rawValue, barcode.format)) },
        )

        // Only when this frame has a target ML Kit saw but could not read -- exactly
        // the case isDecoded rejects -- and only when LiveZxingScheduler says a live
        // ZXing retry is due (see this class's threading note for why it is safe to call
        // it here, synchronously, on the same thread every frame). Skipped entirely once
        // closed (see [closed]'s KDoc): an ML Kit listener still pending when [close] ran
        // can reach here afterwards, and reserving an attempt for it just to release it
        // straight back in [attemptLiveZxing] would be pure waste -- there is no caller
        // left who wants the result.
        val seenButUnreadable = selected != null && !read
        if (!closed) {
            val liveZxingGeneration = liveZxingScheduler.onFrame(seenButUnreadable, nowMillis)
            if (liveZxingGeneration != null && selected != null) {
                attemptLiveZxing(
                    generation = liveZxingGeneration,
                    uprightBox = selected.third,
                    imageProxyWidth = width,
                    imageProxyHeight = height,
                    rotationDegrees = rotationDegrees,
                    lumaBuffer = lumaBuffer,
                    lumaRowStride = lumaRowStride,
                    normalizedBoxForDelivery = selected.second,
                    luma = luma,
                    nowMillis = nowMillis,
                )
            }
        }

        // The code the frame reports as read: the target the guidance follows, or the single
        // code a gathering window ended with (its box, when this frame still shows it).
        val deliveredBarcode = (decision as? FrameDecider.Decision.Single)?.barcode
        val deliveredBox = gatheredOne
            ?.let { one -> candidates.firstOrNull { gatheredCodeOf(it.first) == gatheredCodeOf(one) }?.second }
            ?: selected?.second
        val frame = DetectionFrame(
            box = deliveredBox,
            decoded = decoded,
            timestampMillis = nowMillis,
        )

        mainExecutor.execute {
            // Delivered before onFrame so a listener already has the decoded value in
            // hand by the time it observes the frame that carries `decoded = true`.
            if (deliveredBarcode != null) onDecoded(decodedBarcodeOf(deliveredBarcode))
            onFrame(frame, luma)
            // After the frame, so the guidance for it has run before the caller stops everything.
            if (gatheredSeveral != null) onSeveralDecoded(gatheredSeveral.map(::decodedBarcodeOf))
        }
    }

    /** The format and value that identify a code across frames; callers only pass barcodes that were read. */
    private fun gatheredCodeOf(barcode: Barcode): GatheredCode = GatheredCode(barcode.format, barcode.readValue.orEmpty())

    private fun decodedBarcodeOf(barcode: Barcode): DecodedBarcode {
        val rawValue = barcode.readValue.orEmpty()
        val content = scannedContentOf(rawValue, typedFieldsOf(barcode))
        return DecodedBarcode(rawValue, barcode.format, withUpcEMark(content, barcode.format == Barcode.FORMAT_UPC_E))
    }

    /**
     * Crops this frame's target out of the still-open image's Y plane with
     * [prepareLiveZxingCrop] and hands it to ZXing on a background thread, if a usable
     * crop is found. Must only be called synchronously from within [handleResult] --
     * [lumaBuffer] is only valid while the image behind it is still open (see [analyze]).
     * [prepareLiveZxingCrop] copies the bytes it needs into a fresh, independent
     * [ByteArray] before this method returns, so the background decode below never
     * touches the plane itself.
     *
     * [LiveZxingScheduler.onFrame] already reserved this attempt (`busy = true`) before
     * calling here; every early return below releases that reservation at once with
     * [LiveZxingScheduler.onAttemptFinished] rather than leaving it stuck until a decode
     * that will never happen -- see [closed]'s KDoc for why an already-closed scanner is
     * one of those early returns, and
     * [shouldRethrowLiveZxingFailure]'s KDoc for why a crop-step failure is another: only a [RuntimeException] is swallowed here, the
     * same policy the background decode below applies to ZXing itself.
     *
     * [prepareLiveZxingCrop] runs its rotation step here too, on this thread, right
     * before the timed block below -- not inside it. Two reasons: [LiveZxingScheduler]'s
     * adaptive backoff is calibrated against ZXing's own decode cost (see its KDoc), so
     * folding an unrelated byte-copy/rotation into that measurement would throw the
     * backoff off; and the rotation only ever touches the already-cropped bytes -- capped
     * small by [computeLiveZxingCrop]'s `maxCropSide`, never the whole frame -- so its
     * cost here is negligible next to a camera frame's own analysis budget.
     * `PlanarYUVLuminanceSource.isRotateSupported()` is false in ZXing 3.5.3 (checked
     * directly against `core-3.5.3.jar`), so without it, a 1D code held upright on a
     * 90/270-rotated frame would appear vertical to ZXing's row-scanning readers and
     * never decode.
     */
    private fun attemptLiveZxing(
        generation: LiveZxingScheduler.SightingGeneration,
        uprightBox: ImageRect,
        imageProxyWidth: Int,
        imageProxyHeight: Int,
        rotationDegrees: Int,
        lumaBuffer: ByteBuffer,
        lumaRowStride: Int,
        normalizedBoxForDelivery: NormalizedRect,
        luma: Int,
        nowMillis: Long,
    ) {
        val executor = liveZxingExecutorInstance()
        if (executor == null) {
            // Closed between the scheduler reserving this attempt and this call --
            // never create a fresh executor just to serve a scanner nobody can read a
            // result from any more (see [closed]'s KDoc).
            liveZxingScheduler.onAttemptFinished(generation, durationMillis = 0L, endMillis = nowMillis)
            return
        }

        val attemptNumber = ++liveZxingAttemptCount
        val prepared = try {
            prepareLiveZxingCrop(uprightBox, imageProxyWidth, imageProxyHeight, rotationDegrees, lumaBuffer, lumaRowStride)
        } catch (error: Throwable) {
            // The crop/rotate step is our own pure code, not third-party like ZXing
            // below, but an unexpected exception here must still not disable the
            // fallback for the rest of the scanner's lifetime -- release first, always,
            // then decide whether to mask it or let it propagate (see
            // [shouldRethrowLiveZxingFailure]'s KDoc).
            liveZxingScheduler.onAttemptFinished(generation, durationMillis = 0L, endMillis = nowMillis)
            if (shouldRethrowLiveZxingFailure(error)) throw error
            Log.w(TAG, "zxingLive attempt=$attemptNumber: crop step failed with unexpected ${error.javaClass.simpleName}")
            return
        }
        if (prepared == null) {
            liveZxingScheduler.onAttemptFinished(generation, durationMillis = 0L, endMillis = nowMillis)
            return
        }
        val (cropWidth, cropHeight, luminance) = prepared
        val startElapsedMillis = SystemClock.elapsedRealtime()

        executor.execute {
            var reads: List<DecodedBarcode> = emptyList()
            var caughtError: Throwable? = null
            try {
                reads = decodeWithZxingLuminance(cropWidth, cropHeight, luminance)
            } catch (error: Throwable) {
                // ZXing is third-party code handed a hostile crop; an unexpected
                // RuntimeException here must not take down a background thread nothing
                // else is watching -- the same reasoning as
                // ImageCodeReader.safeDecodeWithZxing for the still-image retry. Anything
                // else (chiefly a VirtualMachineError) is captured, not swallowed: the
                // scheduler reservation below is released unconditionally either way, but
                // this is rethrown afterwards instead of being masked as "found nothing".
                if (shouldRethrowLiveZxingFailure(error)) {
                    caughtError = error
                } else {
                    Log.w(TAG, "zxingLive attempt=$attemptNumber: unexpected ${error.javaClass.simpleName}")
                }
            }
            val endElapsedMillis = SystemClock.elapsedRealtime()
            val durationMillis = endElapsedMillis - startElapsedMillis

            // Posted to main *before* any rethrow below, so the scheduler reservation is
            // always released -- via onLiveZxingResult -> onAttemptFinished -- regardless
            // of whether this attempt found nothing, failed, or is about to propagate a
            // VirtualMachineError.
            mainExecutor.execute {
                onLiveZxingResult(
                    generation = generation,
                    reads = reads,
                    attemptNumber = attemptNumber,
                    durationMillis = durationMillis,
                    endElapsedMillis = endElapsedMillis,
                    cropWidth = cropWidth,
                    cropHeight = cropHeight,
                    normalizedBox = normalizedBoxForDelivery,
                    luma = luma,
                )
            }
            caughtError?.let { throw it }
        }
    }

    /**
     * Returns null, rather than creating [liveZxingExecutor], once [closed] -- see
     * [closed]'s KDoc for the leak this guards against.
     */
    private fun liveZxingExecutorInstance(): ExecutorService? {
        if (closed) return null
        return liveZxingExecutor ?: Executors.newSingleThreadExecutor().also { liveZxingExecutor = it }
    }

    /**
     * Runs on the main thread (see this class's threading note) -- the only place
     * outside [handleResult] that touches [liveZxingScheduler] or [frameDecider], so
     * neither is ever touched from two threads. [closed] is checked first, exactly like
     * [ImageCodeReader]'s equivalent guard (commit bcf5771): a decode still in flight
     * when the scanner is closed must not deliver anything, or touch state a fresh
     * [CodeScanner] now owns instead.
     *
     * Diagnostics only ever log a hash and a length for a found value, never the value
     * itself -- see [logDiagnostics].
     */
    private fun onLiveZxingResult(
        generation: LiveZxingScheduler.SightingGeneration,
        reads: List<DecodedBarcode>,
        attemptNumber: Int,
        durationMillis: Long,
        endElapsedMillis: Long,
        cropWidth: Int,
        cropHeight: Int,
        normalizedBox: NormalizedRect,
        luma: Int,
    ) {
        if (closed) return

        val gaveUp = liveZxingScheduler.onAttemptFinished(generation, durationMillis, endElapsedMillis)
        val found = reads.isNotEmpty()
        Log.d(TAG, "zxingLive attempt=$attemptNumber durationMs=$durationMillis found=$found crop=${cropWidth}x$cropHeight")
        if (gaveUp) {
            Log.d(TAG, "zxingLive attempt=$attemptNumber durationMs=$durationMillis exceeded the ceiling; giving up for this sighting")
        }

        val result = reads.firstOrNull() ?: return
        val nowMillis = SystemClock.elapsedRealtime()
        // Same rules as an ML Kit read (see handleResult), decided here on the main thread
        // where the frames are decided: not while several codes are being gathered, and a
        // single ZXing read is not enough either.
        if (!frameDecider.acceptLiveZxing(result.format, result.rawValue, nowMillis)) return

        // Same delivery order as handleResult: onDecoded before onFrame.
        onDecoded(result)
        onFrame(DetectionFrame(box = normalizedBox, decoded = true, timestampMillis = nowMillis), luma)
    }

    /**
     * [seenButUnreadable] is always false here: an empty frame (no [android.media.Image],
     * or an ML Kit processing failure) has no target, exactly like a frame ML Kit
     * genuinely saw nothing on. Called from two different threads depending on which of
     * those two cases it is (see [analyze]) -- [liveZxingScheduler] is only ever touched
     * from the main thread (see this class's threading note), so this call happens
     * inside the same [mainExecutor] block as [onFrame]'s delivery, not before it.
     */
    private fun deliverEmptyFrame(luma: Int) {
        val nowMillis = SystemClock.elapsedRealtime()
        val frame = DetectionFrame(box = null, decoded = false, timestampMillis = nowMillis)
        mainExecutor.execute {
            liveZxingScheduler.onFrame(seenButUnreadable = false, nowMillis = nowMillis)
            onFrame(frame, luma)
        }
    }

    /**
     * Logs rotation, buffer size and the selected target's raw and normalised box. This
     * is the trail the parent uses to confirm on-device that left/right is never
     * inverted (acceptance criterion 2).
     *
     * A frame that has a target is logged every time, unconditionally: rate-limiting it
     * is exactly what let 143 consecutive "no target" lines hide the frames that
     * actually carried a code during the tester's first device run, and left/right
     * could not be verified from the log at all. Only the "no target" case -- which
     * fires on essentially every frame while nothing is in view -- stays rate-limited,
     * so continuous scanning does not flood logcat.
     */
    private fun logDiagnostics(
        rotationDegrees: Int,
        width: Int,
        height: Int,
        rawBox: ImageRect?,
        normalized: NormalizedRect?,
        decoded: Boolean,
        format: Int?,
        readValue: String?,
        readValueType: Int?,
        luma: Int,
        boxes: List<FrameBox>,
    ) {
        if (normalized == null) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastDiagnosticLogMillis < DIAGNOSTIC_LOG_INTERVAL_MILLIS) return
            lastDiagnosticLogMillis = now
            Log.d(TAG, "rotationDegrees=$rotationDegrees imageSize=${width}x$height no target luma=$luma")
            return
        }

        val formatName = format?.let { barcodeFormatNameFor(it) } ?: BarcodeFormatName.UNKNOWN
        // `decoded` is the confirmed outcome; `read` is this frame's raw read. The value
        // itself is never logged, since it may be a payment link or personal data; a hash
        // and a length are enough to tell whether successive reads agree.
        val readSummary = readValue?.let { " read=true ${valueDiagnostic(it, readValueType)}" }
            ?: " read=false"
        Log.d(
            TAG,
            "rotationDegrees=$rotationDegrees imageSize=${width}x$height rawBox=$rawBox " +
                "centerX=${normalized.centerX} centerY=${normalized.centerY} " +
                "decoded=$decoded format=$formatName$readSummary luma=$luma ${frameBoxesDiagnostic(boxes)}",
        )
    }

    private companion object {
        const val TAG = "SenseScanDiag"
        const val DIAGNOSTIC_LOG_INTERVAL_MILLIS = 500L
    }
}
