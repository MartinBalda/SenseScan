package com.sensescan.guidance.content

private const val SCHEME_PREFIX = "otpauth"
private const val SETUP_SCHEME = "$SCHEME_PREFIX://"
private const val EXPORT_SCHEME = "$SCHEME_PREFIX-migration://"
private val SETUP_TYPES = setOf("totp", "hotp")

/**
 * Parses a two-step verification setup code, `otpauth://TYPE/LABEL?PARAMETERS` (the Key URI format
 * used by Google Authenticator and compatible apps), into a [ScannedContent.TwoFactorSetup], or null
 * when [text] is not one. TYPE is `totp` or `hotp`, in any case. LABEL is `Issuer:account` or
 * `account`, percent-encoded; the `issuer` parameter wins over the label's prefix. The secret key is
 * deliberately not read here -- see [twoFactorSecretOf]. Never throws on malformed text.
 */
fun parseTwoFactorSetup(text: String): ScannedContent.TwoFactorSetup? {
    val (label, parameters) = setupParts(text) ?: return null
    val decodedLabel = percentDecodeOrNull(label) ?: label
    val labelIssuer = if (':' in decodedLabel) decodedLabel.substringBefore(':') else null
    val account = if (':' in decodedLabel) decodedLabel.substringAfter(':') else decodedLabel
    val issuer = parameters["issuer"]?.let { percentDecodeOrNull(it) ?: it }?.takeIf { it.isNotBlank() } ?: labelIssuer
    return ScannedContent.TwoFactorSetup(
        issuer = capped(issuer),
        account = capped(account),
        hasSecret = !parameters["secret"].isNullOrBlank(),
    )
}

/**
 * The secret key of a two-step verification setup code, or null when [text] is not one or has no
 * secret. This is the only place the secret is ever read out of a scanned code: no mapping,
 * screen, speech, Copy or log path may call it. It exists only for an explicit "Show secret key" tap.
 */
fun twoFactorSecretOf(text: String): String? =
    setupParts(text)?.second?.get("secret")?.let { percentDecodeOrNull(it) ?: it }?.trim()?.takeIf { it.isNotEmpty() }

/** A Google Authenticator export (`otpauth-migration://`, any case), or null. Nothing of it is read. */
fun parseTwoFactorExport(text: String): ScannedContent.TwoFactorExport? =
    ScannedContent.TwoFactorExport.takeIf { text.trim().startsWith(EXPORT_SCHEME, ignoreCase = true) }

/** The raw label and the raw query parameters (first value wins) of an `otpauth://` text, or null. */
private fun setupParts(text: String): Pair<String, Map<String, String>>? {
    val trimmed = text.trim()
    if (!trimmed.startsWith(SETUP_SCHEME, ignoreCase = true)) return null
    val rest = trimmed.substring(SETUP_SCHEME.length)
    val type = rest.substringBefore('/', missingDelimiterValue = "")
    if (type.lowercase() !in SETUP_TYPES) return null
    val path = rest.substringAfter('/')
    val label = path.substringBefore('?')
    val query = if ('?' in path) path.substringAfter('?') else ""
    val parameters = LinkedHashMap<String, String>()
    for (pair in query.split('&')) {
        if (pair.isEmpty()) continue
        val key = pair.substringBefore('=').lowercase()
        parameters.getOrPut(key) { pair.substringAfter('=', missingDelimiterValue = "") }
    }
    return label to parameters
}

/**
 * [parseTwoFactorSetup] or [parseTwoFactorExport], for the decoders' parser chains. Any other text with
 * an `otpauth` scheme is still a two-step code that names nothing and offers no secret, so a malformed
 * one never reaches plain text with its secret key.
 */
fun parseTwoFactorContent(text: String): ScannedContent? = parseTwoFactorSetup(text) ?: parseTwoFactorExport(text)
    ?: ScannedContent.TwoFactorSetup(issuer = null, account = null, hasSecret = false).takeIf { looksLikeTwoFactorCode(text) }

/**
 * True for any text with an `otpauth` scheme, read or not, so diagnostics treat even a malformed
 * one as private: it may still carry a secret key.
 */
fun looksLikeTwoFactorCode(text: String): Boolean = text.trim().startsWith(SCHEME_PREFIX, ignoreCase = true)
