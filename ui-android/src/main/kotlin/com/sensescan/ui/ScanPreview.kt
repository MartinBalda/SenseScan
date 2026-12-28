package com.sensescan.ui

import android.graphics.Bitmap
import android.view.View
import android.widget.ImageView
import androidx.camera.view.PreviewView

/**
 * The camera's picture on [ScanActivity]: [live] while it scans and, on a result, the last frame
 * in [frozen]. The live view's SurfaceView keeps a stale frame that redraws stretched when the
 * screen scrolls, so on a result it is hidden and the frozen one stands in for it (fixed scale, not
 * for accessibility).
 */
internal class ScanPreview(val live: PreviewView, private val frozen: ImageView) {

    /** Takes the frame to freeze. A test supplies a bitmap, since Robolectric draws no camera frame. */
    var captureFrame: () -> Bitmap? = { live.bitmap }

    private var showsResult = false
    private var heldFrame: Bitmap? = null

    /** What [live]'s accessibility importance was (the framework makes it YES from its description) before the result. */
    private var importanceBeforeResult = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO

    /**
     * The frame a result shows, asked for before the camera stops. With a result already on screen
     * (choosing from the several-codes list) the camera is off and the live view hidden, so the
     * frame frozen then is kept rather than captured again.
     */
    fun frameForResult(): Bitmap? = if (showsResult) heldFrame else runCatching { captureFrame() }.getOrNull()

    /**
     * The scan is over, so the picture must not be announced as the "Live camera preview". It is
     * marked not important for accessibility rather than relabelled: the decoded value, its details
     * and its actions follow right after it, so a label would only add a stop that tells a screen
     * reader user nothing they can use. With no [frame] (none captured, or a result restored after a
     * rotation: the bitmap is never saved) both views stay hidden, a judgement call: a blank gap is
     * better than a distorted picture.
     */
    fun freeze(frame: Bitmap?) {
        if (!showsResult) {
            importanceBeforeResult = live.importantForAccessibility
            showsResult = true
        }
        live.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        heldFrame = frame
        live.visibility = View.GONE
        if (frame != null) frozen.setImageBitmap(frame) else frozen.setImageDrawable(null)
        frozen.visibility = if (frame != null) View.VISIBLE else View.GONE
    }

    /** Scanning again: the live view returns, described as it was. */
    fun showLive() {
        showsResult = false
        live.importantForAccessibility = importanceBeforeResult
        heldFrame = null
        frozen.setImageDrawable(null)
        frozen.visibility = View.GONE
        live.visibility = View.VISIBLE
    }
}
