package com.sensescan.guidance.content

/**
 * CRC-16/CCITT-FALSE (poly 0x1021, init 0xFFFF, no input/output reflection, no xorout)
 * over [bytes], used to validate tag 63 of an EMVCo merchant-presented QR payload.
 */
fun crc16CcittFalse(bytes: ByteArray): Int {
    var crc = 0xFFFF
    for (byte in bytes) {
        crc = crc xor ((byte.toInt() and 0xFF) shl 8)
        repeat(8) {
            crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
            crc = crc and 0xFFFF
        }
    }
    return crc
}

/**
 * Parses an EMVCo merchant-presented QR (EMV QRCPS-MPM) payload — the format behind
 * Mercado Pago counter codes — into a [ScannedContent.Payment], or null when the TLV
 * walk does not consume the payload exactly, the trailing CRC (tag 63) does not match,
 * or the required merchant name (tag 59) is missing or blank.
 *
 * The payload is attacker-controlled input: a sticker over a legitimate QR is the
 * cheapest quishing attack there is, so acceptance is strict and any doubt falls back
 * to plain text rather than a trusted-looking payment announcement.
 *
 * The CRC proves integrity, not authenticity: whoever printed the sticker computed a
 * valid CRC too. The merchant name is announced so the user can compare it with the shop
 * they are standing in, never as proof that the payment is genuine.
 */
fun parseEmvPayment(payload: String): ScannedContent.Payment? {
    val fields = mutableMapOf<String, String>()
    var index = 0
    var sawCrc = false

    while (index < payload.length) {
        if (index + 4 > payload.length) return null // truncated tag/length header

        val tag = payload.substring(index, index + 2)
        val lengthDigits = payload.substring(index + 2, index + 4)
        // Both characters must be digits: toIntOrNull alone accepts "-1" and "+6", and a
        // negative length would make the substring below throw on attacker input.
        if (!lengthDigits.all { it in '0'..'9' }) return null
        val length = lengthDigits.toInt()

        val valueStart = index + 4
        val valueEnd = valueStart + length
        if (valueEnd > payload.length) return null // length overruns the remaining payload
        val value = payload.substring(valueStart, valueEnd)

        if (tag == "63") {
            // Tag 63 (the CRC) must be exactly 4 hex characters and the last tag walked.
            if (length != 4 || valueEnd != payload.length) return null

            val crcPrefix = payload.substring(0, valueStart) // up to and including "6304"
            // UTF-8, not ASCII: merchant names carry accents ("Panadería"), and ASCII
            // encoding would turn them into '?' and reject every such genuine payload.
            val expected = crc16CcittFalse(crcPrefix.encodeToByteArray()).toString(16).uppercase().padStart(4, '0')
            if (!value.equals(expected, ignoreCase = true)) return null

            sawCrc = true
            index = valueEnd
            break
        }

        // A repeated tag is ambiguous (which merchant name is real?), so it is refused.
        if (fields.put(tag, value) != null) return null
        index = valueEnd
    }

    if (!sawCrc || index != payload.length) return null
    if (fields["00"] != "01") return null
    val merchantName = fields["59"]?.takeIf { it.isNotBlank() } ?: return null

    return ScannedContent.Payment(
        merchantName = merchantName,
        city = fields["60"],
        amount = fields["54"],
        currencyCode = fields["53"],
        pix = (26..51).any { tag -> fields[tag.toString()]?.let(::isPixAccount) == true },
    )
}

private const val PIX_GUI = "br.gov.bcb.pix"

/**
 * True when a merchant account template (tags 26-51) is Pix's: its sub-tag 00, the globally unique
 * identifier, is `br.gov.bcb.pix` in any case (Banco Central do Brasil, "Manual de Padroes para
 * Iniciacao do Pix"). Only the identifier is read; the Pix key (sub-tag 01) never leaves the payload.
 * A malformed template is simply not Pix.
 */
private fun isPixAccount(template: String): Boolean {
    var index = 0
    while (index + 4 <= template.length) {
        val tag = template.substring(index, index + 2)
        val lengthDigits = template.substring(index + 2, index + 4)
        if (!lengthDigits.all { it in '0'..'9' }) return false
        val end = index + 4 + lengthDigits.toInt()
        if (end > template.length) return false
        if (tag == "00") return template.substring(index + 4, end).equals(PIX_GUI, ignoreCase = true)
        index = end
    }
    return false
}

/**
 * True when [text] starts like an EMVCo merchant-presented QR (tag 00 with value 01), whether or not
 * [parseEmvPayment] could read it: a broken payment code is announced as one
 * SenseScan cannot read, never dictated as text.
 */
fun looksLikeEmvPayment(text: String): Boolean = text.trim().startsWith("000201")
