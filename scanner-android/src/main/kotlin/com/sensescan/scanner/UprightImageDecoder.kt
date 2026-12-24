package com.sensescan.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.IOException

/**
 * Decodes a picked image to a bitmap bounded to [maxSide] on its larger side and turned upright
 * from its EXIF orientation, so a huge photo never exhausts memory. Shared by [ImageCodeReader]
 * (its ZXing retry) and the package-text screen. Throws what the content resolver or the
 * bitmap decoder throw; callers guard it.
 */
class UprightImageDecoder(private val context: Context) {

    /** The upright, bounded bitmap, or null when [uri] cannot be opened or is not an image. */
    fun decode(uri: Uri, maxSide: Int = DEFAULT_MAX_SIDE): Bitmap? {
        val (width, height) = bounds(uri) ?: return null
        val sampleSize = sampleSizeFor(width, height, maxSide)
        val decoded = decodeBitmap(uri, sampleSize) ?: return null
        return rotateUpright(decoded, exifRotationDegrees(uri))
    }

    /** Smallest power-of-two `inSampleSize` that keeps the larger side at most [maxSide]. */
    private fun sampleSizeFor(width: Int, height: Int, maxSide: Int): Int {
        var sampleSize = 1
        val largerSide = maxOf(width, height)
        while (largerSide / sampleSize > maxSide) {
            sampleSize *= 2
        }
        return sampleSize
    }

    /** The pixel size of [uri] without decoding it, or null. */
    fun bounds(uri: Uri): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // With inJustDecodeBounds, decodeStream always returns null by design; the size
        // arrives in options.outWidth/outHeight. Only a missing stream means failure here.
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use { BitmapFactory.decodeStream(it, null, options) }
        val width = options.outWidth
        val height = options.outHeight
        return if (width > 0 && height > 0) width to height else null
    }

    private fun decodeBitmap(uri: Uri, sampleSize: Int): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }

    private fun exifRotationDegrees(uri: Uri): Int =
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (error: IOException) {
            0
        }

    private fun rotateUpright(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    companion object {
        const val DEFAULT_MAX_SIDE = 2048
    }
}
