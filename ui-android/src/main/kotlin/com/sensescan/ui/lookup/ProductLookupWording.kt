package com.sensescan.ui.lookup

import android.content.res.Resources
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.lookup.ProductLookupResult as CoreProductLookupResult
import com.sensescan.guidance.result.lookup.lookupResultHasNoName as coreLookupResultHasNoName
import com.sensescan.guidance.result.lookup.productDescriptionFor as coreProductDescriptionFor
import com.sensescan.guidance.result.lookup.productLookupDetailLines as coreProductLookupDetailLines
import com.sensescan.guidance.result.lookup.productLookupSpokenText as coreProductLookupSpokenText
import com.sensescan.guidance.result.lookup.productLookupSpokenTextFor as coreProductLookupSpokenTextFor
import com.sensescan.guidance.result.lookup.productNameFor as coreProductNameFor
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.resultWording
import com.sensescan.ui.toCore

// The product lookup wording lives in the shared core; these adapters keep the Android call sites,
// reading the language and locale from [Resources] and mapping the client's result onto the core one.

/** "<name>[, <brand>][, <quantity>]"; see the core function of the same name. */
internal fun productLookupSpokenText(name: String?, brand: String?, quantity: String?): String =
    coreProductLookupSpokenText(name, brand, quantity)

/** The visible lines for [result], in the language and locale of [resources]. */
internal fun productLookupDetailLines(resources: Resources, result: ProductLookupResult): List<String> =
    coreProductLookupDetailLines(resources.resultWording(), result.toCore())

/** The one sentence spoken for [result], in the language of [resources]. */
internal fun productLookupSpokenTextFor(resources: Resources, result: ProductLookupResult): String =
    coreProductLookupSpokenTextFor(resources.resultWording(), result.toCore())

/** Whether [result] leaves the code with no name to say, when "Save a name for this product" is offered. */
internal fun lookupResultHasNoName(result: ProductLookupResult): Boolean = coreLookupResultHasNoName(result.toCore())

/** The name that stands for the product in the top sentence of the result, or null when none is known. */
internal fun productNameFor(resources: Resources, result: ProductLookupResult): String? =
    coreProductNameFor(resources.resultWording(), result.toCore())

/** The top sentence of a scan once the lookup answered [result] (null for none); see the core function of the same name. */
internal fun productDescriptionFor(
    resources: Resources,
    content: ScannedContent,
    formatName: BarcodeFormatName?,
    result: ProductLookupResult?,
    opensIn: String?,
): String = coreProductDescriptionFor(resources.resultWording(), content, formatName?.toCore(), result?.toCore(), opensIn)

/** The core result with the same outcome and fields as this lookup client result. */
internal fun ProductLookupResult.toCore(): CoreProductLookupResult = when (this) {
    is ProductLookupResult.Found -> CoreProductLookupResult.Found(name, brand, quantity, productType, packageWarnings)

    is ProductLookupResult.MedicineFound ->
        CoreProductLookupResult.MedicineFound(name, laboratory, requiresPrescription, leafletUrl, leafletDateMillis)

    is ProductLookupResult.PersonalLabel -> CoreProductLookupResult.PersonalLabel(name)

    is ProductLookupResult.LicenseeOnly -> CoreProductLookupResult.LicenseeOnly(company)

    ProductLookupResult.MedicineNotSearchable -> CoreProductLookupResult.MedicineNotSearchable

    ProductLookupResult.ProductNotSearchable -> CoreProductLookupResult.ProductNotSearchable

    ProductLookupResult.MedicineNotFound -> CoreProductLookupResult.MedicineNotFound

    ProductLookupResult.NotFound -> CoreProductLookupResult.NotFound

    ProductLookupResult.NoConnection -> CoreProductLookupResult.NoConnection

    ProductLookupResult.ServiceUnavailable -> CoreProductLookupResult.ServiceUnavailable
}

/** The lookup client result with the same outcome and fields as this core result. */
internal fun CoreProductLookupResult.toClient(): ProductLookupResult = when (this) {
    is CoreProductLookupResult.Found -> ProductLookupResult.Found(name, brand, quantity, productType, packageWarnings)

    is CoreProductLookupResult.MedicineFound ->
        ProductLookupResult.MedicineFound(name, laboratory, requiresPrescription, leafletUrl, leafletDateMillis)

    is CoreProductLookupResult.PersonalLabel -> ProductLookupResult.PersonalLabel(name)

    is CoreProductLookupResult.LicenseeOnly -> ProductLookupResult.LicenseeOnly(company)

    CoreProductLookupResult.MedicineNotSearchable -> ProductLookupResult.MedicineNotSearchable

    CoreProductLookupResult.ProductNotSearchable -> ProductLookupResult.ProductNotSearchable

    CoreProductLookupResult.MedicineNotFound -> ProductLookupResult.MedicineNotFound

    CoreProductLookupResult.NotFound -> ProductLookupResult.NotFound

    CoreProductLookupResult.NoConnection -> ProductLookupResult.NoConnection

    CoreProductLookupResult.ServiceUnavailable -> ProductLookupResult.ServiceUnavailable
}
