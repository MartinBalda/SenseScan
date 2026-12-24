package com.sensescan.guidance.content

/**
 * Parses a GS1 Digital Link URL -- `https://<any resolver>/01/<GTIN>/10/<batch>/21/<serial>?17=<expiry>`
 * -- into a [ScannedContent.Gs1Product], or null on any doubt. *Which* resolver host is
 * irrelevant (GS1 Digital Link is host-agnostic by design); only the path and query
 * matter. A host must still be present, though: `https:///01/<gtin>` (no host at all)
 * is rejected, since [ScannedContent.Gs1Product.link] is later handed straight to
 * [linkHostOf] by `ContentActions.gs1LinkAsWebLink` for "Open link", and that
 * function's "always non-null when `link` is set" promise would otherwise be broken by
 * a link with no real host to announce.
 *
 * The path must contain `01/<gtin>` (8, 12, 13 or 14 digits, check digit verified;
 * normalised to 14 by left-padding zeros once validated), optionally followed by the
 * qualifiers `22/...`, `10/...`, `21/...` in that GS1 order, each percent-decoded and
 * validated against character set 82 at up to 20 characters. The query may carry `17=`
 * and `15=` (each six digits, the same date rules as [parseGs1ElementString]); any other
 * query key is ignored. Any unrecognised path segment where an AI is expected, or a
 * value that fails its own validation, rejects the whole link -- the caller falls back
 * to plain text.
 *
 * [ScannedContent.Gs1Product.link] is set to the original [url] unchanged, so "Open in
 * browser" still opens exactly what was scanned.
 */
fun parseGs1DigitalLink(url: String, currentYear: Int): ScannedContent.Gs1Product? {
    val schemeEnd = url.indexOf("://")
    if (schemeEnd <= 0) return null
    val scheme = url.substring(0, schemeEnd).lowercase()
    if (scheme != "http" && scheme != "https") return null

    val afterScheme = url.substring(schemeEnd + 3)
    val pathStart = afterScheme.indexOf('/')
    if (pathStart == -1) return null
    // No real host: none at all ("https:///01/<gtin>"), or an authority that is only
    // user-info or only a port ("https://user@/...", "https://:8080/..."). The same host
    // rule as every other link, so a returned product always has one "Open link" can name.
    if (pathStart == 0 || linkHostOf(url) == null) return null
    val pathAndQuery = afterScheme.substring(pathStart)

    val queryIndex = pathAndQuery.indexOf('?')
    val path = if (queryIndex == -1) pathAndQuery else pathAndQuery.substring(0, queryIndex)
    val query = if (queryIndex == -1) null else pathAndQuery.substring(queryIndex + 1)

    val segments = path.split('/').filter { it.isNotEmpty() }
    val pathFields = parsePathSegments(segments) ?: return null

    val gtinRaw = pathFields.getValue("01")
    if (!isValidGtin(gtinRaw)) return null
    val gtin = gtinRaw.padStart(14, '0')

    val queryFields: Map<String, String> = if (query != null) parseQueryFields(query) ?: return null else emptyMap()

    val expiryRaw = queryFields["17"]
    val expiry = if (expiryRaw != null) gs1DateOf(expiryRaw, currentYear) ?: return null else null
    val bestBeforeRaw = queryFields["15"]
    val bestBefore = if (bestBeforeRaw != null) gs1DateOf(bestBeforeRaw, currentYear) ?: return null else null

    return ScannedContent.Gs1Product(
        gtin = gtin,
        expiry = expiry,
        bestBefore = bestBefore,
        batch = pathFields["10"],
        serial = pathFields["21"],
        link = url,
    )
}

/**
 * `01/<gtin>` followed by any of the qualifiers `22`, `10`, `21` in that strict GS1
 * order -- a qualifier repeated or given out of order is rejected, the same "any doubt
 * rejects" rule as [parseGs1ElementString]. `22` (consumer product variant) is
 * accepted and validated so its mere presence does not make an otherwise well-formed
 * link "unrecognised", but it has no place in [ScannedContent.Gs1Product] and is
 * simply not read back out of the returned map.
 */
private fun parsePathSegments(segments: List<String>): Map<String, String>? {
    if (segments.size < 2 || segments[0] != "01") return null
    val fields = mutableMapOf("01" to segments[1])

    var i = 2
    var lastRank = -1
    while (i < segments.size) {
        if (i + 1 >= segments.size) return null // an AI with no value after it
        val ai = segments[i]
        val rank = PATH_QUALIFIER_ORDER.indexOf(ai)
        if (rank == -1 || rank <= lastRank) return null // unknown AI, repeated, or out of order
        lastRank = rank
        val decoded = percentDecodeOrNull(segments[i + 1]) ?: return null
        if (!isValidGs1Field(decoded)) return null
        fields[ai] = decoded
        i += 2
    }
    return fields
}

/** `17=` and `15=` only; any other query key is ignored, per the feature's task. A
 *  repeated `17` or `15` is rejected rather than silently keeping one of the two. */
private fun parseQueryFields(query: String): Map<String, String>? {
    val fields = mutableMapOf<String, String>()
    for (pair in query.split('&')) {
        if (pair.isEmpty()) continue
        val eq = pair.indexOf('=')
        if (eq == -1) continue
        val key = pair.substring(0, eq)
        if (key != "17" && key != "15") continue
        val value = pair.substring(eq + 1)
        if (fields.put(key, value) != null) return null
    }
    return fields
}

private val PATH_QUALIFIER_ORDER = listOf("22", "10", "21")
