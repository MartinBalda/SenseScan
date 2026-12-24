package com.sensescan.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.sensescan.scanner.UprightImageDecoder
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Decodes a small, upright bitmap of a chosen image for the image screen's thumbnail, off the
 * main thread, and hands it back on the main thread. The bitmap is bounded on its larger side
 * ([load]'s `maxSide`), so the full-resolution picture is never held for display: the low-RAM
 * devices this app supports cannot afford it. The result lives in memory only; nothing is
 * written to disk. Only the newest [load] is delivered; an older one, or one [cancel]led, is
 * dropped. A decode that fails (including running out of memory) delivers null.
 */
class ImageThumbnailLoader(
    private val decode: (Uri, Int) -> Bitmap?,
    private val background: Executor,
    private val post: (Runnable) -> Unit,
) {
    @Volatile
    private var generation = 0

    /** Decodes [uri] to at most [maxSide] pixels on its larger side, then calls [onLoaded] on the main thread. */
    fun load(uri: Uri, maxSide: Int, onLoaded: (Bitmap?) -> Unit) {
        val mine = ++generation
        background.execute {
            if (mine != generation) return@execute
            val bitmap = try {
                decode(uri, maxSide)
            } catch (error: Exception) {
                null
            } catch (error: OutOfMemoryError) {
                null
            }
            post(Runnable { if (mine == generation) onLoaded(bitmap) })
        }
    }

    /** Drops whatever is still in flight. */
    fun cancel() {
        generation++
    }

    /** [cancel]s and stops the worker thread when this loader owns one. */
    fun close() {
        cancel()
        (background as? ExecutorService)?.shutdownNow()
    }

    companion object {
        /** The loader the screen uses: one worker thread, the real decoder, results posted to the main looper. */
        fun create(context: Context): ImageThumbnailLoader {
            val decoder = UprightImageDecoder(context.applicationContext)
            val main = Handler(Looper.getMainLooper())
            return ImageThumbnailLoader(
                decode = { uri, maxSide -> decoder.decode(uri, maxSide) },
                background = Executors.newSingleThreadExecutor { task -> Thread(task, "image-thumbnail").apply { isDaemon = true } },
                post = { main.post(it) },
            )
        }
    }
}
