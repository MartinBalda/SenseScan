package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.gtinDigits
import com.sensescan.guidance.content.isMedicineIdentifier

/**
 * The digits to look up for [content], or null for every kind that is never looked up: only a
 * decoded [ScannedContent.ProductNumber] and a GS1 product's GTIN (never its expiry, batch or
 * serial). [isLookupableBarcode], checked when the request is built, refuses an unexpected length.
 */
fun productLookupDigitsFor(content: ScannedContent): String? = if (isMedicineIdentifier(content)) {
    // Never a lookup, hence never a cached result or a "not found" line, for a medicine: food
    // data about it would be wrong and dangerous. See isMedicineIdentifier.
    null
} else {
    when (content) {
        is ScannedContent.ProductNumber -> content.gtinDigits()
        is ScannedContent.Gs1Product -> content.gtin
        else -> null
    }
}
