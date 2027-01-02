package com.sensescan.sample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.ContextCompat
import java.io.File
import kotlin.math.pow

/**
 * Renderer for the Google Play store graphics, built from the app's own launcher icon.
 *
 * The feature graphic is shared by every listing language, so its tagline is in English.
 * Play lets a listing upload a localised graphic per language if a different one is wanted later.
 */
object StoreGraphics {
    private const val ICON_SIZE = 512
    private const val FEATURE_WIDTH = 1024
    private const val FEATURE_HEIGHT = 500
    private const val TITLE = "SenseScan"
    private const val TAGLINE = "Accessible code scanner"

    // An adaptive icon is a 108dp canvas of which the central 72dp are visible through the launcher mask.
    private const val CANVAS_DP = 108f
    private const val VISIBLE_DP = 72f

    private fun adaptiveIcon(context: Context): AdaptiveIconDrawable =
        ContextCompat.getDrawable(context, R.mipmap.ic_launcher) as AdaptiveIconDrawable

    fun backgroundColor(context: Context): Int = ContextCompat.getColor(context, R.color.ic_launcher_background)

    /** The visible 72dp of the real adaptive icon, full bleed with square corners; Play applies its own mask. */
    private fun drawIcon(context: Context, canvas: Canvas, size: Int) {
        val icon = adaptiveIcon(context)
        val canvasPx = size * CANVAS_DP / VISIBLE_DP
        val offset = -((canvasPx - size) / 2f).toInt()
        val end = offset + canvasPx.toInt()
        icon.background.setBounds(offset, offset, end, end)
        icon.foreground.setBounds(offset, offset, end, end)
        icon.background.draw(canvas)
        icon.foreground.draw(canvas)
    }

    fun icon(context: Context): Bitmap {
        val bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        drawIcon(context, Canvas(bitmap), ICON_SIZE)
        return bitmap
    }

    fun featureGraphic(context: Context): Bitmap {
        val bitmap = Bitmap.createBitmap(FEATURE_WIDTH, FEATURE_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(backgroundColor(context))

        val iconSize = 360
        val iconLeft = 90
        val iconTop = (FEATURE_HEIGHT - iconSize) / 2
        val tile = Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888)
        drawIcon(context, Canvas(tile), iconSize)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(iconLeft.toFloat(), iconTop.toFloat(), (iconLeft + iconSize).toFloat(), (iconTop + iconSize).toFloat()), 80f, 80f, Path.Direction.CW) })
        canvas.drawBitmap(tile, iconLeft.toFloat(), iconTop.toFloat(), null)
        canvas.restore()

        val textLeft = 490f
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 92f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tagline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.DEFAULT
        }
        canvas.drawText(TITLE, textLeft, 255f, title)
        canvas.drawText(TAGLINE, textLeft, 325f, tagline)
        return bitmap
    }

    /** WCAG relative-luminance contrast ratio of two opaque colours. */
    fun contrast(a: Int, b: Int): Double {
        val (hi, lo) = luminance(a).let { la -> luminance(b).let { lb -> maxOf(la, lb) to minOf(la, lb) } }
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun channel(v: Int): Double = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color)) + 0.0722 * channel(Color.blue(color))
    }

    fun writePng(bitmap: Bitmap, file: File) {
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "PNG encoding failed" } }
    }
}
