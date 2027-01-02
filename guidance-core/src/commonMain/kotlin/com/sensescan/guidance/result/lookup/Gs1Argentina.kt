package com.sensescan.guidance.result.lookup

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Turns one GS1 Argentina `ConsultaGTIN` response into a [ProductLookupResult], with the same
 * rule as [parseProductLookupResponse]: a response that cannot be trusted is
 * [ProductLookupResult.ServiceUnavailable], never a made-up answer.
 *
 * Three outcomes, verified against the live test environment:
 * - **A `Message`** (`"El GTIN14 no existe."`, `"Dígito Verificador inválido"`): GS1 has no product,
 *   [ProductLookupResult.NotFound]. The API sends these with HTTP 200 although its manual says 400, so
 *   a 400 carrying a `Message` is read the same way.
 * - **A licensee only**: `SOURCE` is `GRP`, the product fields are empty and `RazonSocial` names the
 *   company that owns the prefix, [ProductLookupResult.LicenseeOnly].
 * - **A product**: a record with a `Descripcion` (or, for a GTIN-14, a `DescripcionGTIN14`),
 *   [ProductLookupResult.Found] of type [ProductType.GS1_AR], with the octagons of its package when the
 *   company loaded them ([packageWarnings]).
 *
 * The registry writes everything in capitals, which a screen reader may spell out letter by
 * letter ("PET"), so text with no lowercase letter at all is turned into sentence case; text that
 * already has lowercase letters is kept as it came. Text fields count only as JSON text; the net
 * content is read as a JSON number or as text holding one.
 */
fun parseGs1Response(httpStatus: Int, body: String): ProductLookupResult {
    if (httpStatus !in HTTP_OK_RANGE && httpStatus != HTTP_BAD_REQUEST) return ProductLookupResult.ServiceUnavailable
    val json = jsonObjectOrNull(body) ?: return ProductLookupResult.ServiceUnavailable
    return when {
        json.field(MESSAGE) != null -> ProductLookupResult.NotFound
        httpStatus == HTTP_BAD_REQUEST -> ProductLookupResult.ServiceUnavailable
        else -> recordFrom(json)
    }
}

private fun recordFrom(json: JsonObject): ProductLookupResult {
    val description = json.field(DESCRIPTION)
    val gtin14Description = json.field(GTIN14_DESCRIPTION)
    if (description == null && gtin14Description == null) return licenseeFrom(json)

    val brand = json.field(BRAND)?.takeUnless(::isUnassigned)
    val sizeCode = if (gtin14Description == null && description != null) SIZE_CODE.find(description) else null
    val baseDescription = sizeCode?.let { description?.substring(0, it.range.first)?.trim() }?.takeIf { it.isNotEmpty() }
    val parts = mutableListOf<String>()
    if (gtin14Description != null) {
        parts.add(gtin14Description)
    } else {
        listOfNotNull(baseDescription ?: description, brand, json.field(VARIETY)?.takeUnless(::isUnassigned)).forEach { part ->
            if (parts.none { it.lowercase().contains(part.lowercase()) }) parts.add(part)
        }
    }
    // The net content of the base item says nothing about a case of several (a GTIN-14).
    val quantity = when {
        gtin14Description != null -> null
        sizeCode != null && baseDescription != null -> sizeCodeQuantity(sizeCode)
        else -> netContent(json)
    }
    return ProductLookupResult.Found(
        name = sentenceCaseIfShouted(parts.joinToString(" ")),
        brand = brand?.let(::sentenceCaseIfShouted),
        quantity = quantity,
        productType = ProductType.GS1_AR,
        packageWarnings = packageWarnings(json),
    )
}

/**
 * The active entries of `Octogonos`, `{"Id":1,"Descripcion":"ExcesoSodio","Activo":true}`, each once and in
 * the order of [PackageWarning]. An entry nobody here knows, or without a name, is [PackageWarning.OTHER].
 * An empty list only means that the company loaded nothing: packages with octagons come that way too.
 */
private fun packageWarnings(json: JsonObject): List<PackageWarning> =
    (json[OCTAGONS] as? JsonArray).orEmpty()
        .mapNotNull { it as? JsonObject }
        .filter { it[ACTIVE].booleanOrNull() != false }
        .map { OCTAGON_NAMES[it.field(OCTAGON_NAME)?.lowercase()] ?: PackageWarning.OTHER }
        .distinct()
        .sorted()

private fun licenseeFrom(json: JsonObject): ProductLookupResult {
    val company = json.field(COMPANY)
    return if (json.field(SOURCE).equals(LICENSEE_SOURCE, ignoreCase = true) && company != null) {
        ProductLookupResult.LicenseeOnly(readableCompany(company))
    } else {
        ProductLookupResult.NotFound
    }
}

/**
 * "260 gramos" from a padded size code such as "0260GRS" ending the description. The registry fills the
 * structured net content wrongly for these, so the code wins. One unit, or zero, says nothing useful.
 */
private fun sizeCodeQuantity(code: MatchResult): String? {
    val amount = code.groupValues[1].toInt()
    val unit = code.groupValues[2].uppercase()
    if (amount == 0 || (amount == 1 && unit == "UNI")) return null
    val (singular, plural) = SIZE_UNITS.getValue(unit)
    return "$amount ${if (amount == 1) singular else plural}"
}

/** "200 centímetros cúbicos": the number without trailing zeros, then the accented unit word. */
private fun netContent(json: JsonObject): String? {
    val raw = (json[NET_CONTENT] as? JsonPrimitive)?.takeIf { it.isString || it.content !in NON_NUMBERS }?.content ?: return null
    val number = positivePlainDecimal(raw.trim()) ?: return null
    val rawUnit = json.field(UNIT)
    val known = rawUnit?.let { STRUCTURED_UNITS[UNIT_CODE.find(it)?.groupValues?.get(1)?.uppercase()] }
    if (known != null) {
        if (known.third && number == "1") return null
        return "$number ${if (number == "1") known.first else known.second}"
    }
    val unit = rawUnit?.replace(UNIT_CODE, "")?.lowercase()?.takeIf { it.isNotBlank() }
    return if (unit == null) number else "$number $unit"
}

/**
 * [text] as a plain decimal without trailing zeros ("200.0000000" is "200", "2.5E-1" is "0.25"),
 * or null when it is not a decimal number or is not above zero.
 */
internal fun positivePlainDecimal(text: String): String? {
    val match = DECIMAL.matchEntire(text) ?: return null
    val (sign, whole, fraction, exponentText) = match.destructured
    if (whole.isEmpty() && fraction.isEmpty()) return null
    val exponent = exponentText.toIntOrNull() ?: if (exponentText.isEmpty()) 0 else return null
    if (exponent !in -MAX_EXPONENT..MAX_EXPONENT) return null
    var digits = (whole + fraction).trimStart('0')
    if (sign == "-" || digits.isEmpty()) return null
    var scale = exponent - fraction.length
    val trailing = digits.length - digits.trimEnd('0').length
    digits = digits.dropLast(trailing)
    scale += trailing
    if (scale >= 0) return digits + "0".repeat(scale)
    val point = digits.length + scale
    return if (point > 0) digits.substring(0, point) + "." + digits.substring(point) else "0." + "0".repeat(-point) + digits
}

/** The trimmed JSON text with runs of spaces collapsed (the registry pads descriptions), or null when empty. */
private fun JsonObject.field(key: String): String? =
    this[key].stringOrNull()?.trim()?.replace(SPACES, " ")?.takeIf { it.isNotEmpty() }

private fun isUnassigned(value: String): Boolean = value.trimEnd('.').equals(UNASSIGNED, ignoreCase = true)

private fun sentenceCaseIfShouted(text: String): String =
    if (text.any { it.isLowerCase() }) text else text.lowercase().replaceFirstChar { it.uppercase() }

/** "EDITORIAL ALBATROS" becomes "Editorial Albatros"; an abbreviation with dots ("S.A.") stays as written. */
private fun readableCompany(company: String): String =
    if (company.any { it.isLowerCase() }) {
        company
    } else {
        company.split(" ").joinToString(" ") { word ->
            if ('.' in word) word else word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }

private val HTTP_OK_RANGE = 200..299
private const val HTTP_BAD_REQUEST = 400
private const val MAX_EXPONENT = 100
private val NON_NUMBERS = setOf("true", "false", "null")
private val DECIMAL = Regex("""([+-]?)(\d*)(?:\.(\d*))?(?:[eE]([+-]?\d+))?""")
private val SPACES = Regex("\\s+")
private val UNIT_CODE = Regex("^\\((\\w+)\\)\\s*")

// The size code follows a space; the space is part of the match, and trimmed off the name.
private val SIZE_CODE = Regex(" 0*(\\d{1,5})(GRS|GR|KG|CC|ML|LTR|LT|UNI|MTRS|MT)$", RegexOption.IGNORE_CASE)

private val SIZE_UNITS = mapOf(
    "GRS" to ("gramo" to "gramos"), "GR" to ("gramo" to "gramos"), "KG" to ("kilogramo" to "kilogramos"),
    "CC" to ("centímetro cúbico" to "centímetros cúbicos"), "ML" to ("mililitro" to "mililitros"),
    "LTR" to ("litro" to "litros"), "LT" to ("litro" to "litros"), "UNI" to ("unidad" to "unidades"),
    "MTRS" to ("metro" to "metros"), "MT" to ("metro" to "metros"),
)

/** Structured unit code to (singular, plural, says nothing when the amount is one). */
private val STRUCTURED_UNITS = mapOf(
    "CC" to Triple("centímetro cúbico", "centímetros cúbicos", false),
    "GR" to Triple("gramo", "gramos", false),
    "KG" to Triple("kilogramo", "kilogramos", false),
    "ML" to Triple("mililitro", "mililitros", false),
    "LT" to Triple("litro", "litros", false),
    "PC" to Triple("pieza", "piezas", true),
    "UN" to Triple("unidad", "unidades", true),
    "UNI" to Triple("unidad", "unidades", true),
    "MT" to Triple("metro", "metros", false),
    "MTS" to Triple("metro", "metros", false),
)
private const val UNASSIGNED = "sin asignar"
private const val LICENSEE_SOURCE = "GRP"
private const val MESSAGE = "Message"
private const val DESCRIPTION = "Descripcion"
private const val GTIN14_DESCRIPTION = "DescripcionGTIN14"
private const val BRAND = "Marca"
private const val VARIETY = "Variedad"
private const val NET_CONTENT = "ContenidoNeto"
private const val UNIT = "UnidadMedida"
private const val COMPANY = "RazonSocial"
private const val SOURCE = "SOURCE"
private const val OCTAGONS = "Octogonos"
private const val OCTAGON_NAME = "Descripcion"
private const val ACTIVE = "Activo"

/** Seen in the test environment on 2026-12-29, except caffeine, whose name is assumed from the others. */
private val OCTAGON_NAMES = mapOf(
    "excesosodio" to PackageWarning.EXCESS_SODIUM,
    "excesoazucar" to PackageWarning.EXCESS_SUGARS,
    "excesograsassaturadas" to PackageWarning.EXCESS_SATURATED_FAT,
    "excesograsastotales" to PackageWarning.EXCESS_TOTAL_FAT,
    "excesocalorias" to PackageWarning.EXCESS_CALORIES,
    "contieneedulcorante" to PackageWarning.SWEETENERS,
    "contienecafeina" to PackageWarning.CAFFEINE,
    "exceptuadoley" to PackageWarning.LAW_EXEMPT,
    "noalcanzadoley" to PackageWarning.LAW_NOT_COVERED,
)
