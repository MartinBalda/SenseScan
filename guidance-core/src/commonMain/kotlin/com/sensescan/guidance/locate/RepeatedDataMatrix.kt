package com.sensescan.guidance.locate

import com.sensescan.guidance.geometry.NormalizedRect

/**
 * Passes a DataMatrix from [MatrixCodeLocator] on only once it repeats: when a DataMatrix overlapped
 * it in one of the [window] - 1 frames before. A code in
 * view is found frame after frame; on the iPhone, every false DataMatrix on a barcode-only medicine
 * box came in one frame alone and still started the guidance. QR codes and PDF417 codes, found
 * by their finder or start and stop patterns, pass at once. One instance follows one camera, frame
 * by frame; it is not thread-safe.
 */
class RepeatedDataMatrix(private val window: Int = 3) {
    init {
        require(window >= 2) { "window must be at least 2 frames, was $window" }
    }

    /** The DataMatrix boxes of the last [window] - 1 frames, oldest first. */
    private val recent = ArrayDeque<List<NormalizedRect>>()

    /** The codes of this frame that may guide, in their order. */
    fun confirm(codes: List<LocatedMatrixCode>): List<LocatedMatrixCode> {
        val kept = codes.filter { code ->
            code.kind != MatrixCodeKind.DATA_MATRIX || recent.any { frame -> frame.any { overlaps(it, code.box) } }
        }
        recent.addLast(codes.filter { it.kind == MatrixCodeKind.DATA_MATRIX }.map { it.box })
        if (recent.size > window - 1) recent.removeFirst()
        return kept
    }

    /** One box's centre lies in the other: the same code, moved a little between frames. */
    private fun overlaps(a: NormalizedRect, b: NormalizedRect) =
        contains(a, b.centerX, b.centerY) || contains(b, a.centerX, a.centerY)

    private fun contains(box: NormalizedRect, x: Float, y: Float) = x in box.left..box.right && y in box.top..box.bottom
}
