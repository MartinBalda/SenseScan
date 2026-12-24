package com.sensescan.guidance.locate

import com.sensescan.guidance.geometry.NormalizedRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A DataMatrix sighting starts guidance only once it repeats: on the iPhone, every false
 * DataMatrix box on a barcode-only medicine box came in one frame alone.
 */
class RepeatedDataMatrixTest {
    private fun code(left: Float, top: Float, size: Float = 0.1f, kind: MatrixCodeKind = MatrixCodeKind.DATA_MATRIX) =
        LocatedMatrixCode(NormalizedRect(left, top, left + size, top + size), 18, kind)

    private val here = code(0.40f, 0.40f)
    private val nearby = code(0.42f, 0.41f)
    private val elsewhere = code(0.05f, 0.70f)

    @Test
    fun `holds back a DataMatrix seen in one frame alone`() {
        val repeat = RepeatedDataMatrix(window = 3)
        assertEquals(emptyList(), repeat.confirm(listOf(here)))
        assertEquals(emptyList(), repeat.confirm(emptyList()))
    }

    @Test
    fun `passes on a DataMatrix seen again in the next frame at the same place`() {
        val repeat = RepeatedDataMatrix(window = 3)
        repeat.confirm(listOf(here))
        assertEquals(listOf(nearby), repeat.confirm(listOf(nearby)))
    }

    @Test
    fun `passes on a DataMatrix seen again after one frame without it`() {
        val repeat = RepeatedDataMatrix(window = 3)
        repeat.confirm(listOf(here))
        repeat.confirm(emptyList())
        assertEquals(listOf(here), repeat.confirm(listOf(here)))
    }

    @Test
    fun `holds back a DataMatrix last seen longer ago than the window`() {
        val repeat = RepeatedDataMatrix(window = 3)
        repeat.confirm(listOf(here))
        repeat.confirm(emptyList())
        repeat.confirm(emptyList())
        assertEquals(emptyList(), repeat.confirm(listOf(here)))
    }

    @Test
    fun `holds back a DataMatrix whose earlier sighting was elsewhere in the frame`() {
        val repeat = RepeatedDataMatrix(window = 3)
        repeat.confirm(listOf(elsewhere))
        assertEquals(emptyList(), repeat.confirm(listOf(here)))
    }

    @Test
    fun `passes QR codes and PDF417 codes on at once in their order`() {
        val repeat = RepeatedDataMatrix(window = 3)
        val qr = code(0.1f, 0.1f, kind = MatrixCodeKind.QR_CODE)
        val pdf417 = code(0.6f, 0.6f, kind = MatrixCodeKind.PDF417)
        assertEquals(listOf(qr, pdf417), repeat.confirm(listOf(qr, here, pdf417)))
        assertEquals(listOf(qr, here, pdf417), repeat.confirm(listOf(qr, here, pdf417)))
    }

    @Test
    fun `rejects a window below two frames`() {
        assertFailsWith<IllegalArgumentException> { RepeatedDataMatrix(window = 1) }
    }
}
