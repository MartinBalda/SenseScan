package com.sensescan.guidance.result

import com.sensescan.guidance.content.LinkWarning
import com.sensescan.guidance.content.linkWarningDetailsOf
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage

/**
 * Every [linkWarningDetailsOf] warning for [url] with its sentence in [language], in the fixed
 * order it produces them. The single source of these sentences: the "Open link" confirmation,
 * the result details, the spoken result sentence and a host's scan warnings all read them from
 * here, so the wording can never drift between what is heard, shown and handed to a host.
 */
fun linkWarningsWithSentences(language: WordingLanguage, url: String): List<Pair<LinkWarning, String>> {
    val details = linkWarningDetailsOf(url)
    return details.warnings.map { warning ->
        warning to warningMessage(language, warning, details.embeddedDomain, details.lookalikeBrand)
    }
}

/** [linkWarningsWithSentences]'s sentences alone. */
fun linkWarningSentences(language: WordingLanguage, url: String): List<String> =
    linkWarningsWithSentences(language, url).map { it.second }

/**
 * The catalog key of [warning]'s sentence. [LinkWarning.EMBEDDED_DOMAIN] and
 * [LinkWarning.LOOKALIKE_BRAND]'s sentences each take a `%1$s` argument (the domain name, the
 * brand display name), unlike every other warning; use [warningMessage] for either of them.
 */
fun warningMessageKey(warning: LinkWarning): PhraseKey = when (warning) {
    LinkWarning.NOT_HTTPS -> LinkWarningKeys.notHttps
    LinkWarning.IP_ADDRESS -> LinkWarningKeys.ipAddress
    LinkWarning.PUNYCODE -> LinkWarningKeys.punycode
    LinkWarning.USER_INFO -> LinkWarningKeys.userInfo
    LinkWarning.UNUSUAL_PORT -> LinkWarningKeys.unusualPort
    LinkWarning.EMBEDDED_DOMAIN -> LinkWarningKeys.embeddedDomain
    LinkWarning.LOOKALIKE_BRAND -> LinkWarningKeys.lookalikeBrand
}

/**
 * [warningMessageKey]'s sentence for [warning] in [language], formatted with [embeddedDomain] for
 * [LinkWarning.EMBEDDED_DOMAIN] or [lookalikeBrand] for [LinkWarning.LOOKALIKE_BRAND]; every other
 * warning ignores both. A null argument for the warning that needs it should never happen
 * ([linkWarningDetailsOf] adds a warning only together with the data it found), but falls back to
 * an empty name rather than crashing.
 */
fun warningMessage(
    language: WordingLanguage,
    warning: LinkWarning,
    embeddedDomain: String?,
    lookalikeBrand: String? = null,
): String = when (warning) {
    LinkWarning.EMBEDDED_DOMAIN -> SenseScanWording.catalog.text(LinkWarningKeys.embeddedDomain, language, embeddedDomain.orEmpty())
    LinkWarning.LOOKALIKE_BRAND -> SenseScanWording.catalog.text(LinkWarningKeys.lookalikeBrand, language, lookalikeBrand.orEmpty())
    else -> SenseScanWording.catalog.text(warningMessageKey(warning), language)
}
