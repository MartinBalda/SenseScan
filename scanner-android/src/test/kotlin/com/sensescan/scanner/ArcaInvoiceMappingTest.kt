package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertIs

/** The ARCA electronic invoice QR is a URL, so it is tried before the plain web link. */
class ArcaInvoiceMappingTest {

    private val official =
        "https://www.afip.gob.ar/fe/qr/?p=eyJ2ZXIiOjEsImZlY2hhIjoiMjAyMC0xMC0xMyIsImN1aXQiOjMwMDAwMDAwMDA3LCJwdG9WdGEiOjEwLCJ0aXBvQ21wIjoxLCJucm9DbXAiOjk0LCJpbXBvcnRlIjoxMjEwMCwibW9uZWRhIjoiRE9MIiwiY3R6Ijo2NSwidGlwb0RvY1JlYyI6ODAsIm5yb0RvY1JlYyI6MjAwMDAwMDAwMDEsInRpcG9Db2RBdXQiOiJFIiwiY29kQXV0Ijo3MDQxNzA1NDM2NzQ3Nn0="

    @Test
    fun `an ML Kit URL that is an ARCA invoice becomes an invoice`() {
        val content = scannedContentOf(official, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = official))

        assertIs<ScannedContent.ArcaInvoice>(content)
    }

    @Test
    fun `a ZXing read of the invoice URL becomes an invoice`() {
        assertIs<ScannedContent.ArcaInvoice>(scannedContentFromZxingText(official))
    }

    @Test
    fun `a damaged invoice URL stays a web link`() {
        val damaged = official.dropLast(8)

        assertIs<ScannedContent.WebLink>(scannedContentOf(damaged, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = damaged)))
        assertIs<ScannedContent.WebLink>(scannedContentFromZxingText(damaged))
    }
}
