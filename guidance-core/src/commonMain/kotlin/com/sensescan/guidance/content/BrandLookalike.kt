package com.sensescan.guidance.content

/**
 * One brand from the feature document's "Brand data" table -- the table *is* the
 * source of truth; this file only encodes it as data, never adds, drops or edits a
 * brand or a domain beyond what that table (and its recorded sources) already says.
 *
 * [officialDomains] are compared verbatim (already lowercase, exactly as
 * [registrableDomainOf] would return them) against a link's own registrable domain: a
 * domain official for *any* brand in [BRANDS] is never flagged, even when its first
 * label also happens to match another brand's token (see [lookalikeBrandOf]).
 *
 * [strongTokens] are used by all three matching rules (a), (b) and (c). [exactOnlyTokens]
 * are brand names that are also an ordinary word or a name fragment other companies
 * legitimately contain (`galicia`, `macro`, `apple`, `bbva`, `bna`, `afip`, `anses`,
 * `uala`) -- too generic to risk a partial, fuzzy or hyphen-part match, so they are only
 * ever compared for a *whole* folded label under rule (a) (see [allTokens] vs.
 * [strongTokens]'s separate use in [lookalikeBrandOf]'s rules (b) and (c)).
 */
internal data class Brand(
    val displayName: String,
    val officialDomains: Set<String>,
    val strongTokens: Set<String> = emptySet(),
    val exactOnlyTokens: Set<String> = emptySet(),
) {
    /** Every token this brand can be matched against under rule (a): strong and exact-only together. */
    val allTokens: Set<String> get() = strongTokens + exactOnlyTokens
}

/**
 * The bundled look-alike brand table, transcribed from researched sources: brands, official
 * domains, tokens and the strong/exact-only split. Do not add, remove or "improve" an entry
 * without checking the brand's own published domains first.
 */
internal val BRANDS: List<Brand> = listOf(
    Brand(
        displayName = "Mercado Pago",
        officialDomains = setOf("mercadopago.com.ar", "mercadopago.com"),
        strongTokens = setOf("mercadopago"),
    ),
    Brand(
        displayName = "Mercado Libre",
        officialDomains = setOf("mercadolibre.com.ar", "mercadolibre.com"),
        strongTokens = setOf("mercadolibre"),
    ),
    Brand(
        displayName = "PayPal",
        officialDomains = setOf("paypal.com", "paypal.me"),
        strongTokens = setOf("paypal"),
    ),
    Brand(
        displayName = "Ualá",
        officialDomains = setOf("uala.com.ar", "ualabis.com.ar"),
        exactOnlyTokens = setOf("uala"),
    ),
    Brand(
        displayName = "Naranja X",
        officialDomains = setOf("naranjax.com"),
        strongTokens = setOf("naranjax"),
    ),
    Brand(
        displayName = "Banco Galicia",
        officialDomains = setOf("galicia.ar", "bancogalicia.com.ar", "galiciamas.com.ar"),
        strongTokens = setOf("bancogalicia"),
        exactOnlyTokens = setOf("galicia"),
    ),
    Brand(
        displayName = "Santander",
        officialDomains = setOf("santander.com.ar"),
        strongTokens = setOf("santander"),
    ),
    Brand(
        displayName = "BBVA",
        officialDomains = setOf("bbva.com.ar"),
        exactOnlyTokens = setOf("bbva"),
    ),
    Brand(
        displayName = "Banco Macro",
        officialDomains = setOf("macro.com.ar"),
        strongTokens = setOf("bancomacro"),
        exactOnlyTokens = setOf("macro"),
    ),
    Brand(
        displayName = "Banco Nación",
        officialDomains = setOf("bna.com.ar"),
        strongTokens = setOf("bancanacion", "bancodelanacion"),
        exactOnlyTokens = setOf("bna"),
    ),
    Brand(
        displayName = "Banco Provincia",
        officialDomains = setOf("bancoprovincia.com.ar"),
        strongTokens = setOf("bancoprovincia"),
    ),
    Brand(
        displayName = "Brubank",
        officialDomains = setOf("brubank.com"),
        strongTokens = setOf("brubank"),
    ),
    Brand(
        displayName = "ARCA (ex AFIP)",
        officialDomains = setOf("afip.gob.ar"),
        exactOnlyTokens = setOf("afip"),
    ),
    Brand(
        displayName = "ANSES",
        officialDomains = setOf("anses.gob.ar"),
        exactOnlyTokens = setOf("anses"),
    ),
    Brand(
        displayName = "Mi Argentina",
        officialDomains = setOf("argentina.gob.ar"),
        strongTokens = setOf("miargentina"),
    ),
    Brand(
        displayName = "Google",
        officialDomains = setOf("google.com", "google.com.ar"),
        strongTokens = setOf("google"),
    ),
    Brand(
        displayName = "WhatsApp",
        officialDomains = setOf("whatsapp.com", "wa.me"),
        strongTokens = setOf("whatsapp"),
    ),
    Brand(
        displayName = "Netflix",
        officialDomains = setOf("netflix.com"),
        strongTokens = setOf("netflix"),
    ),
    Brand(
        displayName = "Apple",
        officialDomains = setOf("apple.com", "icloud.com"),
        exactOnlyTokens = setOf("apple"),
    ),
    Brand(
        displayName = "Microsoft",
        officialDomains = setOf("microsoft.com", "live.com", "outlook.com", "office.com"),
        strongTokens = setOf("microsoft"),
    ),
    // Social networks and messaging, same rules as the entries above.
    Brand(
        displayName = "Telegram",
        officialDomains = setOf("telegram.org", "t.me", "telegram.me"),
        exactOnlyTokens = setOf("telegram"),
    ),
    Brand(
        displayName = "Instagram",
        officialDomains = setOf("instagram.com", "instagr.am"),
        strongTokens = setOf("instagram"),
    ),
    Brand(
        displayName = "Facebook",
        officialDomains = setOf("facebook.com", "fb.com", "fb.me", "fb.watch"),
        strongTokens = setOf("facebook"),
    ),
    Brand(
        displayName = "TikTok",
        officialDomains = setOf("tiktok.com"),
        strongTokens = setOf("tiktok"),
    ),
    Brand(
        displayName = "X",
        officialDomains = setOf("x.com", "twitter.com", "t.co"),
        exactOnlyTokens = setOf("twitter"),
    ),
    Brand(
        displayName = "LinkedIn",
        officialDomains = setOf("linkedin.com", "lnkd.in"),
        strongTokens = setOf("linkedin"),
    ),
    Brand(
        displayName = "YouTube",
        officialDomains = setOf("youtube.com", "youtu.be"),
        strongTokens = setOf("youtube"),
    ),
)

/**
 * Multi-character confusable substitutions, applied together with the single-character
 * table below, repeatedly, until the label stops changing -- `rn` folds to a single `m`,
 * `vv` to a single `w`, `cl` to a single `d`, each shortening the label by one character,
 * exactly the shape a look-alike registration actually uses (`rnicrosoft.com`, not `rn`
 * sitting next to an already-correct `m`). The repetition matters: the single-character
 * table can produce one of these pairs (`c1` becomes `cl`, then `d`).
 */
private val MULTI_CHAR_CONFUSABLES: List<Pair<String, String>> = listOf(
    "rn" to "m",
    "vv" to "w",
    "cl" to "d",
)

/** Single-character digit-for-letter confusable substitutions, the classic leet-speak set. */
private val SINGLE_CHAR_CONFUSABLES: Map<Char, Char> = mapOf(
    '0' to 'o',
    '1' to 'l',
    '3' to 'e',
    '4' to 'a',
    '5' to 's',
    '7' to 't',
)

/**
 * [label] lowercased, then folded through [MULTI_CHAR_CONFUSABLES] and
 * [SINGLE_CHAR_CONFUSABLES] -- `mercadopag0` becomes `mercadopago`, `rnicrosoft`
 * becomes `microsoft`, `g00gle` becomes `google`. Hyphens are never touched: rule (c)
 * in [lookalikeBrandOf] needs them intact to split a label into its hyphen-joined
 * parts. Out of scope beyond this ASCII table (see the feature document): no Unicode
 * confusable skeleton, since punycode is already warned about on its own
 * ([LinkWarning.PUNYCODE]).
 */
internal fun foldConfusables(label: String): String {
    // Repeated until nothing changes: a single-character fold can create a multi-character
    // one ("c1" -> "cl" -> "d"), so no fixed order of the two passes is enough.
    var folded = label.lowercase()
    while (true) {
        var next = folded
        for ((from, to) in MULTI_CHAR_CONFUSABLES) next = next.replace(from, to)
        next = next.map { SINGLE_CHAR_CONFUSABLES[it] ?: it }.joinToString(separator = "")
        if (next == folded) return folded
        folded = next
    }
}

/**
 * Whether [a] and [b] differ by at most one single-character insertion, deletion or
 * substitution -- plain Levenshtein distance <= 1, not Damerau (a transposition, e.g.
 * swapping two adjacent letters, counts as two plain edits here, not one). The feature
 * document leaves this an open choice ("Damerau- or plain Levenshtein distance 1");
 * plain Levenshtein is picked because every acceptance example (`mercadopaago`, an
 * insertion; `mercadpago`, a deletion; `santandeer`, an insertion) is already an
 * insertion/deletion/substitution, and the simpler definition is easier to audit than
 * one that also special-cases adjacent transpositions.
 *
 * Runs in O(min(a.length, b.length)) with no full edit-distance matrix: two strings
 * whose lengths differ by more than one can never be within one edit of each other, and
 * once a single edit has been spent, every following character must match exactly.
 */
internal fun isWithinOneEdit(a: String, b: String): Boolean {
    if (a == b) return true
    if (kotlin.math.abs(a.length - b.length) > 1) return false

    val (shorter, longer) = if (a.length <= b.length) a to b else b to a
    var shortIndex = 0
    var longIndex = 0
    var alreadyEdited = false
    val sameLength = shorter.length == longer.length

    while (shortIndex < shorter.length && longIndex < longer.length) {
        if (shorter[shortIndex] == longer[longIndex]) {
            shortIndex++
            longIndex++
            continue
        }
        if (alreadyEdited) return false
        alreadyEdited = true
        if (sameLength) shortIndex++
        longIndex++
    }
    return true
}

/**
 * Rule (c): [foldedLabel] split on `-` contains a whole part equal to one of
 * [strongTokens] of at least 5 characters -- covers both the "starts with" shape
 * (`mercadopago-pagos`) and the "ends with" shape (`seguridad-bancogalicia`) the same
 * way, since both are just "one of the hyphen-separated parts equals the token";
 * a label with no hyphen at all never matches here (`googleplex` contains `google`
 * only as an un-hyphenated prefix, which rule (c) deliberately leaves to rule (b)'s
 * edit-distance check instead -- and `googleplex` is not within one edit of `google`
 * either, so it is never flagged; see the acceptance test asserting exactly that).
 */
private fun matchesHyphenPart(foldedLabel: String, strongTokens: Set<String>): Boolean {
    val parts = foldedLabel.split('-')
    if (parts.size < 2) return false
    return strongTokens.any { token -> token.length >= 5 && parts.contains(token) }
}

/**
 * The brand [registrableDomain]'s first label (the label right before the public
 * suffix) looks like without [registrableDomain] actually being one of that brand's own
 * [Brand.officialDomains] -- or null when no brand matches, or when [registrableDomain]
 * is official for *any* brand in [BRANDS] (checked first, before any token comparison,
 * so a domain official for one brand is never flagged just because its label also
 * resembles a different brand's token -- there is no such case in the current table,
 * but the check is brand-agnostic on purpose so adding a brand later can never silently
 * introduce one).
 *
 * Matches by the three rules in the feature document's Scope, in that fixed order,
 * (a) then (b) then (c), checked across the *whole* table at each rule before moving to
 * the next: a rule-(a) exact-token match for a brand later in [BRANDS] is preferred
 * over a rule-(c) hyphen-part match for a brand earlier in it, since an exact token
 * match is the strongest signal regardless of which brand it belongs to. This is the
 * deterministic tie-break the feature document asks this file to decide and document,
 * for the (currently hypothetical) case of a label matching more than one brand.
 *
 * - (a): [foldConfusables] of the first label equals any token, strong or exact-only.
 * - (b): [isWithinOneEdit] of the folded label and a *strong* token of at least 6 characters.
 * - (c): [matchesHyphenPart] against the brand's strong tokens.
 *
 * Never called with an IP literal or a host with no registrable domain at all: those
 * never reach here, since [linkWarningDetailsOf] only calls this once [registrableDomainOf]
 * has already returned non-null for the link's host.
 */
internal fun lookalikeBrandOf(registrableDomain: String): Brand? {
    val domain = registrableDomain.lowercase()
    if (BRANDS.any { domain in it.officialDomains }) return null

    val firstLabel = domain.split('.').firstOrNull() ?: return null
    val folded = foldConfusables(firstLabel)

    BRANDS.firstOrNull { brand -> brand.allTokens.any { token -> token == folded } }
        ?.let { return it }
    BRANDS.firstOrNull { brand -> brand.strongTokens.any { token -> token.length >= 6 && isWithinOneEdit(folded, token) } }
        ?.let { return it }
    BRANDS.firstOrNull { brand -> matchesHyphenPart(folded, brand.strongTokens) }
        ?.let { return it }
    return null
}
