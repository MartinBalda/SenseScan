package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageReadsTest {

    @Test
    fun `an image with one read code yields that code`() {
        val reads = usableReads(listOf(RawRead("123", Barcode.FORMAT_EAN_13)))

        assertEquals(listOf(DecodedBarcode("123", Barcode.FORMAT_EAN_13)), reads)
    }

    @Test
    fun `codes seen but not read are left out`() {
        val reads = usableReads(
            listOf(
                RawRead("", Barcode.FORMAT_UNKNOWN),
                RawRead(null, Barcode.FORMAT_QR_CODE),
                RawRead("https://example.test", Barcode.FORMAT_QR_CODE),
            ),
        )

        assertEquals(listOf(DecodedBarcode("https://example.test", Barcode.FORMAT_QR_CODE)), reads)
    }

    @Test
    fun `the same code found twice is offered once`() {
        val reads = usableReads(
            listOf(
                RawRead("123", Barcode.FORMAT_EAN_13),
                RawRead("123", Barcode.FORMAT_EAN_13),
            ),
        )

        assertEquals(1, reads.size)
    }

    @Test
    fun `the same value in two formats is two different codes`() {
        val reads = usableReads(
            listOf(
                RawRead("123", Barcode.FORMAT_EAN_13),
                RawRead("123", Barcode.FORMAT_CODE_128),
            ),
        )

        assertEquals(2, reads.size)
    }

    @Test
    fun `reads keep the detector's order`() {
        val reads = usableReads(
            listOf(
                RawRead("B", Barcode.FORMAT_QR_CODE),
                RawRead("A", Barcode.FORMAT_QR_CODE),
            ),
        )

        assertEquals(listOf("B", "A"), reads.map { it.rawValue })
    }

    @Test
    fun `an image with nothing readable yields nothing`() {
        assertTrue(usableReads(listOf(RawRead("", Barcode.FORMAT_UNKNOWN))).isEmpty())
        assertTrue(usableReads(emptyList()).isEmpty())
    }

    @Test
    fun `a read's typed fields become its mapped content`() {
        val fields = BarcodeTypedFields(valueType = Barcode.TYPE_PHONE, phoneNumber = "+541122334455")
        val reads = usableReads(listOf(RawRead("tel:+541122334455", Barcode.FORMAT_QR_CODE, fields)))

        assertEquals(ScannedContent.Phone("+541122334455"), reads.single().content)
    }

    @Test
    fun `a UPC-E read is marked so its UPC-A can be told, an EAN-8 with the same digits is not`() {
        val product = BarcodeTypedFields(valueType = Barcode.TYPE_PRODUCT)

        val upcE = usableReads(listOf(RawRead("01234565", Barcode.FORMAT_UPC_E, product))).single().content
        val ean8 = usableReads(listOf(RawRead("01234565", Barcode.FORMAT_EAN_8, product))).single().content

        assertEquals(ScannedContent.ProductNumber("01234565", upcE = true), upcE)
        assertEquals(ScannedContent.ProductNumber("01234565"), ean8)
    }

    @Test
    fun `a located read keeps its box, and the box never changes which reads are repeats`() {
        val box = PixelBox(10, 20, 110, 80)

        val located = usableLocatedReads(listOf(RawRead("123", Barcode.FORMAT_EAN_13, box = box), RawRead("123", Barcode.FORMAT_EAN_13, box = PixelBox(0, 0, 5, 5))))

        assertEquals(listOf(box), located.map { it.box })
        assertEquals(listOf(DecodedBarcode("123", Barcode.FORMAT_EAN_13)), usableReads(listOf(RawRead("123", Barcode.FORMAT_EAN_13, box = box))))
    }
}
