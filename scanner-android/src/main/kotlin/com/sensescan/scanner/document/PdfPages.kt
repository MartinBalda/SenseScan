package com.sensescan.scanner.document

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.IOException

/**
 * The pages of one open PDF. Behind an interface because `PdfRenderer` needs a real
 * device (Robolectric cannot render), so [DocumentReader]'s orchestration is tested
 * against a fake and only [AndroidPdfPages] touches the platform.
 */
interface PdfPages : AutoCloseable {
    val pageCount: Int

    /** Page [index] (0-based) rendered for barcode reading: white background, ARGB_8888. The caller recycles it. */
    fun render(index: Int): Bitmap

    /**
     * The detail pass: page [index] again, at a higher scale, as horizontal bands (see
     * [pdfBandPlan]), each handed to [onBand] in top-to-bottom order with the [RegionRenderer]
     * of the page being read. The page is open for the whole pass and `PdfRenderer` allows one
     * open page at a time, so regions are drawn through that renderer, only during [onBand],
     * and never by opening the page again. The caller recycles each band and each region.
     * Stops early when [isCancelled] turns true. Nothing by default.
     */
    fun renderBands(index: Int, isCancelled: () -> Boolean, onBand: (Bitmap, BandPlacement, RegionRenderer) -> Unit) = Unit

    override fun close()
}

/** Opens a PDF, or throws [DocumentFailureException] with [DocumentFailure.PasswordProtected] / [DocumentFailure.Unreadable]. */
fun interface PdfOpener {
    fun open(source: DocumentSource): PdfPages
}

/** The scale that makes a [pageWidth] x [pageHeight] page's longer side [targetSide] pixels; 1 for an empty page. */
fun pdfRenderScale(pageWidth: Int, pageHeight: Int, targetSide: Int): Float {
    val longest = maxOf(pageWidth, pageHeight)
    return if (longest <= 0) 1f else targetSide.toFloat() / longest
}

/** A rectangle of a page in PDF points (origin top-left, y down). */
data class PageRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** Where a band lies on its page: band pixel (x, y) is page point (x / [scale], (y + [top]) / [scale]). */
data class BandPlacement(val scale: Float, val top: Int)

/**
 * Renders a region of the page a detail band came from: [rect] (PDF points) drawn at [scale]
 * pixels per point onto white, sized per [regionBitmapSize]; null when it cannot. Valid only
 * while the band is being handled (the page is open then). The caller recycles the bitmap.
 */
fun interface RegionRenderer {
    fun render(rect: PageRect, scale: Float): Bitmap?
}

/** The bitmap size that holds [rect] at [scale]: rounded up, each side within 1..[DocumentLimits.MAX_SIDE]. */
fun regionBitmapSize(rect: PageRect, scale: Float): Pair<Int, Int> =
    Math.ceil((rect.width * scale).toDouble()).toInt().coerceIn(1, DocumentLimits.MAX_SIDE) to
        Math.ceil((rect.height * scale).toDouble()).toInt().coerceIn(1, DocumentLimits.MAX_SIDE)

/** One band of a page: [top] and [height] in pixels of the scaled page. */
data class PdfBand(val top: Int, val height: Int)

/** How to render a page for the detail pass: scaled by [scale] to [width] px wide, in [bands]. */
data class PdfBandPlan(val scale: Float, val width: Int, val bands: List<PdfBand>) {
    companion object {
        const val DETAIL_WIDTH = 2048
    }
}

/**
 * The detail pass for a [pageWidth] x [pageHeight] page (PDF points): scaled so the width is
 * [PdfBandPlan.DETAIL_WIDTH] px (never above [DocumentLimits.MAX_SIDE]), cut into bands
 * [BAND_HEIGHT] px tall that start every [BAND_STEP] px, so neighbours share half a band and a
 * code up to [BAND_STEP] px long lies whole inside one; the last band is moved up to end at the
 * page bottom. A page that would need more than [MAX_BAND_PAGE_HEIGHT] px has no bands, nor an empty one.
 */
fun pdfBandPlan(pageWidth: Int, pageHeight: Int): PdfBandPlan {
    if (pageWidth <= 0 || pageHeight <= 0) return PdfBandPlan(1f, 0, emptyList())
    val width = PdfBandPlan.DETAIL_WIDTH
    val scale = width.toFloat() / pageWidth
    val pageHeightPx = Math.round(pageHeight * scale)
    if (pageHeightPx <= 0 || pageHeightPx > MAX_BAND_PAGE_HEIGHT) return PdfBandPlan(scale, width, emptyList())
    if (pageHeightPx <= BAND_HEIGHT) return PdfBandPlan(scale, width, listOf(PdfBand(0, pageHeightPx)))
    val tops = generateSequence(0) { it + BAND_STEP }.takeWhile { it + BAND_HEIGHT < pageHeightPx }.toList() + (pageHeightPx - BAND_HEIGHT)
    return PdfBandPlan(scale, width, tops.map { PdfBand(it, BAND_HEIGHT) })
}

private const val BAND_HEIGHT = 1024
private const val BAND_STEP = 512
private const val MAX_BAND_PAGE_HEIGHT = 8192

/** [PdfPages] over the platform `PdfRenderer`; it owns the descriptor and closes it. */
internal class AndroidPdfPages(
    private val renderer: PdfRenderer,
    private val descriptor: ParcelFileDescriptor,
    private val targetSide: Int,
) : PdfPages {

    override val pageCount: Int = renderer.pageCount

    override fun render(index: Int): Bitmap {
        val page = renderer.openPage(index)
        try {
            val scale = pdfRenderScale(page.width, page.height, targetSide)
            val width = (page.width * scale).toInt().coerceAtLeast(1)
            val height = (page.height * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            // PdfRenderer leaves untouched pixels transparent, which a barcode reader sees as black.
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        } finally {
            page.close()
        }
    }

    override fun renderBands(index: Int, isCancelled: () -> Boolean, onBand: (Bitmap, BandPlacement, RegionRenderer) -> Unit) {
        val page = renderer.openPage(index)
        try {
            val plan = pdfBandPlan(page.width, page.height)
            val regions = RegionRenderer { rect, scale -> renderRegion(page, rect, scale) }
            for (band in plan.bands) {
                if (isCancelled()) return
                val bitmap = Bitmap.createBitmap(plan.width, band.height, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    val transform = Matrix().apply {
                        setScale(plan.scale, plan.scale)
                        postTranslate(0f, -band.top.toFloat())
                    }
                    page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    onBand(bitmap, BandPlacement(plan.scale, band.top), regions)
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            page.close()
        }
    }

    /** [rect] of the already open [page]; PdfRenderer allows no second open page, so it is never opened here. */
    private fun renderRegion(page: PdfRenderer.Page, rect: PageRect, scale: Float): Bitmap {
        val (width, height) = regionBitmapSize(rect, scale)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            val transform = Matrix().apply {
                setScale(scale, scale)
                postTranslate(-rect.left * scale, -rect.top * scale)
            }
            page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        } catch (error: RuntimeException) {
            bitmap.recycle()
            throw error
        }
    }

    override fun close() {
        try {
            renderer.close()
        } finally {
            try {
                descriptor.close()
            } catch (ignored: IOException) {
                // Already closed by the renderer.
            }
        }
    }
}

/** The shipped [PdfOpener]: a password-protected file raises `SecurityException` in `PdfRenderer`'s constructor. */
internal class AndroidPdfOpener(private val targetSide: Int = DocumentLimits.PDF_RENDER_SIDE) : PdfOpener {

    override fun open(source: DocumentSource): PdfPages {
        val descriptor = try {
            source.openFileDescriptor()
        } catch (error: Exception) {
            null
        } ?: throw DocumentFailureException(DocumentFailure.Unreadable)

        return try {
            AndroidPdfPages(PdfRenderer(descriptor), descriptor, targetSide)
        } catch (error: SecurityException) {
            descriptor.closeQuietly()
            throw DocumentFailureException(DocumentFailure.PasswordProtected)
        } catch (error: IOException) {
            descriptor.closeQuietly()
            throw DocumentFailureException(DocumentFailure.Unreadable)
        } catch (error: RuntimeException) {
            descriptor.closeQuietly()
            throw DocumentFailureException(DocumentFailure.Unreadable)
        }
    }

    private fun ParcelFileDescriptor.closeQuietly() {
        try {
            close()
        } catch (ignored: IOException) {
            // Nothing left to release.
        }
    }
}

