package com.sensescan.guidance.content

/**
 * A reason a link is worth a second look before it is ever opened. Announced by name
 * on the "Open link" confirmation (`:ui-android`'s `ContentActions`), never
 * acted on by itself -- see the feature's "announce first, act never" constraint.
 *
 * [EMBEDDED_DOMAIN] and [LOOKALIKE_BRAND] are the odd ones out: every other warning is
 * self-contained (its sentence needs no data beyond its own name), while these two name
 * something [linkWarningDetailsOf] found -- the embedded domain (`"mercadopago.com.ar"`)
 * and the brand a look-alike domain imitates (`"Mercado Pago"`), respectively. See
 * [LinkWarningDetails].
 */
enum class LinkWarning { NOT_HTTPS, IP_ADDRESS, PUNYCODE, USER_INFO, UNUSUAL_PORT, EMBEDDED_DOMAIN, LOOKALIKE_BRAND }

/** One dot-separated label of a host a WHATWG-compliant browser parses as a number:
 *  plain decimal digits (also covers an octal label such as `0177`, which uses the same
 *  character set) or a `0x`/`0X` hexadecimal prefix. */
private val NUMERIC_HOST_LABEL = Regex("""^(?:0[xX][0-9a-fA-F]+|\d+)$""")

/**
 * True when every label of [host] looks like a number in one of the notations a
 * browser's URL parser accepts as an IPv4 literal instead of a domain name: a bare
 * decimal or hexadecimal number with no dots at all (`3232235777`, `0x7f000001`), a
 * dotted form with fewer than four labels (`127.1`), or a dotted form where any label
 * is hexadecimal or octal-with-a-leading-zero (`0x7f.0.0.1`, `0177.0.0.1`) alongside the
 * plain four-decimal-label form. A normal name such as `example.com` or
 * `1password.com` never matches, since at least one of its labels ("com", "example",
 * "1password") is neither all-digit nor hex-prefixed. The value itself is never
 * range-checked (an octet over 255 still matches): this is a warning heuristic, not a
 * validator.
 */
internal fun looksLikeIpv4Literal(host: String): Boolean {
    val labels = host.split('.')
    if (labels.size > 4 || labels.any(String::isEmpty)) return false
    return labels.all(NUMERIC_HOST_LABEL::matches)
}

/**
 * [linkWarningDetailsOf]'s warnings alone -- kept for every existing caller that only
 * ever wanted the set, never the embedded-domain text.
 */
fun linkWarningsOf(url: String): Set<LinkWarning> = linkWarningDetailsOf(url).warnings

/**
 * [linkWarningsOf], plus the two pieces of data its two "named" warnings need to word
 * their sentence: the domain name [LinkWarning.EMBEDDED_DOMAIN] found ([embeddedDomain],
 * null unless that warning fired), and the brand display name [LinkWarning.LOOKALIKE_BRAND]
 * found ([lookalikeBrand], null unless that warning fired). Carrying these alongside
 * [warnings] is what lets the wording ("Its name includes another domain, %1$s, before
 * the real one." / "Its name looks like %1$s, but it is not its official site.") name
 * what it found without a caller re-deriving it from the host a second time.
 */
data class LinkWarningDetails(
    val warnings: Set<LinkWarning>,
    val embeddedDomain: String? = null,
    val lookalikeBrand: String? = null,
)

/**
 * [baseLinkWarningsOf] plus [LinkWarning.EMBEDDED_DOMAIN] and [LinkWarning.LOOKALIKE_BRAND].
 *
 * [LinkWarning.LOOKALIKE_BRAND] is checked first, against [host]'s own registrable
 * domain (see [lookalikeBrandOf]), whenever one exists at all -- unlike the embedded-domain
 * check below, this one needs no label *before* the registrable domain: `mercadopag0.com`
 * has nothing before its own registrable domain and must still be flagged.
 *
 * [LinkWarning.EMBEDDED_DOMAIN] then checks [host]'s labels *before* its own
 * [registrableDomainOf] -- e.g. `mercadopago`, `com`, `ar` for
 * `mercadopago.com.ar.example.net` -- are themselves checked for a registrable domain,
 * but only under a rule the list actually *lists* (see [registrableDomainOf]'s
 * `allowImplicitDefault = false`, exposed here as [listedRegistrableDomainOf]): an
 * unlisted label that merely looks like a TLD (`www.example`'s "example") must never
 * be promoted into a fake embedded domain just because nothing rules it out.
 *
 * This is also why a bare label with nothing before it (`news.bbc.co.uk`'s "news",
 * even on the day `.news` becomes a real gTLD) is never flagged: [listedRegistrableDomainOf]
 * itself refuses to call a bare public suffix, with no label before it, a "domain".
 */
fun linkWarningDetailsOf(url: String): LinkWarningDetails {
    val baseWarnings = baseLinkWarningsOf(url)
    val host = linkHostOf(url) ?: return LinkWarningDetails(baseWarnings)

    val registrableDomain = registrableDomainOf(host) ?: return LinkWarningDetails(baseWarnings)

    val lookalikeBrand = lookalikeBrandOf(registrableDomain)
    val warnings = if (lookalikeBrand != null) baseWarnings + LinkWarning.LOOKALIKE_BRAND else baseWarnings

    if (registrableDomain == host) return LinkWarningDetails(warnings, lookalikeBrand = lookalikeBrand?.displayName)

    val hostLabels = host.split('.')
    val prefixLabels = hostLabels.dropLast(registrableDomain.split('.').size)
    if (prefixLabels.isEmpty()) return LinkWarningDetails(warnings, lookalikeBrand = lookalikeBrand?.displayName)

    val embeddedDomain = listedRegistrableDomainOf(prefixLabels.joinToString("."))
        ?: return LinkWarningDetails(warnings, lookalikeBrand = lookalikeBrand?.displayName)
    if (!looksLikeImitatedDomain(embeddedDomain)) return LinkWarningDetails(warnings, lookalikeBrand = lookalikeBrand?.displayName)
    return LinkWarningDetails(warnings + LinkWarning.EMBEDDED_DOMAIN, embeddedDomain, lookalikeBrand?.displayName)
}

/**
 * Classic generic top-level domains, the ones a look-alike prefix imitates.
 */
private val CLASSIC_TLDS = setOf("com", "net", "org", "edu", "gov", "mil", "int", "info", "biz")

/**
 * Whether an embedded [domain] has the shape an attacker plants to look like a real
 * site: a multi-label suffix (`com.ar`, `co.uk`), a two-letter country code, or a
 * classic generic TLD. Keeps `mercadopago.com.ar` and `example.com` flagged while an
 * ordinary subdomain ending in one of the hundreds of newer gTLDs (`shop.app`,
 * `api.dev`, `www.news`) is not, since warning about legitimate sites makes users stop
 * trusting the warning.
 */
private fun looksLikeImitatedDomain(domain: String): Boolean {
    val suffixLabels = domain.split('.').drop(1)
    val tld = suffixLabels.lastOrNull() ?: return false
    return suffixLabels.size >= 2 || tld.length == 2 || tld in CLASSIC_TLDS
}

/**
 * Warns about [url] the way [linkHostOf] sees it: the exact same backslash
 * normalisation, the exact same "only after the last '@'" user-info rule, and the
 * exact host [linkHostOf] itself returns -- so a warning is never computed against a
 * different destination than the one already announced as "the real domain". Returns
 * an empty set for anything [linkHostOf] does not recognise as a link at all.
 */
private fun baseLinkWarningsOf(url: String): Set<LinkWarning> {
    val host = linkHostOf(url) ?: return emptySet()
    val warnings = mutableSetOf<LinkWarning>()

    val normalized = url.replace('\\', '/')
    val schemeEnd = normalized.indexOf("://")
    val scheme = normalized.substring(0, schemeEnd).lowercase()
    if (scheme == "http") warnings += LinkWarning.NOT_HTTPS

    val afterScheme = normalized.substring(schemeEnd + 3)
    val authorityEnd = afterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
        .let { if (it == -1) afterScheme.length else it }
    val authority = afterScheme.substring(0, authorityEnd)
    if (authority.contains('@')) warnings += LinkWarning.USER_INFO

    val hostAndPort = authority.substringAfterLast('@')
    val port = portOf(hostAndPort)
    if (port != null && port != 80 && port != 443) warnings += LinkWarning.UNUSUAL_PORT

    if (host.startsWith("[") || looksLikeIpv4Literal(host)) warnings += LinkWarning.IP_ADDRESS
    val labels = host.removePrefix("[").removeSuffix("]").split('.')
    if (labels.any { it.startsWith("xn--") }) warnings += LinkWarning.PUNYCODE

    return warnings
}

/** The explicit port in a `host:port` or `[ipv6]:port` authority part, or null when there is none. */
private fun portOf(hostAndPort: String): Int? {
    if (hostAndPort.startsWith("[")) {
        val closing = hostAndPort.indexOf(']')
        if (closing == -1 || closing + 1 >= hostAndPort.length || hostAndPort[closing + 1] != ':') return null
        return hostAndPort.substring(closing + 2).toIntOrNull()
    }
    val colon = hostAndPort.lastIndexOf(':')
    if (colon == -1) return null
    val maybePort = hostAndPort.substring(colon + 1)
    return maybePort.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toIntOrNull()
}
