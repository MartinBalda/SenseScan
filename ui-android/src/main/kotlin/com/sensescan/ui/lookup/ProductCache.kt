package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.canonicalLabelKey
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One saved product and the epoch day it was looked up on. Never a time of day. */
internal data class CachedProduct(val product: ProductLookupResult.Resolved, val epochDay: Long)

/**
 * The one private file the cache lives in. `noBackupFilesDir` is storage Android never
 * backs up or transfers to a new phone, so no backup rule is needed to keep it local.
 */
internal fun productCacheFile(context: Context): File = File(context.noBackupFilesDir, "product_cache.json")

/**
 * Looked-up products kept on the phone, in one small JSON file, so a barcode already
 * looked up can be read again offline and with product lookup turned off.
 *
 * What is stored, per entry: the barcode digits (as one canonical GTIN, [canonicalLabelKey], so an EAN-13,
 * a UPC-A and a GTIN-14 of one product are one entry; an entry saved under its raw digits is found too and
 * rewritten canonical the next time it is saved), which name preference the name was
 * chosen with (`local`: the Spanish `product_name_es` was preferred), the name, brand and
 * quantity, `type` (the family database's `product_type`; an entry saved before it existed reads as
 * food), `warnings` (the [PackageWarning] codes, left out when there are none) and `day`,
 * the epoch day of the lookup. A Spanish medicine from CIMA is kept in the same
 * file under the digits `cn:<code>` ([medicineCacheKey]), marked `"kind":"medicine"`, with its
 * name, laboratory (`brand`), `rx`, `leaflet` address and `leafletDate`. Never a time of day, a scan count or
 * a history. At most [maxEntries] entries are kept; the smallest `day` is evicted first.
 *
 * File format (version 1), a missing brand or quantity being left out of its entry:
 * `{"v":1,"entries":[{"digits":"7790895000997","local":false,"name":"Coca Cola",
 * "brand":"Coca-Cola","quantity":"2,25 L","type":"food","day":20729}]}`
 *
 * The file is tiny (500 entries are about 60 KB), so it is read whole on every [get] and
 * [put] and rewritten whole on [put]. Nothing is held in memory between calls, which
 * keeps [clear] (and `SenseScanSettings.clearSavedProducts`) correct for every screen.
 * A missing, corrupt or unreadable file is an empty cache, and a failed write only means
 * the product is not saved: neither ever throws.
 */
internal class ProductCache(private val file: File, private val maxEntries: Int = MAX_ENTRIES) {

    private data class Entry(val digits: String, val local: Boolean, val cached: CachedProduct)

    fun get(digits: String, preferLocalizedName: Boolean): CachedProduct? = synchronized(LOCK) {
        val key = canonicalLabelKey(digits)
        readEntries().firstOrNull { canonicalLabelKey(it.digits) == key && it.local == preferLocalizedName }?.cached
    }

    /**
     * How many times the saved products were cleared in this process. A lookup reads it before
     * its request and passes it to [put], so a product found after a clear is not saved again.
     */
    fun clearCount(): Int = clears

    fun put(
        digits: String,
        preferLocalizedName: Boolean,
        product: ProductLookupResult.Resolved,
        epochDay: Long,
        clearCountAtStart: Int = clears,
    ) {
        synchronized(LOCK) {
            if (clearCountAtStart != clears) return
            val key = canonicalLabelKey(digits)
            val entries = readEntries().filterNot { canonicalLabelKey(it.digits) == key && it.local == preferLocalizedName }.toMutableList()
            entries.add(Entry(key, preferLocalizedName, CachedProduct(product, epochDay)))
            while (entries.size > maxEntries) {
                entries.remove(entries.minBy { it.cached.epochDay })
            }
            writeEntries(entries)
        }
    }

    /** Deletes every saved product, by deleting the file. */
    fun clear() {
        synchronized(LOCK) {
            clears++
            runCatching { file.delete() }
            runCatching { temporaryFile().delete() }
        }
    }

    private fun readEntries(): List<Entry> = try {
        val array = JSONObject(file.readText(Charsets.UTF_8)).getJSONArray(ENTRIES)
        (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let(::entryOf) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun entryOf(json: JSONObject): Entry? = try {
        val resolved: ProductLookupResult.Resolved = if (json.optStringOrNull(KIND) == KIND_MEDICINE) {
            ProductLookupResult.MedicineFound(
                name = json.getString(NAME),
                laboratory = json.optStringOrNull(BRAND),
                requiresPrescription = if (json.has(PRESCRIPTION)) json.getBoolean(PRESCRIPTION) else null,
                leafletUrl = json.optStringOrNull(LEAFLET_URL),
                leafletDateMillis = if (json.has(LEAFLET_DATE)) json.getLong(LEAFLET_DATE) else null,
            )
        } else {
            ProductLookupResult.Found(
                name = json.optStringOrNull(NAME),
                brand = json.optStringOrNull(BRAND),
                quantity = json.optStringOrNull(QUANTITY),
                productType = ProductType.fromApiValue(json.optStringOrNull(TYPE)),
                packageWarnings = warningsOf(json.optJSONArray(WARNINGS)),
            )
        }
        Entry(json.getString(DIGITS), json.getBoolean(LOCAL), CachedProduct(resolved, json.getLong(DAY)))
    } catch (_: Exception) {
        null
    }

    private fun warningsOf(codes: JSONArray?): List<PackageWarning> =
        (0 until (codes?.length() ?: 0)).map { PackageWarning.fromCode(codes!!.optString(it)) }.distinct()

    /** Writes [product]'s own fields into this entry; a medicine is marked `"kind":"medicine"`. */
    private fun JSONObject.putProduct(product: ProductLookupResult.Resolved) {
        when (product) {
            is ProductLookupResult.Found -> {
                product.name?.let { put(NAME, it) }
                product.brand?.let { put(BRAND, it) }
                product.quantity?.let { put(QUANTITY, it) }
                put(TYPE, product.productType.apiValue)
                if (product.packageWarnings.isNotEmpty()) put(WARNINGS, JSONArray(product.packageWarnings.map { it.code }))
            }
            is ProductLookupResult.MedicineFound -> {
                put(KIND, KIND_MEDICINE)
                put(NAME, product.name)
                product.laboratory?.let { put(BRAND, it) }
                product.requiresPrescription?.let { put(PRESCRIPTION, it) }
                product.leafletUrl?.let { put(LEAFLET_URL, it) }
                product.leafletDateMillis?.let { put(LEAFLET_DATE, it) }
            }
        }
    }

    private fun writeEntries(entries: List<Entry>) {
        try {
            val array = JSONArray()
            entries.forEach { entry ->
                array.put(
                    JSONObject().apply {
                        put(DIGITS, entry.digits)
                        put(LOCAL, entry.local)
                        putProduct(entry.cached.product)
                        put(DAY, entry.cached.epochDay)
                    },
                )
            }
            val temporary = temporaryFile()
            temporary.writeText(JSONObject().put(VERSION, 1).put(ENTRIES, array).toString(), Charsets.UTF_8)
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: Exception) {
            // A failed write only means this product is not saved.
        }
    }

    private fun temporaryFile() = File(file.parentFile, file.name + ".tmp")

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key).takeIf { it.isNotBlank() } else null

    companion object {
        const val MAX_ENTRIES = 500
        private const val VERSION = "v"
        private const val ENTRIES = "entries"
        private const val DIGITS = "digits"
        private const val LOCAL = "local"
        private const val NAME = "name"
        private const val BRAND = "brand"
        private const val QUANTITY = "quantity"
        private const val TYPE = "type"
        private const val WARNINGS = "warnings"
        private const val KIND = "kind"
        private const val KIND_MEDICINE = "medicine"
        private const val PRESCRIPTION = "rx"
        private const val LEAFLET_URL = "leaflet"
        private const val LEAFLET_DATE = "leafletDate"
        private const val DAY = "day"
        private val LOCK = Any()

        /** Process-wide, like [LOCK]: every [ProductCache] instance writes the same file. */
        @Volatile private var clears = 0
    }
}
