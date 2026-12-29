package com.sensescan.guidance.result.lookup

/**
 * What one product lookup answered for a scanned barcode, as the result wording reads it.
 *
 * The same outcomes the Android lookup client folds every response into (its own
 * `ProductLookupResult` in `:ui-android`, which maps onto this one): a real answer, a code the
 * database has never heard of, the user's own label, a code no database here can look up, and
 * "we could not ask at all", told apart as no connection or an unavailable service.
 */
sealed interface ProductLookupResult {

    /** A real answer worth saving on the phone: [Found] or [MedicineFound]. */
    sealed interface Resolved : ProductLookupResult

    /**
     * A real Open Food Facts family (or GS1 Argentina) answer. Every field is individually
     * nullable, the name included: a record without a name is still [Found]. [productType] says
     * which database answered. [packageWarnings] is what the front of the package warns about; empty
     * means that the database does not say, never that the package has no warnings.
     */
    data class Found(
        val name: String?,
        val brand: String?,
        val quantity: String?,
        val productType: ProductType = ProductType.FOOD,
        val packageWarnings: List<PackageWarning> = emptyList(),
    ) : Resolved

    /**
     * A real CIMA (AEMPS) answer for a Spanish medicine. [requiresPrescription] is null when CIMA
     * did not say; [leafletUrl] and [leafletDateMillis] are the patient leaflet and its date, both
     * null when CIMA has no leaflet that may be linked.
     */
    data class MedicineFound(
        val name: String,
        val laboratory: String?,
        val requiresPrescription: Boolean?,
        val leafletUrl: String?,
        val leafletDateMillis: Long?,
    ) : Resolved

    /** The name the user saved for this code; not [Resolved] because no database said it. */
    data class PersonalLabel(val name: String) : ProductLookupResult

    /** A medicine without a Spanish national code, which no database here can look up. */
    data object MedicineNotSearchable : ProductLookupResult

    /** A GS1 code that counts as a medicine only by its serial number; worded as a product. */
    data object ProductNotSearchable : ProductLookupResult

    /** CIMA answered, but has no medicine for this national code. */
    data object MedicineNotFound : ProductLookupResult

    /** The database answered, but has no product for this barcode. */
    data object NotFound : ProductLookupResult

    /** GS1 Argentina knows who owns the code ([company]) but has no product registered under it. */
    data class LicenseeOnly(val company: String) : ProductLookupResult

    /** The device itself is offline, so the code could not be looked up. */
    data object NoConnection : ProductLookupResult

    /** The device is online but the lookup still failed: a timeout, a server error or an unreadable answer. */
    data object ServiceUnavailable : ProductLookupResult
}

/**
 * Which database of the Open Food Facts family named a product, from the API's
 * `product_type`. [apiValue] is the exact value the API sends; [databaseName] is that
 * database's proper name (never translated), used for the ODbL source line.
 */
enum class ProductType(val apiValue: String, val databaseName: String) {
    FOOD("food", "Open Food Facts"),
    BEAUTY("beauty", "Open Beauty Facts"),
    PET_FOOD("petfood", "Open Pet Food Facts"),
    PRODUCT("product", "Open Products Facts"),

    /** GS1 Argentina, the official registry of the brand owners; never sent by Open Food Facts. */
    GS1_AR("gs1ar", "GS1 Argentina"),
    ;

    companion object {
        /** The type for an API value; a missing or unknown one is food, the original behaviour. */
        fun fromApiValue(value: String?): ProductType = entries.firstOrNull { it.apiValue == value } ?: FOOD
    }
}
