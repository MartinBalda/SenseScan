package com.sensescan.guidance.geometry

import kotlin.math.roundToInt

/**
 * A rectangle in analysis-image pixel space, as reported by a barcode detector.
 *
 * Edges may fall outside the image when a code is only partially visible.
 */
data class ImageRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/**
 * A rectangle in the upright, user-facing frame, expressed as fractions of the frame.
 *
 * The origin is the top-left corner as the user holds the device. Values are normally
 * within `0f..1f`, but deliberately are not clamped: a code running past the edge of
 * the frame keeps its out-of-range edge, because that overhang is exactly what
 * guidance needs to report.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

private val SUPPORTED_ROTATIONS = intArrayOf(0, 90, 180, 270)

/**
 * Maps a detector's bounding box into the upright frame the user perceives.
 *
 * Detectors report boxes in the analysis image's own coordinate space, which is
 * rotated relative to the device the user is holding. [rotationDegrees] is the
 * clockwise rotation that makes the image upright, as supplied by the camera stack.
 * [mirrored] applies the horizontal flip that front-facing cameras introduce, and is
 * applied after rotation so that it reflects what the user actually faces.
 *
 * An unsupported rotation or a non-positive image dimension is rejected rather than
 * approximated. Guessing here would yield confident but wrong guidance, which is more
 * harmful than refusing to guide at all.
 */
fun normalizeDetection(
    box: ImageRect,
    imageWidth: Int,
    imageHeight: Int,
    rotationDegrees: Int,
    mirrored: Boolean = false,
): NormalizedRect {
    require(imageWidth > 0) { "imageWidth must be positive, was $imageWidth" }
    require(imageHeight > 0) { "imageHeight must be positive, was $imageHeight" }
    require(rotationDegrees in SUPPORTED_ROTATIONS) {
        "rotationDegrees must be one of ${SUPPORTED_ROTATIONS.joinToString()}, was $rotationDegrees"
    }

    // Rotating moves each corner independently, so the corner that was on the left may
    // end up on the right. Transform both corners, then recover the edges by extent.
    val (firstX, firstY) = rotate(
        nx = box.left.toFloat() / imageWidth,
        ny = box.top.toFloat() / imageHeight,
        degrees = rotationDegrees,
    )
    val (secondX, secondY) = rotate(
        nx = box.right.toFloat() / imageWidth,
        ny = box.bottom.toFloat() / imageHeight,
        degrees = rotationDegrees,
    )

    val left = minOf(firstX, secondX)
    val right = maxOf(firstX, secondX)
    val top = minOf(firstY, secondY)
    val bottom = maxOf(firstY, secondY)

    return if (mirrored) {
        NormalizedRect(left = 1f - right, top = top, right = 1f - left, bottom = bottom)
    } else {
        NormalizedRect(left = left, top = top, right = right, bottom = bottom)
    }
}

/**
 * Rotates a normalised point clockwise by [degrees] about the centre of the frame,
 * re-expressed against the rotated frame's own edges.
 *
 * `internal`, not `private`: [mapUprightBoxToRawBuffer] reuses it to undo this same
 * rotation (see its KDoc), and the module's tests build their own independent forward
 * expectation on top of it too.
 */
internal fun rotate(nx: Float, ny: Float, degrees: Int): Pair<Float, Float> = when (degrees) {
    0 -> nx to ny
    90 -> (1f - ny) to nx
    180 -> (1f - nx) to (1f - ny)
    270 -> ny to (1f - nx)
    else -> throw IllegalArgumentException("unsupported rotation $degrees")
}

/**
 * Maps an ML Kit barcode bounding box into the guidance core's upright, user-facing
 * [NormalizedRect] frame.
 *
 * This is the one place in the module that decides how [box] relates to rotation, and
 * it exists as its own function precisely because getting it wrong inverts left/right
 * guidance for a user who cannot see the camera preview to notice (acceptance
 * criterion 2).
 *
 * The reasoning: the scanner module always calls `InputImage.fromMediaImage(mediaImage,
 * imageProxy.imageInfo.rotationDegrees)` to build ML Kit's input, handing it the
 * rotation up front. Google's own `vision-quickstart` sample
 * (`CameraXLivePreviewActivity.kt`) does the same, and in its analyzer it swaps width
 * and height for a 90 or 270 degree rotation before doing anything else with the
 * detector's output, and applies **no further rotation** to the boxes it gets back.
 * The only reason to pre-swap the dimensions before using a box, rather than rotate the
 * box itself afterwards, is that the box is already expressed in the *upright* image's
 * coordinate system -- ML Kit rotates internally using the rotation it was given, and
 * hands back boxes in the coordinate space of the already-rotated image, not the raw
 * sensor buffer.
 *
 * So [box] here is upright already, and this function calls [normalizeDetection] with
 * `rotationDegrees = 0` -- rotating it again would double-apply the rotation and, for
 * the 90/270 cases, swap which side is which. What still needs rotation-awareness is
 * the *frame dimensions*: [normalizeDetection] needs the upright frame's width and
 * height, which are swapped relative to the raw analysis buffer's [imageProxyWidth]
 * and [imageProxyHeight] whenever [rotationDegrees] is 90 or 270, exactly as in the
 * Google sample.
 *
 * Only the back camera is supported here, so [mirrored] is always `false`; a front
 * camera would need the horizontal flip [normalizeDetection] supports, which is out of
 * scope for this project.
 */
fun mapUprightBarcodeBox(
    box: ImageRect,
    imageProxyWidth: Int,
    imageProxyHeight: Int,
    rotationDegrees: Int,
): NormalizedRect {
    val dimensionsSwapped = rotationDegrees == 90 || rotationDegrees == 270
    val uprightWidth = if (dimensionsSwapped) imageProxyHeight else imageProxyWidth
    val uprightHeight = if (dimensionsSwapped) imageProxyWidth else imageProxyHeight

    return normalizeDetection(
        box = box,
        imageWidth = uprightWidth,
        imageHeight = uprightHeight,
        rotationDegrees = 0,
        mirrored = false,
    )
}

/**
 * The inverse of what ML Kit does internally before handing back a barcode's box (see
 * [mapUprightBarcodeBox]'s KDoc): maps a box already expressed in the upright,
 * ML-Kit-reported pixel space back into the raw analysis buffer's own pixel space --
 * [imageProxyWidth] x [imageProxyHeight], the space an `ImageProxy`'s Y plane bytes are
 * actually laid out in.
 *
 * Live decoding needs this because CameraX/ML Kit only rotate *logically*: [rotationDegrees] is
 * handed to `InputImage.fromMediaImage` and the detector accounts for it internally,
 * but the Y plane a caller can still read off the `ImageProxy` is the sensor's own,
 * unrotated buffer. A live ZXing retry that cropped that buffer directly with the
 * upright box would read the wrong bytes whenever [rotationDegrees] is 90 or 270 --
 * exactly the cases where [mapUprightBarcodeBox] swaps the upright frame's width and
 * height relative to the raw buffer -- and would read the *right* bytes only by
 * coincidence at 0 and 180.
 *
 * Un-rotates the box's two corners with [rotate], using the inverse angle `(360 -
 * rotationDegrees) % 360` -- clockwise 90 undone is clockwise 270, clockwise 270 undone
 * is clockwise 90, and 0/180 are each their own inverse -- then reassembles an
 * axis-aligned rect from the new extents, mirroring how [normalizeDetection] builds the
 * forward one. A multiple-of-90-degree rotation always keeps an axis-aligned rectangle
 * axis-aligned, so this stays exact (see `MapUprightBoxToRawBufferTest`'s round-trip
 * checks against [normalizeDetection] as an independent forward oracle).
 */
fun mapUprightBoxToRawBuffer(
    box: ImageRect,
    imageProxyWidth: Int,
    imageProxyHeight: Int,
    rotationDegrees: Int,
): ImageRect {
    require(imageProxyWidth > 0) { "imageProxyWidth must be positive, was $imageProxyWidth" }
    require(imageProxyHeight > 0) { "imageProxyHeight must be positive, was $imageProxyHeight" }
    require(rotationDegrees in SUPPORTED_ROTATIONS) {
        "rotationDegrees must be one of ${SUPPORTED_ROTATIONS.joinToString()}, was $rotationDegrees"
    }

    val dimensionsSwapped = rotationDegrees == 90 || rotationDegrees == 270
    val uprightWidth = if (dimensionsSwapped) imageProxyHeight else imageProxyWidth
    val uprightHeight = if (dimensionsSwapped) imageProxyWidth else imageProxyHeight
    val inverseDegrees = (360 - rotationDegrees) % 360

    val (firstX, firstY) = rotate(box.left.toFloat() / uprightWidth, box.top.toFloat() / uprightHeight, inverseDegrees)
    val (secondX, secondY) = rotate(box.right.toFloat() / uprightWidth, box.bottom.toFloat() / uprightHeight, inverseDegrees)

    val leftN = minOf(firstX, secondX)
    val rightN = maxOf(firstX, secondX)
    val topN = minOf(firstY, secondY)
    val bottomN = maxOf(firstY, secondY)

    return ImageRect(
        left = (leftN * imageProxyWidth).roundToInt(),
        top = (topN * imageProxyHeight).roundToInt(),
        right = (rightN * imageProxyWidth).roundToInt(),
        bottom = (bottomN * imageProxyHeight).roundToInt(),
    )
}
