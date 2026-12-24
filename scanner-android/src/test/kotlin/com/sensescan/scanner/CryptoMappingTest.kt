package com.sensescan.scanner

import com.google.mlkit.vision.barcode.common.Barcode
import com.sensescan.guidance.content.ScannedContent
import kotlin.test.Test
import kotlin.test.assertIs

/** Crypto payment links through the scanner. Addresses are specification vectors. */
class CryptoMappingTest {

    private val links = listOf(
        "bitcoin:bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq?amount=0.001",
        "ethereum:0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed?value=1e18",
        "solana:So11111111111111111111111111111111111111112?amount=1",
    )

    @Test
    fun `an ML Kit URL or text read and a ZXing read of a crypto link are a crypto payment`() {
        links.forEach { link ->
            assertIs<ScannedContent.CryptoPayment>(scannedContentOf(link, BarcodeTypedFields(valueType = Barcode.TYPE_URL, url = link)), link)
            assertIs<ScannedContent.CryptoPayment>(scannedContentOf(link, BarcodeTypedFields(valueType = Barcode.TYPE_TEXT)), link)
            assertIs<ScannedContent.CryptoPayment>(scannedContentFromZxingText(link), link)
        }
    }
}
