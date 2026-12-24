package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.capitalizedWord
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** The only host CIMA (AEMPS, Spain's official medicines database) is ever asked, and its leaflets linked, on. */
const val CIMA_HOST: String = "cima.aemps.es"

/** The registrable domain of [CIMA_HOST], named in the open-link confirmation. */
private const val CIMA_REGISTRABLE_DOMAIN = "aemps.es"

private const val CN_LENGTH = 6

/** The key space medicines use in the product cache, so a national code never collides with a barcode. */
fun medicineCacheKey(cn: String): String = "cn:$cn"

/**
 * The exact HTTPS request URL for the six digit national code [cn], or null when it is not six
 * ASCII digits: no request is ever built for anything else. Verified live:
 * `cn=677381` answers 200 with the medicine, an unknown code answers 204 with an empty body.
 */
fun cimaMedicineUrl(cn: String): String? {
    if (cn.length != CN_LENGTH || !cn.all { it in '0'..'9' }) return null
    return "https://$CIMA_HOST/cima/rest/medicamento?cn=$cn"
}

/**
 * True for a well-formed `https` address whose host is exactly [CIMA_HOST] (an optional numeric
 * port allowed) with no user part. Malformed addresses (a space or control character, a character
 * a URI never carries, a bad `%` escape) are refused, as `java.net.URI` refuses them.
 */
fun isCimaUrl(url: String): Boolean {
    if (!url.startsWith(HTTPS_PREFIX)) return false
    if (url.any { it.isWhitespace() || it.isISOControl() || it in NEVER_IN_URI }) return false
    if (!hasValidEscapes(url)) return false
    val fragmentStart = url.indexOf('#')
    if (fragmentStart >= 0 && url.indexOf('#', fragmentStart + 1) >= 0) return false
    val rest = url.substring(HTTPS_PREFIX.length)
    val authority = rest.substring(0, rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.takeIf { it >= 0 } ?: rest.length)
    if ('@' in authority) return false
    val port = authority.substringAfter(':', missingDelimiterValue = "")
    if (!port.all { it in '0'..'9' }) return false
    return authority.substringBefore(':') == CIMA_HOST
}

private fun hasValidEscapes(url: String): Boolean {
    var index = url.indexOf('%')
    while (index >= 0) {
        if (index + 2 > url.lastIndex) return false
        if (!url[index + 1].isHexDigit() || !url[index + 2].isHexDigit()) return false
        index = url.indexOf('%', index + 3)
    }
    return true
}

private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

/**
 * Turns one CIMA response for [cn] into one outcome, never a fabricated medicine.
 *
 * - **Found:** HTTP 200 with a JSON object that has a name. If it lists `presentaciones` and none
 *   has [cn], it is a different medicine and counts as not found.
 * - **Not found:** HTTP 204 (CIMA's answer for an unknown code).
 * - **Service unavailable:** any other status, a body that is not a JSON object, or no name.
 *
 * The patient leaflet is the `docs` entry of `tipo` 2; its `urlHtml` is preferred over its PDF
 * `url`, and only an address [isCimaUrl] accepts is kept (with its date), so a hostile or
 * mistaken address in the data can never become a link. Only a real JSON boolean `receta` says
 * whether a prescription is needed: a malformed value must never become "without prescription".
 */
fun parseMedicineResponse(httpStatus: Int, body: String, cn: String): ProductLookupResult {
    if (httpStatus == HTTP_NO_CONTENT) return ProductLookupResult.MedicineNotFound
    if (httpStatus != HTTP_OK) return ProductLookupResult.ServiceUnavailable
    val json = jsonObjectOrNull(body) ?: return ProductLookupResult.ServiceUnavailable
    val name = medicineDisplayName(json.trimmedText("nombre").orEmpty())
    if (name.isEmpty()) return ProductLookupResult.ServiceUnavailable
    if (!listsPresentation(json["presentaciones"] as? JsonArray, cn)) return ProductLookupResult.MedicineNotFound
    val leaflet = leafletOf(json["docs"] as? JsonArray)
    return ProductLookupResult.MedicineFound(
        name = name,
        laboratory = json.trimmedText("labtitular"),
        requiresPrescription = json["receta"].booleanOrNull(),
        leafletUrl = leaflet?.first,
        leafletDateMillis = leaflet?.second,
    )
}

/** True when there is no list to check, or [cn] is among its presentations. */
private fun listsPresentation(presentations: JsonArray?, cn: String): Boolean {
    if (presentations.isNullOrEmpty()) return true
    return presentations.any { (it as? JsonObject)?.trimmedText("cn") == cn }
}

/** The leaflet address (HTML preferred, else PDF) and its date, or null when none is linkable. */
private fun leafletOf(docs: JsonArray?): Pair<String, Long?>? {
    for (doc in docs.orEmpty()) {
        if (doc !is JsonObject || doc["tipo"].wholeNumberOrNull() != PATIENT_LEAFLET_TYPE) continue
        val url = listOf("urlHtml", "url").mapNotNull { doc.trimmedText(it) }.firstOrNull { isCimaUrl(it) } ?: continue
        return url to doc["fecha"].longOrNull()
    }
    return null
}

private fun JsonObject.trimmedText(key: String): String? = this[key].stringOrNull()?.trim()?.takeIf { it.isNotEmpty() }

/** The leaflet as a [ScannedContent.WebLink] for the open-link confirmation, or null unless it is a CIMA address. */
fun medicineLeafletLink(medicine: ProductLookupResult.MedicineFound): ScannedContent.WebLink? {
    val url = medicine.leafletUrl?.takeIf { isCimaUrl(it) } ?: return null
    return ScannedContent.WebLink(host = CIMA_HOST, secure = true, url = url, registrableDomain = CIMA_REGISTRABLE_DOMAIN)
}

/**
 * CIMA writes medicine names in capitals ("ENALAPRIL CINFA 10 mg COMPRIMIDOS"), which a screen
 * reader may spell out. The words before the first number (active ingredient, brand, laboratory)
 * get a capital letter each, also after `/`, `-` and `(`; everything from the first number on
 * (dose, units, form) is lower case, so "MG" becomes "mg"; [KEPT_UPPER_CASE] words stay as they
 * are. A name with no number is capitalized throughout.
 */
fun medicineDisplayName(raw: String): String {
    val words = raw.trim().split(WHITESPACE).filter { it.isNotEmpty() }
    val firstNumber = words.indexOfFirst { it.first().isDigit() }
    val headCount = if (firstNumber < 0) words.size else firstNumber
    val head = words.take(headCount).map { capitalizedWord(it, WORD_STARTERS) }
    val tail = words.drop(headCount).map { if (it in KEPT_UPPER_CASE) it else it.lowercase() }
    return (head + tail).joinToString(" ")
}

private const val HTTPS_PREFIX = "https://"

/** ASCII characters `java.net.URI` never accepts unescaped in an address. */
private const val NEVER_IN_URI = "\"<>\\^`{|}"
private val WHITESPACE = Regex("\\s+")
private const val HTTP_OK = 200
private const val HTTP_NO_CONTENT = 204
private const val PATIENT_LEAFLET_TYPE = 2
private const val WORD_STARTERS = "/-("

/** Words that are acronyms or unit symbols in capitals and stay so after the first number. */
private val KEPT_UPPER_CASE = setOf("EFG", "UI")
