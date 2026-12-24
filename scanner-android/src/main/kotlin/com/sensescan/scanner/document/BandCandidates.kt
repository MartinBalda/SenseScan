package com.sensescan.scanner.document

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.PixelBox
import com.sensescan.scanner.decodeWithZxing

/** Reads the codes in a tight crop of a band (ML Kit in production), blocking; a fake in tests. */
fun interface CropReader {
    fun read(crop: Bitmap): List<DecodedBarcode>
}

/**
 * What the detail pass over PDF bands may add to the full-page result. T-I2b: ZXing's 1D
 * reading of text and graphics invented a UPC-E and a Codabar "33" on a real invoice, and
 * a thin ITF came out with a wrong last digit, so only the formats the invoices really
 * carry (and only lengths a real payment or invoice code has) get through, and each one
 * still has to be confirmed by [BandCandidateConfirmer]. Full-page results are never filtered.
 */
internal object BandPassPolicy {
    /** Minimum value length per allowed ML Kit format; ITF must also be even (it encodes digit pairs). */
    private val minimumLength = mapOf(
        Barcode.FORMAT_ITF to 14,
        Barcode.FORMAT_CODE_128 to 8,
        Barcode.FORMAT_CODE_39 to 8,
    )

    private val linearFormats = setOf(
        Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
        Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_93, Barcode.FORMAT_ITF, Barcode.FORMAT_CODABAR,
    )

    fun isLinear(format: Int) = format in linearFormats

    fun allows(code: DecodedBarcode): Boolean {
        val minimum = minimumLength[code.format] ?: return false
        val length = code.rawValue.length
        return length >= minimum && (code.format != Barcode.FORMAT_ITF || length % 2 == 0)
    }
}

/** The crop of a band to re-read: a rectangle of the band and the size to scale it to. */
internal data class CropPlan(val left: Int, val top: Int, val width: Int, val height: Int, val scaledWidth: Int, val scaledHeight: Int)

/**
 * The region around a candidate's [box] in a [bandWidth]x[bandHeight] band: widened across
 * the bars by the bar height (at least [MIN_MARGIN]) and along them by a tenth of the length
 * (at least [MIN_MARGIN]) on each side, clamped to the band. It is scaled so its long side
 * is [TARGET_SIDE] (when smaller than [MIN_SIDE]), left alone (up to [MAX_SIDE]) or shrunk
 * to [MAX_SIDE].
 */
internal fun planCrop(box: PixelBox, vertical: Boolean, bandWidth: Int, bandHeight: Int): CropPlan {
    val boxWidth = box.right - box.left + 1
    val boxHeight = box.bottom - box.top + 1
    val barHeight = if (vertical) boxWidth else boxHeight
    val length = if (vertical) boxHeight else boxWidth
    val across = maxOf(barHeight, MIN_MARGIN)
    val along = maxOf(length / 10, MIN_MARGIN)
    val marginX = if (vertical) across else along
    val marginY = if (vertical) along else across
    val left = (box.left - marginX).coerceAtLeast(0)
    val top = (box.top - marginY).coerceAtLeast(0)
    val right = (box.right + marginX).coerceAtMost(bandWidth - 1)
    val bottom = (box.bottom + marginY).coerceAtMost(bandHeight - 1)
    val width = right - left + 1
    val height = bottom - top + 1
    val longSide = maxOf(width, height)
    val scale = when {
        longSide < MIN_SIDE -> TARGET_SIDE.toDouble() / longSide
        longSide > MAX_SIDE -> MAX_SIDE.toDouble() / longSide
        else -> 1.0
    }
    return CropPlan(left, top, width, height, maxOf(1, (width * scale).toInt()), maxOf(1, (height * scale).toInt()))
}

/** Which decoder nominated a band code. */
internal enum class Nominator { Zxing, MlKit }

/** A 1D code one decoder read on a band, with its [box] there and whether it runs [vertical]ly. */
internal class BandNomination(val code: DecodedBarcode, val box: PixelBox, val vertical: Boolean, val by: Nominator)

/**
 * One place on a band to confirm: its [format], [box] (the union of what nominated it), and the
 * band reads that nominated it, at most one per decoder (each decoder's first read of the place).
 */
internal class BandRegion(val format: Int, val box: PixelBox, val vertical: Boolean, val bandReads: List<DecodedBarcode>)

/**
 * Turns the codes both decoders found on a band into the places to confirm. Two nominations of
 * the same format whose boxes overlap substantially (the overlap is at least half of the smaller
 * box) are the same code seen twice, so they share one region and one render. The first
 * nomination of a region sets its direction, so put the more precise decoder first.
 */
internal fun mergeNominations(nominations: List<BandNomination>): List<BandRegion> {
    class Group(val format: Int, var box: PixelBox, val vertical: Boolean, val reads: LinkedHashMap<Nominator, DecodedBarcode>)

    val groups = mutableListOf<Group>()
    for (nomination in nominations) {
        val format = nomination.code.format
        val group = groups.firstOrNull { it.format == format && overlapsSubstantially(it.box, nomination.box) }
        if (group == null) {
            groups += Group(format, nomination.box, nomination.vertical, linkedMapOf(nomination.by to nomination.code))
        } else {
            group.box = union(group.box, nomination.box)
            group.reads.putIfAbsent(nomination.by, nomination.code)
        }
    }
    return groups.map { BandRegion(it.format, it.box, it.vertical, it.reads.values.toList()) }
}

private fun area(box: PixelBox) = (box.right - box.left + 1).toLong() * (box.bottom - box.top + 1)

private fun overlapsSubstantially(a: PixelBox, b: PixelBox): Boolean {
    val width = minOf(a.right, b.right) - maxOf(a.left, b.left) + 1
    val height = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top) + 1
    if (width <= 0 || height <= 0) return false
    return width.toLong() * height * 2 >= minOf(area(a), area(b))
}

private fun union(a: PixelBox, b: PixelBox) =
    PixelBox(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))

/**
 * The value to trust for one place, given every independent read of it ([reads]: one per decoder
 * per look -- ML Kit and ZXing on the band, ML Kit and ZXing on the crop rendered from the PDF).
 * Only reads of [format] count. ITF has no mandatory check digit, so a wrong digit cannot be seen
 * in the value, and both decoders were seen to misread one on a phone (ML Kit on a high-resolution
 * crop, ZXing on a band). One read is therefore never enough, and neither is a tie. The winner is
 * the value with at least two reads and strictly more than any other value; its first read is
 * returned. Otherwise nothing: a lost code is better than a wrong payment number.
 */
internal fun voteOnReads(format: Int, reads: List<DecodedBarcode>): DecodedBarcode? {
    val byValue = reads.filter { it.format == format }.groupBy { it.rawValue }.values.sortedByDescending { it.size }
    val best = byValue.firstOrNull() ?: return null
    val runnerUp = byValue.getOrNull(1)?.size ?: 0
    return best.first().takeIf { best.size >= MIN_VOTES && best.size > runnerUp }
}

/** Where to render the crop of a [CropPlan] from the PDF, and at what scale. */
internal class RegionPlan(val rect: PageRect, val scale: Float)

/**
 * The page region behind [plan] (a rectangle of a band that starts [BandPlacement.top] px down
 * its page, drawn at [BandPlacement.scale] px per point), and the scale to render it at: at
 * least [MIN_REGION_SCALE] px per point, or more so its long side is about [TARGET_SIDE] px,
 * but never so much that a side passes [MAX_SIDE].
 */
internal fun planRegion(plan: CropPlan, placement: BandPlacement): RegionPlan {
    val s = placement.scale
    val rect = PageRect(
        left = plan.left / s,
        top = (plan.top + placement.top) / s,
        right = (plan.left + plan.width) / s,
        bottom = (plan.top + plan.height + placement.top) / s,
    )
    val longSide = maxOf(rect.width, rect.height).coerceAtLeast(1f)
    val scale = minOf(MAX_SIDE / longSide, maxOf(MIN_REGION_SCALE, TARGET_SIDE / longSide))
    return RegionPlan(rect, scale)
}

/**
 * Confirms a [BandRegion] by [voteOnReads] over its band reads and the reads of a crop of the
 * same place: [cropReader] (ML Kit) and ZXing. The crop is rendered from the PDF itself at a
 * higher resolution when the band knows its page (upscaling band pixels adds no detail, and a
 * thin code can lose a bar there); if that cannot be rendered, it is cut from the band and
 * upscaled; if that fails too, the band reads vote alone. An accepted value must still pass
 * [BandPassPolicy]. The crop bitmap is recycled right away.
 */
internal class BandCandidateConfirmer(private val cropReader: CropReader) {

    fun confirm(band: Bitmap, region: BandRegion, source: DetailBand? = null): DecodedBarcode? {
        val plan = planCrop(region.box, region.vertical, band.width, band.height)
        val rendered = renderedCrop(plan, source)
        if (rendered != null && source != null) {
            return confirmOnRendered(rendered, region.format, plan, source)
        }
        val crop = bandCrop(band, plan)
        val cropReads = if (crop == null) {
            emptyList()
        } else {
            try {
                readCrop(crop) ?: return null
            } finally {
                crop.recycle()
            }
        }
        return voteOnReads(region.format, region.bandReads + cropReads)?.takeIf { BandPassPolicy.allows(it) }
    }

    /**
     * When the region could be rendered from the PDF, only those high-resolution reads
     * decide; the band reads (at about 3.4 px per point) only nominated the region. On the G9,
     * ML Kit misread a rotated ITF's last digit on the band and read it right on the rendered
     * region at every scale tried, while ZXing never read it. So [cropReader] reads the region
     * at its own scale and again at [SECOND_SCALE_FACTOR] of it, and ZXing reads it once: the
     * value is kept only when at least [MIN_VOTES] of these reads exist and all of them agree.
     */
    private fun confirmOnRendered(first: Bitmap, format: Int, plan: CropPlan, source: DetailBand): DecodedBarcode? {
        val reads = mutableListOf<DecodedBarcode>()
        try {
            reads += readCrop(first) ?: return null
        } finally {
            first.recycle()
        }
        val region = planRegion(plan, source.placement)
        val second = try {
            source.regions.render(region.rect, region.scale * SECOND_SCALE_FACTOR)
        } catch (error: RuntimeException) {
            null
        } catch (error: OutOfMemoryError) {
            null
        }
        if (second != null) {
            try {
                reads += try {
                    cropReader.read(second).distinctBy { it.format to it.rawValue }
                } catch (error: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return null
                } catch (error: RuntimeException) {
                    emptyList()
                }
            } finally {
                second.recycle()
            }
        }
        val sameFormat = reads.filter { it.format == format }
        if (sameFormat.size < MIN_VOTES || sameFormat.distinctBy { it.rawValue }.size != 1) return null
        return sameFormat.first().takeIf { BandPassPolicy.allows(it) }
    }

    /** What [cropReader] and ZXing read on [crop], each decoder voting once per value; null when the thread was interrupted. */
    private fun readCrop(crop: Bitmap): List<DecodedBarcode>? {
        val mlKitReads = try {
            cropReader.read(crop)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            return null
        } catch (error: RuntimeException) {
            emptyList()
        }
        val zxingReads = try {
            val pixels = IntArray(crop.width * crop.height)
            crop.getPixels(pixels, 0, crop.width, 0, 0, crop.width, crop.height)
            decodeWithZxing(crop.width, crop.height, pixels)
        } catch (error: RuntimeException) {
            emptyList()
        } catch (error: OutOfMemoryError) {
            emptyList()
        }
        return mlKitReads.distinctBy { it.format to it.rawValue } + zxingReads.distinctBy { it.format to it.rawValue }
    }

    private fun renderedCrop(plan: CropPlan, source: DetailBand?): Bitmap? {
        if (source == null) return null
        val region = planRegion(plan, source.placement)
        return try {
            source.regions.render(region.rect, region.scale)
        } catch (error: RuntimeException) {
            null
        } catch (error: OutOfMemoryError) {
            null
        }
    }

    private fun bandCrop(band: Bitmap, plan: CropPlan): Bitmap? =
        try {
            val region = Bitmap.createBitmap(band, plan.left, plan.top, plan.width, plan.height)
            if (plan.scaledWidth == plan.width && plan.scaledHeight == plan.height) {
                region
            } else {
                Bitmap.createScaledBitmap(region, plan.scaledWidth, plan.scaledHeight, true).also { if (it !== region) region.recycle() }
            }
        } catch (error: RuntimeException) {
            null
        } catch (error: OutOfMemoryError) {
            null
        }
}

private const val MIN_VOTES = 2
private const val SECOND_SCALE_FACTOR = 0.6f
private const val MIN_MARGIN = 20
private const val MIN_SIDE = 1000
private const val TARGET_SIDE = 1400
private const val MAX_SIDE = 2048
private const val MIN_REGION_SCALE = 4f
