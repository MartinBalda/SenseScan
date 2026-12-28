package com.sensescan.ui

/**
 * The outcome of a confirmed scan: the decoded raw value and the localised display
 * name of its barcode symbology -- the same string [ScanActivity] already speaks
 * after "Scanned" -- so a host app can announce or show the same wording without
 * decoding the format itself.
 *
 * Returned by [ScanContract] when the user taps "Accept and go back", or at once if the
 * contract asked for it (its `returnAtOnce`); every other way of leaving [ScanActivity] (back, a denied permission, simply not confirming)
 * returns null instead. See [ScanContract]'s KDoc for why the screen waits for that
 * confirmation rather than returning as soon as a code is decoded.
 *
 * @property value the raw decoded payload -- what a host should act on.
 * @property formatName the localised display name of the barcode symbology.
 * @property description the short localised sentence the scan screen itself spoke
 * for this content, for example "Calendar event CLAU 2026" -- built by
 * `ScannedContentWording.contentDescriptionFor` (for a product code whose name is known, from a
 * product database or the user's own label, the sentence names the product instead of its
 * number or the generic word "Product") for typed content (calendar events,
 * Wi-Fi networks, contacts, and the like), where [value] is a technical raw payload
 * not meant for display. Null for a result produced before this field existed, or
 * absent for any other reason; a host falling back to [formatName] and [value] keeps
 * today's behaviour.
 * @property warnings the link warnings the scan screen spoke and showed for this
 * content, as data: a fixed [ScanWarningKind] the host can decide on plus a ready-made
 * [ScanWarning.message] in SenseScan's language. Empty for content with no warning
 * (every non-link kind, and a link with nothing suspicious) and for a result produced
 * before this field existed. Warnings travel inside the successful result on purpose:
 * a host that only checks for success still receives the usable value. A host must
 * handle a [ScanWarningKind] it does not know with a default branch, since later
 * versions may add kinds. A contract with `returnAtOnce` also gets the warnings about the
 * code itself, such as an expired product, which nobody heard on the result screen.
 * @property dni the typed fields of a current Argentine DNI, set only when the code read
 * is the front-of-card barcode of one (see [ScanDni]); null for everything else and for a
 * result produced before this field existed. [value] stays the raw payload, unchanged,
 * so a host that ignores this field behaves exactly as before.
 *
 * What was read can be personal, such as an identity card or a Wi-Fi password, so [toString] is
 * redacted: a host's own log line shows none of it.
 */
data class ScanResult(
    val value: String,
    val formatName: String,
    val description: String? = null,
    val warnings: List<ScanWarning> = emptyList(),
    val dni: ScanDni? = null,
) {
    override fun toString(): String = "ScanResult(redacted)"
}

/**
 * The parsed fields of the front-of-card barcode of a current Argentine national identity
 * card (DNI), for a host that wants them without parsing [ScanResult.value] again. Names
 * are exactly as the barcode carries them (no accents, nothing "fixed"); [sex] is as
 * written (`M`, `F` or `X`); [cuilFragment] is the optional 3-digit last field, not a full
 * CUIL. Older back-of-card layouts are not read and arrive as plain text with no [ScanDni].
 *
 * This is personal data: SenseScan never logs, stores or sends it, and [toString] is
 * redacted so a host's own log line cannot leak it by accident either.
 */
data class ScanDni(
    val procedureNumber: String,
    val surnames: String,
    val givenNames: String,
    val sex: String,
    val documentNumber: String,
    val copyLetter: String,
    val birthDate: java.time.LocalDate,
    val issueDate: java.time.LocalDate,
    val cuilFragment: String? = null,
) {
    override fun toString(): String = "ScanDni(redacted)"
}

/**
 * One warning about what was scanned: [kind] is the fixed code a host decides on, and
 * [message] its sentence, in SenseScan's language: the one spoken and shown or, with
 * `returnAtOnce`, one nobody has heard yet.
 */
data class ScanWarning(val kind: ScanWarningKind, val message: String)

/**
 * What a [ScanWarning] is about. Those after [LOOKALIKE_BRAND] are not about a link, and
 * come only with `returnAtOnce`: otherwise the person heard them before accepting. Always
 * handle a kind you do not know with a default branch: values may be added.
 */
enum class ScanWarningKind {
    /** The link does not use a secure connection. */
    NOT_HTTPS,

    /** The link uses an IP address instead of a name. */
    IP_ADDRESS,

    /** The name uses unusual characters that can imitate another site. */
    PUNYCODE,

    /** The link hides another address before an "@". */
    USER_INFO,

    /** The link uses an unusual port. */
    UNUSUAL_PORT,

    /** The name includes another domain before the real one. */
    EMBEDDED_DOMAIN,

    /** The name looks like a well-known brand but is not its official site. */
    LOOKALIKE_BRAND,

    /** The text has characters that are not seen, or that change the order it is read in. */
    HIDDEN_CHARACTERS,

    /** The amount of a payment code cannot be read. */
    INVALID_AMOUNT,

    /** The product's expiry date has passed. */
    EXPIRED_PRODUCT,

    /** SenseScan could not read the code's data safely, such as a payment with nobody to pay. */
    UNREADABLE_CONTENT,

    /** Only a part of the document was read, so it may hold another code. */
    PARTLY_READ,
}
