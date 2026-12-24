package com.sensescan.scanner.document

import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.LinearCodeFixtures
import com.sensescan.scanner.PixelBox
import com.sensescan.scanner.findLinearCodes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where a band candidate lies, the crop around it, and when a crop read confirms it. */
class BandCropPlanTest {

    @Test
    fun `a small upright code gets a margin of the bar height across and a tenth along, scaled to about 1400 px`() {
        val plan = planCrop(PixelBox(200, 300, 399, 419), vertical = false, bandWidth = 2048, bandHeight = 1024)

        assertEquals(200 - 20, plan.left)
        assertEquals(300 - 120, plan.top)
        assertEquals(200 + 40, plan.width)
        assertEquals(120 + 240, plan.height)
        assertEquals(1400, maxOf(plan.scaledWidth, plan.scaledHeight))
    }

    @Test
    fun `a turned code gets the bar height margin left and right`() {
        val plan = planCrop(PixelBox(500, 100, 619, 499), vertical = true, bandWidth = 2048, bandHeight = 1024)

        assertEquals(500 - 120, plan.left)
        assertEquals(100 - 40, plan.top)
        assertEquals(120 + 240, plan.width)
        assertEquals(400 + 80, plan.height)
    }

    @Test
    fun `the crop stays inside the band and never above 2048 px`() {
        val plan = planCrop(PixelBox(0, 0, 2047, 99), vertical = false, bandWidth = 2048, bandHeight = 1024)

        assertEquals(0, plan.left)
        assertEquals(0, plan.top)
        assertTrue(plan.left + plan.width <= 2048 && plan.top + plan.height <= 1024)
        assertTrue(maxOf(plan.scaledWidth, plan.scaledHeight) <= 2048)
    }

    @Test
    fun `an upright and a turned ITF are located by their box`() {
        val upright = LinearCodeFixtures.placed(LinearCodeFixtures.code(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14), 600, 400, 100, 150)
        val turned = LinearCodeFixtures.sideBySide(listOf(LinearCodeFixtures.code(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14))).rotated90()

        val a = findLinearCodes(upright.width, upright.height, upright.pixels).single()
        val b = findLinearCodes(turned.width, turned.height, turned.pixels).single()

        assertFalse(a.vertical)
        assertTrue(a.box.left <= 100 && a.box.right >= 100 + 40 && a.box.top <= 150 && a.box.bottom >= 150 + 119, "${a.box}")
        assertTrue(b.vertical)
        assertTrue(b.box.bottom - b.box.top > b.box.right - b.box.left, "${b.box}")
    }

    private val a = DecodedBarcode(LinearCodeFixtures.ITF_14, Barcode.FORMAT_ITF)
    private val b = DecodedBarcode(LinearCodeFixtures.ITF_14.dropLast(1) + "5", Barcode.FORMAT_ITF)
    private val c = DecodedBarcode(LinearCodeFixtures.ITF_14.dropLast(1) + "7", Barcode.FORMAT_ITF)
    private val qr = DecodedBarcode("https://example.com", Barcode.FORMAT_QR_CODE)

    // The vote: ITF has no check digit and both decoders misread a digit on a phone, so a value needs company.

    @Test
    fun `three reads of one value against one of another give the majority value`() {
        // The Claro case: ML Kit and ZXing on the band and ZXing on the rendered crop agree, ML Kit on the crop misreads.
        assertEquals(a, voteOnReads(Barcode.FORMAT_ITF, listOf(a, a, b, a)))
    }

    @Test
    fun `two reads of one value and none against win`() {
        assertEquals(a, voteOnReads(Barcode.FORMAT_ITF, listOf(a, a)))
    }

    @Test
    fun `one read of each of two values is a tie and gives nothing`() {
        assertNull(voteOnReads(Barcode.FORMAT_ITF, listOf(a, b)))
        assertNull(voteOnReads(Barcode.FORMAT_ITF, listOf(a, a, b, b)))
        assertNull(voteOnReads(Barcode.FORMAT_ITF, listOf(a, a, b, b, c)))
    }

    @Test
    fun `a value read once is never shown`() {
        assertNull(voteOnReads(Barcode.FORMAT_ITF, listOf(a)))
        assertNull(voteOnReads(Barcode.FORMAT_ITF, listOf(a, b, c)))
        assertNull(voteOnReads(Barcode.FORMAT_ITF, emptyList()))
    }

    @Test
    fun `only reads of the asked format count`() {
        assertEquals(a, voteOnReads(Barcode.FORMAT_ITF, listOf(a, qr, qr, a)))
        assertNull(voteOnReads(Barcode.FORMAT_ITF, listOf(a, qr, qr)))
        val sameValueOtherFormat = DecodedBarcode(a.rawValue, Barcode.FORMAT_CODE_128)
        assertNull(voteOnReads(Barcode.FORMAT_ITF, listOf(a, sameValueOtherFormat)))
    }

    @Test
    fun `a clear majority beats a smaller group`() {
        assertEquals(b, voteOnReads(Barcode.FORMAT_ITF, listOf(a, b, b, c, b)))
    }

    // Nominations from both decoders: the same code seen twice is one region.

    private fun nomination(code: DecodedBarcode, box: PixelBox, by: Nominator, vertical: Boolean = false) = BandNomination(code, box, vertical, by)

    @Test
    fun `overlapping nominations of one format from both decoders become one region with both reads`() {
        val regions = mergeNominations(
            listOf(
                nomination(a, PixelBox(100, 100, 500, 260), Nominator.Zxing),
                nomination(b, PixelBox(120, 110, 480, 250), Nominator.MlKit),
            ),
        )

        val region = regions.single()
        assertEquals(Barcode.FORMAT_ITF, region.format)
        assertEquals(listOf(a, b), region.bandReads)
        assertEquals(PixelBox(100, 100, 500, 260), region.box)
    }

    @Test
    fun `nominations that only touch, or have another format, stay apart`() {
        val apart = mergeNominations(
            listOf(
                nomination(a, PixelBox(100, 100, 500, 260), Nominator.Zxing),
                nomination(b, PixelBox(100, 600, 500, 760), Nominator.MlKit),
            ),
        )
        val otherFormat = mergeNominations(
            listOf(
                nomination(a, PixelBox(100, 100, 500, 260), Nominator.Zxing),
                nomination(DecodedBarcode("ABCDEFGH", Barcode.FORMAT_CODE_39), PixelBox(100, 100, 500, 260), Nominator.MlKit),
            ),
        )

        assertEquals(2, apart.size)
        assertEquals(2, otherFormat.size)
    }

    @Test
    fun `one decoder seeing a place twice casts one band vote there`() {
        val region = mergeNominations(
            listOf(
                nomination(a, PixelBox(100, 100, 500, 260), Nominator.MlKit),
                nomination(b, PixelBox(110, 110, 490, 250), Nominator.MlKit),
            ),
        ).single()

        assertEquals(listOf(a), region.bandReads)
    }

    @Test
    fun `a band crop maps to page points and is rendered at 4x or more, never above 2048 px`() {
        // Band 512 px down the page, 3.5 px per point; crop 300 px wide at x = 700, 200 px tall at y = 100.
        val plan = CropPlan(left = 700, top = 100, width = 300, height = 200, scaledWidth = 1400, scaledHeight = 933)

        val region = planRegion(plan, BandPlacement(scale = 3.5f, top = 512))

        assertEquals(200f, region.rect.left, 0.01f)
        assertEquals((512 + 100) / 3.5f, region.rect.top, 0.01f)
        assertEquals(1000 / 3.5f, region.rect.right, 0.01f)
        assertEquals((512 + 300) / 3.5f, region.rect.bottom, 0.01f)
        assertTrue(region.scale >= 4f)
        val (w, h) = regionBitmapSize(region.rect, region.scale)
        assertTrue(maxOf(w, h) in 1400..2048, "$w x $h")
    }

    @Test
    fun `a large region is capped at 2048 px and a tiny one still gets at least 4x`() {
        val large = planRegion(CropPlan(0, 0, 2048, 1024, 2048, 1024), BandPlacement(3.44f, 0))
        val (lw, lh) = regionBitmapSize(large.rect, large.scale)
        assertTrue(maxOf(lw, lh) <= 2048, "$lw x $lh")

        val tiny = planRegion(CropPlan(100, 100, 40, 40, 1400, 1400), BandPlacement(3.44f, 0))
        assertTrue(tiny.scale >= 4f)
        val (tw, th) = regionBitmapSize(tiny.rect, tiny.scale)
        assertTrue(maxOf(tw, th) <= 2048, "$tw x $th")
    }
}
