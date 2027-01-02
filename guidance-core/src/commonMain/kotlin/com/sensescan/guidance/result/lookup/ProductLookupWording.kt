package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatLongDate
import com.sensescan.guidance.result.contentDescriptionFor
import com.sensescan.guidance.result.detailLine
import com.sensescan.guidance.wording.LabelKeys
import com.sensescan.guidance.wording.LookupKeys
import com.sensescan.guidance.wording.ResultWording

/**
 * "<name>[, <brand>][, <quantity>]" -- pure, no wording: the comma join needs no
 * localization (the fields themselves are already whatever language the database
 * has for this product). [brand] is left out when [name] already names it, ignoring
 * case and punctuation (`"coca cola"` vs `"Coca-Cola"`), so the spoken sentence never
 * repeats itself, e.g. "Coca-Cola, 2.25 L" rather than "Coca-Cola, Coca-Cola, 2.25 L".
 */
fun productLookupSpokenText(name: String?, brand: String?, quantity: String?): String {
    val trimmedName = name?.trim()?.takeIf { it.isNotEmpty() }
    val trimmedBrand = brand?.trim()?.takeIf { it.isNotEmpty() }
    val trimmedQuantity = quantity?.trim()?.takeIf { it.isNotEmpty() }

    val parts = mutableListOf<String>()
    trimmedName?.let { parts.add(it) }
    if (trimmedBrand != null && !brandRedundant(trimmedName, trimmedBrand)) parts.add(trimmedBrand)
    trimmedQuantity?.let { parts.add(it) }
    return parts.joinToString(", ")
}

private fun brandRedundant(name: String?, brand: String): Boolean {
    if (name == null) return false
    return normalizeForComparison(name).contains(normalizeForComparison(brand))
}

private fun normalizeForComparison(value: String): String = value.lowercase().filter { it.isLetterOrDigit() }

/**
 * One "Label: value" line per present field, then always a "Source: Open Food Facts"
 * line (ODbL attribution, naming the real database for non-food) for [ProductLookupResult.Found]; the single fixed sentence
 * for [ProductLookupResult.NotFound], [ProductLookupResult.NoConnection] and
 * [ProductLookupResult.ServiceUnavailable] -- the same sentence [productLookupSpokenTextFor]
 * speaks for those.
 */
fun productLookupDetailLines(wording: ResultWording, result: ProductLookupResult): List<String> = when (result) {
    is ProductLookupResult.Found -> buildList {
        val name = result.name?.takeIf { it.isNotBlank() }
        if (name != null) {
            add(detailLine(wording, LookupKeys.detailProduct, name))
        } else {
            // The database has the product but not what it is called: say so, never "not found".
            add(wording.text(LookupKeys.foundWithoutName))
        }
        result.brand?.takeIf { it.isNotBlank() }
            ?.let { add(detailLine(wording, LookupKeys.detailBrand, it)) }
        result.quantity?.takeIf { it.isNotBlank() }
            ?.let { add(detailLine(wording, LookupKeys.detailQuantity, it)) }
        addAll(packageNotes(wording, result))
        add(sourceLine(wording, result.productType))
    }

    is ProductLookupResult.MedicineFound -> buildList {
        add(detailLine(wording, LookupKeys.detailProduct, result.name))
        result.laboratory?.let { add(detailLine(wording, LookupKeys.detailLaboratory, it)) }
        prescriptionText(wording, result.requiresPrescription)?.let { add(it) }
        add(medicineSourceLine(wording, result.leafletDateMillis))
    }

    is ProductLookupResult.PersonalLabel -> listOf(
        detailLine(wording, LookupKeys.detailProduct, result.name),
        wording.text(LabelKeys.source),
    )

    ProductLookupResult.MedicineNotFound -> listOf(wording.text(LookupKeys.medicineNotFound))

    ProductLookupResult.MedicineNotSearchable -> listOf(wording.text(LookupKeys.medicineNotSearchable))

    ProductLookupResult.ProductNotSearchable -> listOf(wording.text(LookupKeys.productNotSearchable))

    is ProductLookupResult.LicenseeOnly -> listOf(
        wording.text(LookupKeys.licenseeOnly, result.company),
        sourceLine(wording, ProductType.GS1_AR),
    )

    ProductLookupResult.NotFound -> listOf(wording.text(LookupKeys.notFound))

    ProductLookupResult.NoConnection -> listOf(wording.text(LookupKeys.noConnection))

    ProductLookupResult.ServiceUnavailable -> listOf(wording.text(LookupKeys.serviceUnavailable))
}

/** The one sentence spoken for [result]: [productLookupSpokenText] for a real answer,
 *  the same fixed sentence [productLookupDetailLines] shows for the other outcomes. */
fun productLookupSpokenTextFor(wording: ResultWording, result: ProductLookupResult): String = when (result) {
    is ProductLookupResult.Found -> {
        val spoken = productLookupSpokenText(result.name, result.brand, result.quantity)
        val product = if (result.name.isNullOrBlank()) {
            val notice = wording.text(LookupKeys.foundWithoutName)
            if (spoken.isEmpty()) notice else "$notice. $spoken"
        } else {
            spoken
        }
        withPackageNotes(wording, product, result)
    }

    is ProductLookupResult.MedicineFound ->
        listOfNotNull(result.name, result.laboratory, prescriptionText(wording, result.requiresPrescription))
            .joinToString(", ")

    is ProductLookupResult.PersonalLabel -> wording.text(LabelKeys.spoken, result.name)

    ProductLookupResult.MedicineNotFound -> wording.text(LookupKeys.medicineNotFound)

    ProductLookupResult.MedicineNotSearchable -> wording.text(LookupKeys.medicineNotSearchable)

    ProductLookupResult.ProductNotSearchable -> wording.text(LookupKeys.productNotSearchable)

    is ProductLookupResult.LicenseeOnly -> wording.text(LookupKeys.licenseeOnly, result.company)

    ProductLookupResult.NotFound -> wording.text(LookupKeys.notFound)

    ProductLookupResult.NoConnection -> wording.text(LookupKeys.noConnection)

    ProductLookupResult.ServiceUnavailable -> wording.text(LookupKeys.serviceUnavailable)
}

/**
 * What the front of the package warns about, one line each: "Package warnings: excess sodium, excess sugars",
 * then why the labelling law asks for none. Empty when the database does not say: silence, never "no warnings".
 */
private fun packageNotes(wording: ResultWording, result: ProductLookupResult.Found): List<String> {
    val (statuses, warnings) = result.packageWarnings.partition { it.isLawStatus }
    return buildList {
        if (warnings.isNotEmpty()) {
            add(detailLine(wording, LookupKeys.packageWarnings, warnings.joinToString(", ") { wording.text(it.phrase) }))
        }
        statuses.forEach { add(wording.text(it.phrase)) }
    }
}

private fun withPackageNotes(wording: ResultWording, sentence: String, result: ProductLookupResult.Found): String =
    packageNotes(wording, result).fold(sentence) { text, note -> if (text.endsWith('.')) "$text $note" else "$text. $note" }

/** The ODbL attribution naming the database that answered; food keeps the original string. */
private fun sourceLine(wording: ResultWording, type: ProductType): String =
    if (type == ProductType.FOOD) {
        wording.text(LookupKeys.sourceFood)
    } else {
        wording.text(LookupKeys.sourceNamed, type.databaseName)
    }

/** "With prescription" / "Without prescription", or null when CIMA did not say. */
private fun prescriptionText(wording: ResultWording, requiresPrescription: Boolean?): String? = when (requiresPrescription) {
    true -> wording.text(LookupKeys.prescriptionRequired)
    false -> wording.text(LookupKeys.prescriptionNotRequired)
    null -> null
}

/**
 * The CIMA attribution its terms ask for: the origin and the date of the last update, here the
 * leaflet's own date in the regional long form, like the app's other dates. CIMA's dates are
 * Spanish calendar days, so the day is read in Madrid. Just the origin when there is no date.
 */
private fun medicineSourceLine(wording: ResultWording, leafletDateMillis: Long?): String {
    if (leafletDateMillis == null) return wording.text(LookupKeys.sourceCima)
    return wording.text(LookupKeys.sourceCimaDated, formatLongDate(leafletDateMillis, CIMA_TIME_ZONE, wording.locale))
}

private const val CIMA_TIME_ZONE = "Europe/Madrid"

/**
 * Whether [result] leaves the code with no name to say, which is when "Save a name for this
 * product" is offered: not found, found without a name (a brand or quantity alone does not name it), or no answer at all,
 * because saving a name and reading the package text need no connection. A name saved then is said
 * from there on instead of the database's, until the person deletes it.
 */
fun lookupResultHasNoName(result: ProductLookupResult): Boolean = when (result) {
    ProductLookupResult.NotFound, ProductLookupResult.MedicineNotFound, ProductLookupResult.MedicineNotSearchable,
    ProductLookupResult.ProductNotSearchable, is ProductLookupResult.LicenseeOnly,
    ProductLookupResult.NoConnection, ProductLookupResult.ServiceUnavailable,
    -> true

    is ProductLookupResult.Found -> result.name.isNullOrBlank()

    else -> false
}

/**
 * The name that stands for the product in the top sentence of the result, or null when none is
 * known: a database name (Open Food Facts family, CIMA) as is, the user's own label marked as
 * theirs ("Jabón (tu etiqueta)"). A brand alone is not a name, so the sentence stays as it was.
 *
 * A found product also carries its quantity ("Palitos salados, 100 gramos"): with a screen reader the focused
 * result sentence is the one thing read when the lookup answers in time, so the quantity must be in it.
 * A quantity the name already contains is not repeated.
 */
fun productNameFor(wording: ResultWording, result: ProductLookupResult): String? = when (result) {
    is ProductLookupResult.Found -> result.name?.trim()?.takeIf { it.isNotEmpty() }?.let { name ->
        val quantity = result.quantity?.trim()?.takeIf { it.isNotEmpty() && !name.contains(it, ignoreCase = true) }
        if (quantity == null) name else "$name, $quantity"
    }

    is ProductLookupResult.MedicineFound -> result.name.takeIf { it.isNotBlank() }

    is ProductLookupResult.PersonalLabel -> wording.text(LabelKeys.named, result.name)

    else -> null
}

/**
 * The top sentence of a scan once the lookup answered [result], or null for none: [contentDescriptionFor] with
 * the product's name in place of the number, ended by the warnings of its package. They go last, after the
 * dates and the format, so nothing that follows reads as one more warning. Without a name the number stays alone.
 */
fun productDescriptionFor(
    wording: ResultWording,
    content: ScannedContent,
    format: BarcodeFormat?,
    result: ProductLookupResult?,
    opensIn: String?,
): String {
    val name = result?.let { productNameFor(wording, it) }
    val sentence = contentDescriptionFor(wording, content, format, name, opensIn)
    return if (name != null && result is ProductLookupResult.Found) withPackageNotes(wording, sentence, result) else sentence
}
