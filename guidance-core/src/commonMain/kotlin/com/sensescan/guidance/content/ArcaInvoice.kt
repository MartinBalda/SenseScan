package com.sensescan.guidance.content


private val ARCA_HOSTS = setOf("www.arca.gob.ar", "arca.gob.ar", "www.afip.gob.ar", "afip.gob.ar")
private const val HTTPS_PREFIX = "https://"
private const val MAX_URL_LENGTH = 3000
private val ARCA_KEYS = setOf(
    "ver", "fecha", "cuit", "ptoVta", "tipoCmp", "nroCmp", "importe", "moneda", "ctz",
    "tipoDocRec", "nroDocRec", "tipoCodAut", "codAut",
)
private val INTEGER = Regex("""[0-9]{1,15}""")
private val DECIMAL = Regex("""[0-9]{1,15}(\.[0-9]{1,8})?""")

/**
 * Reads the QR of an Argentine electronic invoice (ARCA, formerly AFIP; "Especificaciones del
 * QR incluido en las facturas electronicas") into a [ScannedContent.ArcaInvoice], or null on
 * any doubt -- the value then stays a plain web link.
 *
 * The text is `https://[www.]{arca|afip}.gob.ar/fe/qr/?p=<base64 of a JSON object>`: https only,
 * no user-info, port or fragment, the path `/fe/qr` (a trailing slash is allowed) and exactly
 * the one query parameter `p`. The JSON must hold only the spec's version 1 keys (the
 * receiver's `tipoDocRec` and `nroDocRec` optional, and never kept): `ver` 1, `fecha` a real
 * `yyyy-MM-dd` date, `cuit` 11 digits, `ptoVta`, `tipoCmp` and `nroCmp` integers, `importe` a
 * non-negative decimal, `moneda` 3 characters, `ctz` a number, `tipoCodAut` `A` or `E` and
 * `codAut` 14 digits. The authorisation code is not, and cannot be, checked here: the QR
 * proves nothing about authenticity, so the issuer is announced for the user to compare.
 */
fun parseArcaInvoice(text: String): ScannedContent.ArcaInvoice? {
    if (text.length > MAX_URL_LENGTH || !text.startsWith(HTTPS_PREFIX, ignoreCase = true)) return null
    val rest = text.substring(HTTPS_PREFIX.length)
    val slash = rest.indexOf('/')
    if (slash <= 0) return null
    if (rest.substring(0, slash).lowercase() !in ARCA_HOSTS) return null

    val afterHost = rest.substring(slash)
    val query = afterHost.indexOf('?')
    if (query == -1) return null
    val path = afterHost.substring(0, query)
    if (path != "/fe/qr" && path != "/fe/qr/") return null
    val parameter = afterHost.substring(query + 1)
    if (!parameter.startsWith("p=")) return null
    val raw = parameter.substring(2)
    if (raw.isEmpty() || raw.any { it == '&' || it == '#' || it == '?' || it.isWhitespace() }) return null
    // Some scanners and share targets percent-encode the padding and symbols (%3D, %2B, %2F).
    val encoded = if ('%' in raw) percentDecodeOrNull(raw) ?: return null else raw
    if (encoded.isEmpty()) return null

    val json = base64DecodeOrNull(encoded, urlSafe = encoded.any { it == '-' || it == '_' })?.decodeToString() ?: return null
    val fields = parseFlatJsonObject(json) ?: return null
    if (!fields.keys.all { it in ARCA_KEYS }) return null

    fun number(key: String): String? = (fields[key] as? JsonScalar.Num)?.text
    fun string(key: String): String? = (fields[key] as? JsonScalar.Str)?.value

    if (number("ver") != "1") return null
    val date = isoDateOf(string("fecha") ?: return null) ?: return null
    val cuit = number("cuit")?.takeIf { it.length == 11 && it.all { char -> char in '0'..'9' } } ?: return null
    val pointOfSale = number("ptoVta")?.takeIf(INTEGER::matches) ?: return null
    val voucherType = number("tipoCmp")?.takeIf(INTEGER::matches) ?: return null
    val voucherNumber = number("nroCmp")?.takeIf(INTEGER::matches) ?: return null
    val amount = number("importe")?.takeIf(DECIMAL::matches) ?: return null
    val currency = string("moneda")?.takeIf { it.length == 3 && it.all { char -> char.isLetterOrDigit() && char.code < 128 } } ?: return null
    number("ctz")?.takeIf(DECIMAL::matches) ?: return null
    if (string("tipoCodAut") != "A" && string("tipoCodAut") != "E") return null
    number("codAut")?.takeIf { it.length == 14 && it.all { char -> char in '0'..'9' } } ?: return null
    if (fields.containsKey("tipoDocRec") && number("tipoDocRec")?.let(INTEGER::matches) != true) return null
    if (fields.containsKey("nroDocRec") && number("nroDocRec")?.let(INTEGER::matches) != true) return null

    return ScannedContent.ArcaInvoice(
        date = date,
        issuerCuit = cuit,
        amount = amount,
        currency = currency,
        pointOfSale = pointOfSale,
        voucherType = voucherType,
        voucherNumber = voucherNumber,
        url = text,
    )
}

/** `yyyy-MM-dd` as a real calendar date, or null. */
internal fun isoDateOf(text: String): Gs1Date? {
    if (text.length != 10 || text[4] != '-' || text[7] != '-') return null
    if (!text.replace("-", "").all { it in '0'..'9' }) return null
    return gregorianDateOf(text.substring(0, 4).toInt(), text.substring(5, 7).toInt(), text.substring(8, 10).toInt())
}

/** `30-00000000-7` for an 11-digit CUIT; anything else is returned as given. */
fun formatCuit(cuit: String): String =
    if (cuit.length == 11 && cuit.all { it in '0'..'9' }) "${cuit.substring(0, 2)}-${cuit.substring(2, 10)}-${cuit.substring(10)}" else cuit
