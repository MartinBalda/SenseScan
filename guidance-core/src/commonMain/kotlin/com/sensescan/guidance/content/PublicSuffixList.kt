package com.sensescan.guidance.content

/**
 * The Public Suffix List rules parsed out of the bundled resource, already reduced to
 * exactly what [registrableDomainOf] needs: every label of every rule already
 * normalised to ASCII/punycode through [idnToAsciiOrNull] and lowercased (see [asciiJoin]),
 * so matching a query host is never more than a set lookup per candidate suffix
 * length -- no per-scan IDN conversion of the whole list, only of the query host's own
 * (usually few) labels.
 *
 * ICANN and PRIVATE rules are merged into the same three sets, exactly as a browser
 * treats them (the feature's own scope note): nothing here distinguishes which section
 * a rule came from, only its shape --
 * - [exact]: a normal rule, its full label sequence joined by '.' (`"com"`, `"com.ar"`, `"github.io"`).
 * - [wildcardSuffixes]: a `*.` rule with the leading wildcard label dropped (`"ck"` for `"*.ck"`).
 * - [exceptions]: a `!` rule with the leading `!` dropped, its full label sequence (`"www.ck"` for `"!www.ck"`).
 *
 * [loaded] is false when the resource itself could not be read at all (missing from
 * the bundle, or an I/O failure while reading it) -- as opposed to simply loading
 * an empty or comment-only file, which would leave the three sets empty but [loaded]
 * true. [registrableDomainOf] treats `loaded == false` as "never guess": it returns
 * null for every host rather than falling back to the implicit default rule, since
 * that fallback alone would silently mis-classify any real multi-label suffix (a
 * `co.uk`, a `com.ar`) it has no way to know about.
 */
internal data class PslRules(
    val exact: Set<String>,
    val wildcardSuffixes: Set<String>,
    val exceptions: Set<String>,
    val loaded: Boolean,
)

internal val EMPTY_UNLOADED_RULES = PslRules(emptySet(), emptySet(), emptySet(), loaded = false)

/**
 * The rules loaded once, lazily, from the real bundled resource -- [kotlin.Lazy]'s
 * default `SYNCHRONIZED` mode makes this safe under concurrent scans without any
 * explicit locking here, and every later [registrableDomainOf] call after the first is
 * just the set lookups in [registrableDomainOf] (rules, host), no re-parsing.
 */
private val defaultRules: PslRules by lazy { loadBundledPslRules() }

/**
 * Reads `public_suffix_list.dat` from where the platform bundles it and parses it with
 * [pslRulesOf], or returns [EMPTY_UNLOADED_RULES] when it cannot be read at all.
 */
internal expect fun loadBundledPslRules(): PslRules

/**
 * Parses the Public Suffix List text in [lines]. Comment lines (`//`) and blank lines are
 * skipped. A line whose labels fail ASCII normalisation (see [asciiJoin]) is skipped rather
 * than aborting the whole parse -- one malformed line must never take down every other rule
 * in the file.
 */
internal fun pslRulesOf(lines: Sequence<String>): PslRules {
    val exact = mutableSetOf<String>()
    val wildcardSuffixes = mutableSetOf<String>()
    val exceptions = mutableSetOf<String>()
    for (rawLine in lines) {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("//")) continue
        when {
            line.startsWith("!") -> asciiJoin(line.substring(1))?.let(exceptions::add)
            line.startsWith("*.") -> asciiJoin(line.substring(2))?.let(wildcardSuffixes::add)
            else -> asciiJoin(line)?.let(exact::add)
        }
    }
    return PslRules(exact, wildcardSuffixes, exceptions, loaded = true)
}

/**
 * [label] converted to ASCII the way IDNA 2003 `ToASCII` does with unassigned code points
 * allowed (nameprep, then punycode with the `xn--` prefix), or null when the label is not
 * valid under IDNA -- a prohibited code point, or a result longer than 63 characters.
 */
internal expect fun idnToAsciiOrNull(label: String): String?

/**
 * [domain]'s labels, each normalised to ASCII/punycode via [idnToAsciiOrNull] (null for
 * a label that is not valid under IDNA -- a prohibited code point, for instance) and
 * lowercased, joined back with '.'; null when [domain] has no labels or any of them fails
 * normalisation, so a malformed rule line or an unparseable query host is skipped rather
 * than guessed at.
 */
private fun asciiJoin(domain: String): String? {
    val labels = domain.split('.')
    if (labels.isEmpty() || labels.any { it.isEmpty() }) return null
    val ascii = ArrayList<String>(labels.size)
    for (label in labels) {
        val normalised = idnToAsciiOrNull(label) ?: return null
        ascii.add(normalised.lowercase())
    }
    return ascii.joinToString(".")
}

/**
 * The registrable domain of [host] -- the public suffix (the part nobody but a
 * registry controls) plus exactly one more label -- or null when [host] is an IP
 * literal, is itself a public suffix, is empty/invalid, or when the bundled list could
 * not be loaded at all (see [PslRules.loaded]'s KDoc: never guess without it).
 *
 * Uses the list loaded once from the real bundled resource; see the two-argument
 * overload below for the version a test can point at an injected [PslRules] instead
 * (through [pslRulesOf]), used both for the missing-resource fallback and for the
 * "listed rule only" query [linkWarningsOf] uses to detect an embedded domain.
 */
fun registrableDomainOf(host: String): String? = registrableDomainOf(host, defaultRules)

/**
 * Parses the bundled list now, if it is not parsed yet. Scanners call it from a
 * background thread when they start, so the first link a user scans is not the moment
 * the list is read and parsed on the thread that announces it (measured at about 40 ms
 * on a desktop JVM, several times that on a low-end phone).
 */
fun warmUpPublicSuffixList() {
    defaultRules
}

/**
 * [registrableDomainOf] against the default list, with [allowImplicitDefault] false --
 * what [linkWarningDetailsOf] asks of the labels *before* a link's own registrable
 * domain, to tell an actually embedded domain (`mercadopago.com.ar`, under the listed
 * `com.ar` rule) from a label sequence that merely happens to end in something that
 * looks like a TLD but is not one the list actually lists.
 */
internal fun listedRegistrableDomainOf(host: String): String? = registrableDomainOf(host, defaultRules, allowImplicitDefault = false)

/**
 * [registrableDomainOf] against an explicit [rules] set rather than the lazily-loaded
 * default -- what a test uses to exercise the missing-resource fallback, and what
 * [linkWarningsOf] uses (with [allowImplicitDefault] false) to ask "is there a
 * registrable domain here under a rule the list actually lists", without the implicit
 * default rule inventing one out of an unlisted label that merely looks like a TLD.
 *
 * Implements the Public Suffix List algorithm (see https://publicsuffix.org/list/):
 * for each candidate suffix length from 1 label up to the whole host, the candidate
 * matches an exception rule, a normal rule, or a `*.`-wildcard rule (whose fixed part
 * is the candidate's labels minus its own leftmost one). An exception match always
 * wins over every other match, at whatever length it occurs, and demotes the public
 * suffix to one label shorter than the exception rule itself (removing the exception
 * rule's own leftmost label, per the algorithm's step 5) -- this is what makes
 * `www.ck` a registrable domain in its own right despite `*.ck` otherwise treating any
 * two-label `*.ck` host as a bare public suffix. Failing that, the longest matching
 * normal-or-wildcard rule wins. Failing that too, [allowImplicitDefault] decides
 * whether the last label alone is treated as the (unlisted) public suffix.
 *
 * The returned value is a suffix of [host] itself -- lowercased, but otherwise exactly
 * as [host] was given (Unicode stays Unicode, punycode stays punycode, never decoded
 * or re-encoded) -- never a re-serialisation through the ASCII form used only for
 * matching against [rules].
 */
internal fun registrableDomainOf(host: String, rules: PslRules, allowImplicitDefault: Boolean = true): String? {
    if (!rules.loaded) return null

    val lowerHost = host.trim().lowercase()
    if (lowerHost.isEmpty()) return null
    if (lowerHost.startsWith("[") || looksLikeIpv4Literal(lowerHost)) return null

    val hostLabels = lowerHost.split('.')
    if (hostLabels.any { it.isEmpty() }) return null

    val asciiLabels = ArrayList<String>(hostLabels.size)
    for (label in hostLabels) {
        val normalised = idnToAsciiOrNull(label) ?: return null
        asciiLabels.add(normalised.lowercase())
    }
    val labelCount = asciiLabels.size

    var bestExplicitLength = -1
    var exceptionLength = -1
    for (length in 1..labelCount) {
        val suffixLabels = asciiLabels.subList(labelCount - length, labelCount)
        val suffixJoined = suffixLabels.joinToString(".")

        if (rules.exceptions.contains(suffixJoined)) exceptionLength = length
        if (rules.exact.contains(suffixJoined) && length > bestExplicitLength) bestExplicitLength = length

        if (length >= 2) {
            val fixedPart = suffixLabels.subList(1, length).joinToString(".")
            if (rules.wildcardSuffixes.contains(fixedPart) && length > bestExplicitLength) bestExplicitLength = length
        }
    }

    val suffixLength = when {
        exceptionLength != -1 -> exceptionLength - 1
        bestExplicitLength != -1 -> bestExplicitLength
        allowImplicitDefault -> 1
        else -> return null
    }

    if (suffixLength >= labelCount) return null
    return hostLabels.subList(labelCount - suffixLength - 1, labelCount).joinToString(".")
}
