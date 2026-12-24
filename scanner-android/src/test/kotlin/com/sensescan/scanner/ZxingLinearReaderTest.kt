package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import kotlin.test.Test
import kotlin.test.assertEquals

/** [decodeLinearWithZxing]: every 1D code in one image, rotated ones included. */
class ZxingLinearReaderTest {

    private fun reads(image: LinearCodeFixtures.Image) = decodeLinearWithZxing(image.width, image.height, image.pixels)
        .map { it.rawValue to it.format }
        .toSet()

    @Test
    fun `an ITF-14 and a Code 39 side by side are both returned`() {
        val image = LinearCodeFixtures.sideBySide(
            listOf(
                LinearCodeFixtures.code(BarcodeFormat.ITF, LinearCodeFixtures.ITF_14),
                LinearCodeFixtures.code(BarcodeFormat.CODE_39, "06-1346-208"),
            ),
        )

        assertEquals(
            setOf(LinearCodeFixtures.ITF_14 to Barcode.FORMAT_ITF, "06-1346-208" to Barcode.FORMAT_CODE_39),
            reads(image),
        )
    }

    @Test
    fun `an ITF-50 is found`() {
        val image = LinearCodeFixtures.sideBySide(listOf(LinearCodeFixtures.code(BarcodeFormat.ITF, LinearCodeFixtures.ITF_50)))

        assertEquals(setOf(LinearCodeFixtures.ITF_50 to Barcode.FORMAT_ITF), reads(image))
    }

    @Test
    fun `an ITF-14 and an ITF-50 rotated 90 degrees are found`() {
        listOf(LinearCodeFixtures.ITF_14, LinearCodeFixtures.ITF_50).forEach { digits ->
            val image = LinearCodeFixtures.sideBySide(listOf(LinearCodeFixtures.code(BarcodeFormat.ITF, digits))).rotated90()

            assertEquals(setOf(digits to Barcode.FORMAT_ITF), reads(image), digits)
        }
    }

    @Test
    fun `a blank image gives no codes`() {
        val image = LinearCodeFixtures.placed(LinearCodeFixtures.Image(1, 1, intArrayOf(-1)), 200, 100, 0, 0)

        assertEquals(emptySet(), reads(image))
    }
}
