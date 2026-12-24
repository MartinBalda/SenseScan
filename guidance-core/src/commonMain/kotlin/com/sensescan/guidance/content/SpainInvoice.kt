package com.sensescan.guidance.content

private val SPAIN_HOSTS = setOf("www2.agenciatributaria.gob.es", "prewww2.aeat.es")
private const val SPAIN_PATH = "/wlpl/TIKE-CONT/ValidarQR"
private const val SPAIN_PREFIX = "https://"
private const val MAX_SPAIN_URL_LENGTH = 1000
private const val MAX_INVOICE_NUMBER = 60
private val NIF = Regex("""[A-Za-z0-9]{9}""")
private val SPAIN_DATE = Regex("""([0-9]{2})-([0-9]{2})-([0-9]{4})""")
private val SPAIN_AMOUNT = Regex("""-?[0-9]{1,12}\.[0-9]{2}""")
private val SPAIN_KEYS = setOf("nif", "numserie", "fecha", "importe")

/**
 * Reads the verification QR of a Spanish invoice (Orden HAC/1177/2024, VERI*FACTU) into a
 * [ScannedContent.SpainInvoice], or null on any doubt -- the value then stays a plain web link.
 *
 * The text is `https://{www2.agenciatributaria.gob.es | prewww2.aeat.es}/wlpl/TIKE-CONT/ValidarQR`
 * with exactly the four query parameters `nif` (9 letters or digits), `numserie` (1 to 60
 * characters, percent-encoded), `fecha` (a real `DD-MM-YYYY` date) and `importe` (a total with a
 * dot and two decimals, a leading minus allowed), each once, in any order; https only, no
 * user-info, port or fragment. The AEAT service is what verifies the invoice: the QR proves
 * nothing by itself, so the issuer is announced for the user to compare and the link is kept.
 * The official AEAT specification page was not read; the shape comes from the order and from
 * secondary sources.
 */
fun parseSpainInvoice(text: String): ScannedContent.SpainInvoice? {
    if (text.length > MAX_SPAIN_URL_LENGTH || !text.startsWith(SPAIN_PREFIX, ignoreCase = true)) return null
    val rest = text.substring(SPAIN_PREFIX.length)
    val slash = rest.indexOf('/')
    if (slash <= 0 || rest.substring(0, slash).lowercase() !in SPAIN_HOSTS) return null
    val afterHost = rest.substring(slash)
    val questionMark = afterHost.indexOf('?')
    if (questionMark == -1 || afterHost.substring(0, questionMark) != SPAIN_PATH) return null
    val query = afterHost.substring(questionMark + 1)
    if (query.any { it == '#' || it == '?' || it.isWhitespace() }) return null

    val parameters = HashMap<String, String>()
    for (pair in query.split('&')) {
        val equals = pair.indexOf('=')
        if (equals <= 0) return null
        if (parameters.put(pair.substring(0, equals), pair.substring(equals + 1)) != null) return null
    }
    if (parameters.keys != SPAIN_KEYS) return null

    val nif = parameters.getValue("nif").takeIf(NIF::matches)?.uppercase() ?: return null
    val number = percentDecodeOrNull(parameters.getValue("numserie"))
        ?.takeIf { it.isNotBlank() && it.length <= MAX_INVOICE_NUMBER && it.none(Char::isISOControl) } ?: return null
    val (day, month, year) = SPAIN_DATE.matchEntire(parameters.getValue("fecha"))?.destructured ?: return null
    val date = gregorianDateOf(year.toInt(), month.toInt(), day.toInt()) ?: return null
    val amount = parameters.getValue("importe").takeIf(SPAIN_AMOUNT::matches) ?: return null

    return ScannedContent.SpainInvoice(
        issuerNif = nif,
        invoiceNumber = number,
        date = date,
        amount = amount,
        url = text,
    )
}
