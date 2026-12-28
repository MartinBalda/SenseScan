package com.sensescan.ui

import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.widget.ImageView

/** The small preview of the chosen image, in memory only: what [loader] decodes, shown in [view]. */
internal class ImageThumbnail(private val view: ImageView, var loader: ImageThumbnailLoader) {

    /** Null until an image has loaded, and again when it is dropped. */
    private var bitmap: Bitmap? = null
    private var shown: Bitmap? = null

    /** [mayShow] is asked when the image has loaded: the screen may have moved on by then. */
    fun load(uri: Uri, mayShow: () -> Boolean) = loader.load(uri, maxSidePx()) { loaded ->
        bitmap = loaded
        render(mayShow())
    }

    /** Shows what has loaded if it [mayShow]; when it may not, its bitmap is released rather than kept hidden. */
    fun render(mayShow: Boolean) {
        if (!mayShow) return drop()
        val current = bitmap ?: return
        if (shown !== current) {
            view.setImageBitmap(current)
            shown = current
        }
        view.visibility = View.VISIBLE
    }

    /** A new read starts: the previous image's preview never stays. */
    fun clear() {
        loader.cancel()
        drop()
    }

    fun close() {
        loader.close()
        drop()
    }

    private fun drop() {
        bitmap = null
        shown = null
        view.setImageDrawable(null)
        view.visibility = View.GONE
    }

    /** The larger side, in pixels, it needs: the screen width covers a full-width, 160dp-tall box at any aspect ratio. */
    private fun maxSidePx(): Int {
        val metrics = view.resources.displayMetrics
        return maxOf(metrics.widthPixels, (HEIGHT_DP * metrics.density).toInt())
    }

    private companion object {
        /** The view's height in activity_image_scan.xml. */
        const val HEIGHT_DP = 160
    }
}
