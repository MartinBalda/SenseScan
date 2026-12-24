package com.sensescan.scanner

import android.util.Size
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy

/**
 * The size [CodeScanner] asks CameraX to analyse.
 *
 * An `ImageAnalysis` with no resolution set gets CameraX's default of about 640x480. A dense QR
 * code (a vCard, for example) has too few pixels per module at that size for ML Kit to decode
 * it, and a code that is read from a saved image works, so the camera, not the decoder, was the
 * limit. [TARGET_WIDTH] x [TARGET_HEIGHT] is the 720p class: about three to five times the pixels of
 * the default, and the largest step that keeps analysis affordable on low-end phones (the cost
 * is logged under [PERF_LOG_TAG]; measure it before raising this).
 *
 * The aspect ratio is not changed: the selector keeps CameraX's 4:3 default, the same as the
 * `Preview`, so both use cases share one field of view. CameraX picks the closest supported
 * size of that ratio at or above the target (1440x1080 on the two phones measured), else the closest below it.
 * The live ZXing crop's 800 px cap is deliberately left as it was (see [computeLiveZxingCrop]);
 * `DenseQrLiveCropTest` shows a dense QR still decodes after that cap subsamples it.
 */
object AnalysisResolution {
    const val TARGET_WIDTH = 1280
    const val TARGET_HEIGHT = 720

    /**
     * The selector for the analysis use case. `AnalysisResolutionSelectorTest` reads it back; the
     * size CameraX actually delivers can only be checked on a device.
     */
    fun selector(): ResolutionSelector = ResolutionSelector.Builder()
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .setResolutionStrategy(
            ResolutionStrategy(
                Size(TARGET_WIDTH, TARGET_HEIGHT),
                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
            ),
        )
        .build()
}
