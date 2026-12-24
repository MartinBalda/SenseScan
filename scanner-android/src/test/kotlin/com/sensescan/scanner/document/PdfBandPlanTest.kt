package com.sensescan.scanner.document

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PdfBandPlanTest {

    private fun assertCovers(plan: PdfBandPlan, pageHeightPx: Int) {
        assertEquals(0, plan.bands.first().top)
        assertEquals(pageHeightPx, plan.bands.last().top + plan.bands.last().height)
        plan.bands.zipWithNext { a, b ->
            val overlap = a.top + a.height - b.top
            assertTrue(overlap >= a.height / 3, "overlap $overlap of ${a.height}")
        }
    }

    @Test
    fun `an A4 page is covered by overlapping bands whose width is the detail width`() {
        val plan = pdfBandPlan(595, 842)

        assertEquals(PdfBandPlan.DETAIL_WIDTH, plan.width)
        val heightPx = Math.round(842 * plan.scale)
        assertCovers(plan, heightPx)
        assertTrue(plan.bands.size > 1)
    }

    @Test
    fun `no band exceeds the maximum side`() {
        listOf(595 to 842, 842 to 595, 300 to 3000, 5000 to 100, 612 to 792).forEach { (w, h) ->
            pdfBandPlan(w, h).let { plan ->
                assertTrue(plan.width <= DocumentLimits.MAX_SIDE, "$w x $h")
                assertTrue(plan.bands.all { it.height in 1..DocumentLimits.MAX_SIDE }, "$w x $h")
            }
        }
    }

    @Test
    fun `a short page is a single band as tall as the page`() {
        val plan = pdfBandPlan(1000, 200)

        assertEquals(1, plan.bands.size)
        assertEquals(Math.round(200 * plan.scale), plan.bands.single().height)
    }

    @Test
    fun `an empty page has no bands`() {
        assertTrue(pdfBandPlan(0, 0).bands.isEmpty())
    }

    @Test
    fun `an absurdly tall page is not banded`() {
        assertTrue(pdfBandPlan(100, 100_000).bands.isEmpty())
    }
}
