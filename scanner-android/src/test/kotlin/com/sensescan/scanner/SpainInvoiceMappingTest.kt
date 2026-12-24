package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertIs

/** The Spanish invoice verification QR is a URL, so it is tried before the plain web link. */
class SpainInvoiceMappingTest {

    private val url =
        "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K&numserie=12345678-G33&fecha=01-09-2024&importe=241.40"

    @Test
    fun `an ML Kit URL that is a Spanish invoice becomes an invoice`() {
        assertIs<ScannedContent.SpainInvoice>(scannedContentOf(url, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = url)))
    }

    @Test
    fun `a ZXing read of the invoice URL becomes an invoice`() {
        assertIs<ScannedContent.SpainInvoice>(scannedContentFromZxingText(url))
    }

    @Test
    fun `a damaged invoice URL stays a web link`() {
        val damaged = url.replace("241.40", "241,40")

        assertIs<ScannedContent.WebLink>(scannedContentOf(damaged, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = damaged)))
        assertIs<ScannedContent.WebLink>(scannedContentFromZxingText(damaged))
    }
}
