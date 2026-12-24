package com.sensescan.ui.lookup

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.lookup.productLookupDigitsFor as coreProductLookupDigitsFor

/**
 * The digits to look up for [content], or null for every kind this feature never looks up. The
 * rule lives in the core (`ProductLookupDigits.kt`), shared with iOS; this keeps the name both
 * `ScanActivity` and `ImageScanActivity` call.
 */
internal fun productLookupDigitsFor(content: ScannedContent): String? = coreProductLookupDigitsFor(content)
