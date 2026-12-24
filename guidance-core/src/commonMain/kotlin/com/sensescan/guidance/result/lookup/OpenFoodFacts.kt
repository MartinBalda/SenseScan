package com.sensescan.guidance.result.lookup

import kotlinx.serialization.json.JsonObject

/**
 * Fields requested from Open Food Facts' v2 read API, only what the result shows: the (English
 * and Spanish) product name, the brand(s) and the quantity, `product_type` (which database of the
 * family answered), and `code`, `status` and `status_verbose` to read the outcome itself. The
 * request also sends `product_type=all`, so a non-food barcode is redirected to the sister
 * database (Open Beauty, Pet Food or Products Facts) instead of answering "not found". Verified
 * against `https://openfoodfacts.github.io/openfoodfacts-server/api/tutorial-off-api/`.
 */
const val PRODUCT_LOOKUP_FIELDS: String = "code,product_name,product_name_es,brands,quantity,product_type,status,status_verbose"

/** Where Open Food Facts can find who runs SenseScan; each platform names it in its User-Agent. */
const val PROJECT_CONTACT_URL: String = "https://github.com/MartinBalda/sensescan-privacy"

/**
 * The exact HTTPS request URL for [digits], or null when [isLookupableBarcode] refuses it: no
 * request is ever built for a digit string this feature does not look up.
 */
fun productLookupUrl(digits: String): String? {
    if (!isLookupableBarcode(digits)) return null
    return "https://world.openfoodfacts.org/api/v2/product/$digits?product_type=all&fields=$PRODUCT_LOOKUP_FIELDS"
}

/**
 * Turns one Open Food Facts response into exactly one outcome, never a fabricated
 * [ProductLookupResult.Found].
 *
 * - **Not found:** HTTP 200 with `"status": 0` (the documented shape), HTTP 404 (defensively), or
 *   `"status": 1` with no `product` object, since there is no record to speak of.
 * - **Found:** `"status": 1` with a `product` object, even without a name: the database has the product, and the user can name it.
 * - **Service unavailable:** any other status code, a body that is not a JSON object, or no
 *   recognizable `status`. A malformed answer is not "there is truly nothing", so the user is
 *   told to try again rather than that the barcode is unassigned.
 *
 * `status` is read as a whole number whether sent as a number or as text. A name, brand or
 * quantity counts only as non-blank JSON text.
 */
fun parseProductLookupResponse(httpStatus: Int, body: String, preferLocalizedName: Boolean): ProductLookupResult {
    if (httpStatus == HTTP_NOT_FOUND) return ProductLookupResult.NotFound
    if (httpStatus !in HTTP_SUCCESS) return ProductLookupResult.ServiceUnavailable
    val json = jsonObjectOrNull(body) ?: return ProductLookupResult.ServiceUnavailable
    return when (json[STATUS].wholeNumberOrNull()) {
        STATUS_NOT_FOUND -> ProductLookupResult.NotFound
        STATUS_FOUND -> (json[PRODUCT] as? JsonObject)?.let { productFrom(it, preferLocalizedName) } ?: ProductLookupResult.NotFound
        else -> ProductLookupResult.ServiceUnavailable
    }
}

private fun productFrom(product: JsonObject, preferLocalizedName: Boolean): ProductLookupResult.Found {
    val plain = product.nonBlankText(NAME)
    val localized = product.nonBlankText(NAME_ES)
    val brand = product[BRANDS].stringOrNull()
        ?.split(",")
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotEmpty() }
    return ProductLookupResult.Found(
        name = if (preferLocalizedName) localized ?: plain else plain ?: localized,
        brand = brand,
        quantity = product.nonBlankText(QUANTITY),
        productType = ProductType.fromApiValue(product[TYPE].stringOrNull()),
    )
}

private fun JsonObject.nonBlankText(key: String): String? = this[key].stringOrNull()?.takeIf { it.isNotBlank() }

private const val HTTP_NOT_FOUND = 404
private val HTTP_SUCCESS = 200..299
private const val STATUS = "status"
private const val STATUS_NOT_FOUND = 0
private const val STATUS_FOUND = 1
private const val PRODUCT = "product"
private const val NAME = "product_name"
private const val NAME_ES = "product_name_es"
private const val BRANDS = "brands"
private const val QUANTITY = "quantity"
private const val TYPE = "product_type"
