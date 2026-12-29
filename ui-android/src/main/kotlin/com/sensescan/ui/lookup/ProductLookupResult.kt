package com.sensescan.ui.lookup

/**
 * What one Open Food Facts lookup answered for a scanned barcode -- never fetched
 * unless the user turned the switch on (see `LookupSettingsStore`), and never sent for
 * anything but a `ScannedContent.ProductNumber` or a `ScannedContent.Gs1Product`'s GTIN.
 *
 * Exactly three outcomes, each spoken and shown differently (a product decision): a real answer, a barcode Open Food Facts has never heard of, and "we
 * could not ask at all". There is no fourth, half-answered state -- see
 * [parseProductLookupResponse]'s own KDoc for how every response shape this API can
 * return, including a malformed one, is folded into exactly these three.
 */
sealed interface ProductLookupResult {

    /** A real answer worth saving on the phone: [Found] or [MedicineFound]. */
    sealed interface Resolved : ProductLookupResult

    /**
     * A real Open Food Facts answer: the database has a record for this code. Every field is
     * individually nullable -- Open Food Facts' own data is community-submitted and often
     * partial -- the name included. A record without a name is still [Found] (the details say
     * so, see [productLookupDetailLines]); only a code the database has never heard of is
     * [NotFound]. [productType] says which database of the Open Food Facts family answered.
     * [packageWarnings] is what the front of the package warns about (GS1 Argentina only); empty means that nobody loaded it, never that the package has no warnings.
     */
    data class Found(
        val name: String?,
        val brand: String?,
        val quantity: String?,
        val productType: ProductType = ProductType.FOOD,
        val packageWarnings: List<PackageWarning> = emptyList(),
    ) : Resolved

    /**
     * A real CIMA (AEMPS) answer for a Spanish medicine. [name] is already in readable case
     * ([medicineDisplayName]); [requiresPrescription] is null when CIMA did not say. [leafletUrl]
     * is the patient leaflet (prospecto), only ever an https address on `cima.aemps.es`, and
     * [leafletDateMillis] is that document's date, shown to cite the last update as the AEMPS
     * terms ask; both are null when CIMA has no leaflet we may link.
     */
    data class MedicineFound(
        val name: String,
        val laboratory: String?,
        val requiresPrescription: Boolean?,
        val leafletUrl: String?,
        val leafletDateMillis: Long?,
    ) : Resolved

    /**
     * The name the user saved for this code ([PersonalLabelStore]). Never fetched and never saved
     * in the product cache; it is not [Resolved] because it did not come from a database.
     */
    data class PersonalLabel(val name: String) : ProductLookupResult

    /**
     * A medicine that no database here can look up: it is a medicine (so never sent to Open Food
     * Facts) but has no Spanish national code, and CIMA only knows Spanish medicines. Made by
     * [CachingProductLookup.lookupFor] only while the lookup is on; never fetched, never cached.
     */
    data object MedicineNotSearchable : ProductLookupResult

    /**
     * A GS1 code that counts as a medicine only by its serial number ([isMedicineBySerialOnly]):
     * probably not a medicine at all. Never sent to Open Food Facts, never cached, and made only
     * while the lookup is on, like [MedicineNotSearchable]; it is worded as a product.
     */
    data object ProductNotSearchable : ProductLookupResult

    /** CIMA answered, but has no medicine for this national code (HTTP 204). */
    data object MedicineNotFound : ProductLookupResult

    /** Open Food Facts answered, but has no product for this barcode. */
    data object NotFound : ProductLookupResult

    /**
     * GS1 Argentina knows who owns the code ([company], in readable case) but has no product
     * registered under it, and no other source named one. Never saved in the product cache.
     */
    data class LicenseeOnly(val company: String) : ProductLookupResult

    /**
     * The barcode could not be looked up because the device itself is offline: no active
     * network, or one the system has not validated as reaching the internet. Never
     * fabricated as [Found] or [NotFound] -- see [parseProductLookupResponse]'s own KDoc.
     */
    data object NoConnection : ProductLookupResult

    /**
     * The device is online but the lookup still failed: a timeout or other network error
     * after the one retry, an HTTP 5xx or any other non-2xx status this API is not
     * documented to use for "not found", or a response body that could not be parsed.
     * Worded apart from [NoConnection] so a blind user is not told to check a connection
     * that is fine. Never cached, like [NoConnection].
     */
    data object ServiceUnavailable : ProductLookupResult
}

/**
 * Which database of the Open Food Facts family named a product; it lives in the shared core,
 * where the source line that names it is worded.
 */
typealias ProductType = com.sensescan.guidance.result.lookup.ProductType

/** What the front of a package warns about; it lives in the shared core, where it is worded. */
typealias PackageWarning = com.sensescan.guidance.result.lookup.PackageWarning
