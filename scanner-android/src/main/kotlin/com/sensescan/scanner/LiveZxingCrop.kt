package com.sensescan.scanner

import com.sensescan.guidance.geometry.ImageRect
import com.sensescan.guidance.geometry.mapUprightBoxToRawBuffer
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val QUIET_ZONE_MARGIN_RATIO = 0.15
private const val MIN_MARGIN_PX = 8
private const val MAX_CROP_SIDE = 800

/**
 * A crop ready for a live ZXing retry: [rect] in the Y plane's own full-resolution pixel
 * space (already mapped out of ML Kit's upright box by
 * `com.sensescan.guidance.geometry.mapUprightBoxToRawBuffer` -- this file never sees
 * upright coordinates), and [downsampleFactor] the stride [copyYPlaneCrop] should read
 * at so a very large crop still bounds ZXing's own decode cost.
 */
data class LiveZxingCrop(val rect: ImageRect, val downsampleFactor: Int)

/**
 * Expands [box] by a quiet-zone margin and clamps it to the Y plane's own
 * [planeWidth] x [planeHeight] bounds, or returns null when the result is degenerate.
 *
 * QR (and every 2D symbology ZXing tries here) needs a light quiet zone around its
 * finder patterns to be recognised at all -- measured directly: three of the
 * tester's real images failed to decode with **zero** quiet zone and read fine once one
 * was added back (22-43px in those images).
 * [marginRatio] (15% of the box's larger side, per edge) reproduces a margin like that
 * from the box ML Kit already reports; [minMarginPx] floors it so a box reported very
 * early -- while the code is still tiny in frame -- still gets a few real pixels of
 * margin rather than a fraction of one.
 *
 * The margin can push the crop past the plane's own edge when the code sits near a
 * border; clamping there is correct (there is no more plane to read). If clamping, or
 * [box] itself, leaves a non-positive width or height, this returns null rather than
 * handing [copyYPlaneCrop] a rectangle it cannot copy.
 *
 * [maxCropSide] bounds decode cost for the rare case of a code filling most of the
 * frame: rather than shrinking the crop (and risking cutting off the code), the crop
 * keeps its full extent and [copyYPlaneCrop] instead subsamples it by
 * [LiveZxingCrop.downsampleFactor]. This has not been measured on-device; if the A21s
 * shows ZXing struggling on a downsampled crop, this is the number to revisit.
 */
fun computeLiveZxingCrop(
    box: ImageRect,
    planeWidth: Int,
    planeHeight: Int,
    marginRatio: Double = QUIET_ZONE_MARGIN_RATIO,
    minMarginPx: Int = MIN_MARGIN_PX,
    maxCropSide: Int = MAX_CROP_SIDE,
): LiveZxingCrop? {
    val boxWidth = box.right - box.left
    val boxHeight = box.bottom - box.top
    if (boxWidth <= 0 || boxHeight <= 0) return null

    val margin = maxOf(minMarginPx, (marginRatio * maxOf(boxWidth, boxHeight)).roundToInt())

    val left = (box.left - margin).coerceIn(0, planeWidth)
    val top = (box.top - margin).coerceIn(0, planeHeight)
    val right = (box.right + margin).coerceIn(0, planeWidth)
    val bottom = (box.bottom + margin).coerceIn(0, planeHeight)

    val width = right - left
    val height = bottom - top
    if (width <= 0 || height <= 0) return null

    val largerSide = maxOf(width, height)
    val downsampleFactor = if (largerSide > maxCropSide) ceil(largerSide.toDouble() / maxCropSide).toInt() else 1

    return LiveZxingCrop(rect = ImageRect(left, top, right, bottom), downsampleFactor = downsampleFactor)
}

/**
 * Copies the Y-plane bytes inside [crop] out of [source] into a tightly packed
 * [ByteArray] -- one byte per output pixel, row-major, no [sourceRowStride] padding --
 * ready for `decodeWithZxingLuminance`. [downsampleFactor] skips that many source pixels
 * between samples on both axes (1 keeps every pixel); the returned width/height are
 * `ceil(cropWidth/factor) x ceil(cropHeight/factor)`.
 *
 * Pixel stride is assumed to be 1: true for every `ImageProxy` Y plane this app reads
 * (`ImageFormat.YUV_420_888`'s Y plane is always tightly packed per pixel; only chroma
 * planes can have a pixel stride above 1, and this never reads them). Absolute
 * [ByteBuffer] reads, like [meanLuma], leave [source]'s position untouched for whoever
 * reads the plane next.
 *
 * This is a pure function precisely so the row-stride handling can be tested without a
 * device: The `ImageCodeReader.decodeBounds` shipped once with untested glue that never
 * delivered pixels at all -- exactly the class of
 * defect a bad `sourceRowStride` offset here would repeat.
 */
fun copyYPlaneCrop(
    source: ByteBuffer,
    sourceRowStride: Int,
    crop: ImageRect,
    downsampleFactor: Int = 1,
): Triple<Int, Int, ByteArray> {
    require(downsampleFactor >= 1) { "downsampleFactor must be at least 1, was $downsampleFactor" }
    val cropWidth = crop.right - crop.left
    val cropHeight = crop.bottom - crop.top
    require(cropWidth > 0 && cropHeight > 0) { "crop must have a positive size, was $crop" }

    val outWidth = ceilDiv(cropWidth, downsampleFactor)
    val outHeight = ceilDiv(cropHeight, downsampleFactor)
    val out = ByteArray(outWidth * outHeight)

    for (outRow in 0 until outHeight) {
        val sourceRow = crop.top + outRow * downsampleFactor
        val rowStart = sourceRow * sourceRowStride + crop.left
        val outRowStart = outRow * outWidth
        if (downsampleFactor == 1) {
            for (col in 0 until outWidth) {
                out[outRowStart + col] = source.get(rowStart + col)
            }
        } else {
            for (outCol in 0 until outWidth) {
                out[outRowStart + outCol] = source.get(rowStart + outCol * downsampleFactor)
            }
        }
    }
    return Triple(outWidth, outHeight, out)
}

private fun ceilDiv(value: Int, divisor: Int): Int = (value + divisor - 1) / divisor

/**
 * Rotates a tightly packed grayscale [source] ([width] x [height], row-major, one byte
 * per pixel) clockwise by [rotationDegrees] (0/90/180/270 -- the same convention as
 * `com.sensescan.guidance.geometry.mapUprightBoxToRawBuffer`'s `rotationDegrees`: the
 * angle that turns the raw sensor buffer upright), returning the rotated bytes with
 * their own width/height (swapped for 90/270).
 *
 * [copyYPlaneCrop] deliberately crops the RAW, unrotated Y plane (see
 * `mapUprightBoxToRawBuffer`'s KDoc for why), but `PlanarYUVLuminanceSource
 * .isRotateSupported()` is false in ZXing 3.5.3 (checked directly against
 * `core-3.5.3.jar`), so ZXing's own TRY_HARDER 90-degree retry (`OneDReader`) never runs
 * for it -- a 1D code the user holds upright would appear vertical in the raw crop
 * whenever [rotationDegrees] is 90 or 270, and a row-scanning 1D reader would never find
 * it. This rotates the already-cropped bytes -- capped small by
 * [LiveZxingCrop.downsampleFactor]/`maxCropSide`, never the whole frame -- so
 * `decodeWithZxingLuminance` always sees the code the way the user actually holds it.
 */
fun rotateLuminance(source: ByteArray, width: Int, height: Int, rotationDegrees: Int): Triple<Int, Int, ByteArray> {
    require(width > 0 && height > 0) { "width and height must be positive, were ${width}x$height" }
    require(rotationDegrees == 0 || rotationDegrees == 90 || rotationDegrees == 180 || rotationDegrees == 270) {
        "rotationDegrees must be one of 0, 90, 180, 270, was $rotationDegrees"
    }

    if (rotationDegrees == 0) return Triple(width, height, source.copyOf(width * height))

    val newWidth = if (rotationDegrees == 180) width else height
    val newHeight = if (rotationDegrees == 180) height else width
    val out = ByteArray(newWidth * newHeight)

    for (y in 0 until newHeight) {
        for (x in 0 until newWidth) {
            val sourceIndex = when (rotationDegrees) {
                90 -> (height - 1 - x) * width + y
                180 -> (height - 1 - y) * width + (width - 1 - x)
                else -> x * width + (width - 1 - y) // 270
            }
            out[y * newWidth + x] = source[sourceIndex]
        }
    }
    return Triple(newWidth, newHeight, out)
}

/**
 * The full live-retry crop pipeline in one pure, testable step: maps [uprightBox] (in
 * the upright, ML-Kit-reported coordinate space) back into the raw sensor buffer with
 * [mapUprightBoxToRawBuffer], finds a quiet-zone crop with [computeLiveZxingCrop], copies
 * it out of [lumaBuffer] with [copyYPlaneCrop], and rotates it upright for a 1D reader
 * with [rotateLuminance] -- the same four calls `CodeScanner.attemptLiveZxing` used to
 * make inline, extracted here so the pairing between [mapUprightBoxToRawBuffer]'s
 * rotation convention and [rotateLuminance]'s own can be exercised by a JVM test instead
 * of living only in Android-coupled glue (see `ZxingReaderTest`'s rotated end-to-end
 * pipeline tests, covering all four supported rotations). Returns null exactly when
 * [computeLiveZxingCrop] finds nothing to crop -- the caller has nothing left to release
 * beyond its own scheduler bookkeeping.
 *
 */
fun prepareLiveZxingCrop(
    uprightBox: ImageRect,
    imageProxyWidth: Int,
    imageProxyHeight: Int,
    rotationDegrees: Int,
    lumaBuffer: ByteBuffer,
    lumaRowStride: Int,
): Triple<Int, Int, ByteArray>? {
    val rawBox = mapUprightBoxToRawBuffer(uprightBox, imageProxyWidth, imageProxyHeight, rotationDegrees)
    val crop = computeLiveZxingCrop(rawBox, planeWidth = imageProxyWidth, planeHeight = imageProxyHeight) ?: return null
    val (croppedWidth, croppedHeight, croppedLuminance) =
        copyYPlaneCrop(lumaBuffer, lumaRowStride, crop.rect, crop.downsampleFactor)
    return rotateLuminance(croppedLuminance, croppedWidth, croppedHeight, rotationDegrees)
}
