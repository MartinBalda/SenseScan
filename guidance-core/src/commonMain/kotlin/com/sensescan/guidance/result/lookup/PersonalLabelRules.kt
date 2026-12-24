package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.gtinDigits

/** Barcode lengths a product service is ever asked about (EAN-8, UPC-A, EAN-13, a GS1 GTIN). */
private val LOOKUPABLE_LENGTHS = setOf(8, 12, 13, 14)

/** The input-validation rule of product lookup and personal labels: only these lengths, all digits. */
fun isLookupableBarcode(digits: String): Boolean =
    digits.length in LOOKUPABLE_LENGTHS && digits.isNotEmpty() && digits.all { it in '0'..'9' }

/** What saving a personal label did: only a name of 1 to 80 characters after trimming is ever saved. */
enum class PersonalLabelSave {
    SAVED,
    EMPTY,
    TOO_LONG,

    /** The name was fine but the platform could not write it (for example the storage is full). */
    FAILED,
}

/**
 * The key a personal label is saved under for [content]: the GTIN of a product or of a GS1
 * product, in its one canonical form ([canonicalLabelKey]), also for a medicine (a label never
 * leaves the phone, so the medicine rule against food data does not apply). Null for every other
 * kind and for digits that are not a barcode ([isLookupableBarcode]).
 */
fun personalLabelKeyFor(content: ScannedContent): String? = when (content) {
    is ScannedContent.ProductNumber -> content.gtinDigits()
    is ScannedContent.Gs1Product -> content.gtin
    else -> null
}?.takeIf(::isLookupableBarcode)?.let(::canonicalLabelKey)

/**
 * The one form of a GTIN a label is kept under: padded with leading zeros to 14 digits, so the same
 * product matches whether it was read as an EAN-13, a UPC-A (12) or a GS1 code's GTIN-14, which
 * only differ by leading zeros. Anything that is not digits is left as is. (A UPC-E is expanded to its
 * UPC-A before this, by [gtinDigits], because only the barcode format tells it from an EAN-8.)
 */
fun canonicalLabelKey(digits: String): String =
    if (digits.isNotEmpty() && digits.length <= GTIN_14_LENGTH && digits.all { it in '0'..'9' }) {
        digits.padStart(GTIN_14_LENGTH, '0')
    } else {
        digits
    }

private const val GTIN_14_LENGTH = 14

/**
 * The personal label rules both apps share. Each app keeps only the file: it reads the saved
 * labels as (digits, name) pairs, oldest saved first, applies one of these, and writes the result.
 * A label saved before keys were canonical (under the raw digits) is still matched, and is
 * rewritten under the canonical key the next time it is saved.
 */
object PersonalLabelRules {
    const val MAX_LABELS = 1000
    const val MAX_NAME_LENGTH = 80

    /** Why [name] cannot be saved, or null when it can (after trimming, 1 to [MAX_NAME_LENGTH] characters). */
    fun refusalOf(name: String): PersonalLabelSave? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> PersonalLabelSave.EMPTY
            trimmed.length > MAX_NAME_LENGTH -> PersonalLabelSave.TOO_LONG
            else -> null
        }
    }

    /**
     * [entries] with [name] (trimmed) saved last for [digits] under its canonical key, replacing any
     * earlier name for the same product; past [maxEntries] the least recently saved are dropped.
     * Call it only when [refusalOf] is null.
     */
    fun saved(
        entries: List<Pair<String, String>>,
        digits: String,
        name: String,
        maxEntries: Int = MAX_LABELS,
    ): List<Pair<String, String>> {
        val key = canonicalLabelKey(digits)
        val kept = entries.filterNot { canonicalLabelKey(it.first) == key } + (key to name.trim())
        return kept.takeLast(maxEntries)
    }

    /** [entries] without the name for [digits], in any GTIN form. */
    fun deleted(entries: List<Pair<String, String>>, digits: String): List<Pair<String, String>> {
        val key = canonicalLabelKey(digits)
        return entries.filterNot { canonicalLabelKey(it.first) == key }
    }

    /** Whether [entries] hold a name for [digits], in any GTIN form. */
    fun holds(entries: List<Pair<String, String>>, digits: String): Boolean = find(entries, digits) != null

    /** The name saved for [digits], in any GTIN form, or null. */
    fun find(entries: List<Pair<String, String>>, digits: String): String? {
        val key = canonicalLabelKey(digits)
        return entries.firstOrNull { canonicalLabelKey(it.first) == key }?.second
    }
}
