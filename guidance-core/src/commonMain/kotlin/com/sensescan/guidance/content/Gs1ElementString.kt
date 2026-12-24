package com.sensescan.guidance.content

/**
 * Parses a GS1 DataMatrix element string -- the form ANMAT Resolution 2891/2026 requires
 * on every medicine's package, per GS1's own guidance that a healthcare pack keeps the
 * element string rather than a Digital Link -- into a [ScannedContent.Gs1Product], or
 * null on any doubt.
 *
 * Only these application identifiers are ever recognised: `01` (GTIN, required, 14
 * digits, check digit verified), `17` (expiry), `15` (best-before), `10` (batch/lot,
 * variable), `21` (serial, variable) and `710`-`715` (national healthcare reimbursement
 * numbers, e.g. 712 is Spain's "codigo nacional"; variable, up to 20 characters of GS1
 * character set 82, at most one of them per string), `3100`-`3105` (net weight in kilograms,
 * six digits, the last AI digit giving the decimals) and `3920`-`3929` / `3930`-`3939` (amount
 * payable, up to 15 digits, the second one led by a three-digit ISO 4217 currency code; at most
 * one price per string). The weight and price AIs come from GS1 DataBar Expanded on weighed
 * food. An optional AIM symbology identifier
 * ([SYMBOLOGY_PREFIXES]) and an optional leading [GS_CHAR] are stripped first. Both the
 * machine-readable concatenated form (fixed-length fields need no separator; a
 * variable field ends at [GS_CHAR] or the end of the string) and the human-readable
 * parenthesised form (`(01)...(17)...`) some generators and readers produce are
 * accepted, with the same rules either way.
 *
 * This is announced confidently to a blind user, so every rejection here is
 * deliberate: an unknown or repeated AI, a wrong length, an invalid date, an invalid
 * character, a missing `01`, an empty variable field, or an ambiguous missing
 * separator between two variable fields (see [containsAmbiguousVariableSplit]) all
 * fall back to null -- the caller then falls back to plain text -- rather than a
 * guessed or partially-wrong product identity.
 */
fun parseGs1ElementString(raw: String, currentYear: Int): ScannedContent.Gs1Product? {
    var text = raw
    for (prefix in SYMBOLOGY_PREFIXES) {
        if (text.startsWith(prefix)) {
            text = text.removePrefix(prefix)
            break
        }
    }
    if (text.startsWith(GS_CHAR)) text = text.substring(1)
    if (text.isEmpty()) return null

    val fields = if (text.startsWith("(")) parseParenthesisedFields(text) else parseConcatenatedFields(text, currentYear)
    return fields?.let { gs1ProductFrom(it, currentYear) }
}

private fun gs1ProductFrom(fields: Map<String, String>, currentYear: Int): ScannedContent.Gs1Product? {
    val gtin = fields["01"] ?: return null
    if (!isValidGtin(gtin)) return null

    val expiryRaw = fields["17"]
    val expiry = if (expiryRaw != null) gs1DateOf(expiryRaw, currentYear) ?: return null else null

    val bestBeforeRaw = fields["15"]
    val bestBefore = if (bestBeforeRaw != null) gs1DateOf(bestBeforeRaw, currentYear) ?: return null else null

    val batch = fields["10"]
    if (batch != null && !isValidGs1Field(batch)) return null

    val serial = fields["21"]
    if (serial != null && !isValidGs1Field(serial)) return null

    // Two different national numbers in one pack is a doubt, not something to pick from.
    val nationalCodes = NATIONAL_MEDICINE_AIS.mapNotNull { fields[it] }
    if (nationalCodes.size > 1) return null
    val nationalCode = nationalCodes.firstOrNull()
    if (nationalCode != null && !isValidGs1Field(nationalCode)) return null

    // Two weights or two prices in one code are a doubt, like two national numbers.
    val weightAis = WEIGHT_AIS.filter { fields[it] != null }
    if (weightAis.size > 1) return null
    val netWeight = weightAis.firstOrNull()?.let { ai ->
        val value = fields.getValue(ai)
        if (!value.all { it in '0'..'9' }) return null
        Gs1Decimal(value, ai.last() - '0')
    }

    val priceAis = PRICE_AIS.filter { fields[it] != null }
    if (priceAis.size > 1) return null
    val price = priceAis.firstOrNull()?.let { ai -> priceOf(ai, fields.getValue(ai)) ?: return null }

    return ScannedContent.Gs1Product(
        gtin = gtin,
        expiry = expiry,
        bestBefore = bestBefore,
        batch = batch,
        serial = serial,
        nationalMedicineCode = nationalCode,
        nationalMedicineAi = NATIONAL_MEDICINE_AIS.firstOrNull { fields[it] != null },
        netWeightKg = netWeight,
        price = price,
    )
}

/**
 * The [Gs1Price] of a `392n` or `393n` field, or null when the value is not digits, the amount
 * is empty or longer than 15 digits, or it has fewer digits than its decimals.
 */
private fun priceOf(ai: String, value: String): Gs1Price? {
    if (!value.all { it in '0'..'9' }) return null
    val withCurrency = ai.startsWith("393")
    val currency = if (withCurrency) value.take(CURRENCY_LENGTH) else null
    val amount = if (withCurrency) value.drop(CURRENCY_LENGTH) else value
    val decimals = ai.last() - '0'
    if (amount.isEmpty() || amount.length > MAX_PRICE_DIGITS || amount.length < decimals) return null
    return Gs1Price(Gs1Decimal(amount, decimals), currency)
}

/**
 * The machine-readable concatenated form: fixed-length AIs consume exactly their known
 * length with no separator, a variable AI's value ends at [GS_CHAR] or the end of the
 * string. When no [GS_CHAR] terminates a variable field -- meaning it consumed all the
 * way to the end of the string -- [containsAmbiguousVariableSplit] guards against a
 * missing separator having silently swallowed what was meant to be a second field.
 */
private fun parseConcatenatedFields(text: String, currentYear: Int): Map<String, String>? {
    val fields = mutableMapOf<String, String>()
    var i = 0
    while (i < text.length) {
        val ai = concatenatedAiAt(text, i) ?: return null
        i += ai.length
        val fixedLength = FIXED_AI_LENGTHS[ai]
        val value: String
        if (fixedLength != null) {
            if (i + fixedLength > text.length) return null
            value = text.substring(i, i + fixedLength)
            i += fixedLength
        } else if (ai in VARIABLE_AIS || ai in NATIONAL_MEDICINE_AIS || ai in PRICE_AIS) {
            val gsIndex = text.indexOf(GS_CHAR, i)
            if (gsIndex == -1) {
                val remainder = text.substring(i)
                if (remainder.isEmpty()) return null
                // A national number is normally the last field and often holds the digits
                // "10" or "21" itself, so the split guard (meant for batch/serial) skips it.
                // Known limit: a missing GS between a national code and a following
                // batch/serial is absorbed into the national code; rejecting on digits
                // alone would refuse real codes such as 6101375, so it is accepted.
                // A price is digits only and often holds "10" or "21" too, so it skips the
                // split guard the same way; a missing GS before a following letter-bearing
                // batch or serial still fails the price's digits-only check.
                if (ai !in NATIONAL_MEDICINE_AIS && ai !in PRICE_AIS && containsAmbiguousVariableSplit(remainder)) return null
                if (containsSwallowedDate(remainder, currentYear)) return null
                value = remainder
                i = text.length
            } else {
                value = text.substring(i, gsIndex)
                if (value.isEmpty()) return null
                i = gsIndex + 1
            }
        } else {
            return null
        }
        if (fields.put(ai, value) != null) return null
    }
    return fields
}

/**
 * The application identifier starting at [index] of the concatenated form: four
 * characters for the weight and price AIs, three for `710`-`715`, otherwise two; null
 * when fewer than two remain.
 */
private fun concatenatedAiAt(text: String, index: Int): String? {
    if (index + 2 > text.length) return null
    if (index + 4 <= text.length) {
        val candidate = text.substring(index, index + 4)
        if (candidate in WEIGHT_AIS || candidate in PRICE_AIS) return candidate
    }
    if (index + 3 <= text.length && text.startsWith("71", index)) {
        val candidate = text.substring(index, index + 3)
        if (candidate in NATIONAL_MEDICINE_AIS) return candidate
    }
    return text.substring(index, index + 2)
}

/**
 * True when [remainder] -- a variable field's value that consumed all the way to the
 * end of the string because no [GS_CHAR] was found -- could ALSO be split into this
 * field's own value plus a second, different variable AI's own value, both
 * individually valid on their own. Only batch and serial are searched for inside the
 * value: a national code (`710`-`715`) ending a batch or serial is never inferred, so a
 * lot such as "B71234" keeps its pre-national-code behaviour. A missing separator between
 * two variable fields is exactly the doubt this feature must never resolve by guessing: the whole element
 * string is rejected instead of picking one interpretation.
 */
private fun containsAmbiguousVariableSplit(remainder: String): Boolean {
    for (otherAi in VARIABLE_AIS) {
        var searchFrom = 1 // the first half must keep at least one character
        while (true) {
            val index = remainder.indexOf(otherAi, searchFrom)
            if (index == -1) break
            val firstPart = remainder.substring(0, index)
            val secondPart = remainder.substring(index + otherAi.length)
            if (isValidGs1Field(firstPart) && isValidGs1Field(secondPart)) return true
            searchFrom = index + 1
        }
    }
    return false
}

/**
 * True when [remainder] -- a variable field's value that ran to the end of the string --
 * ends with a date AI (`17` or `15`) followed by exactly a valid six-digit date, with a
 * valid field before it. That is what a missing separator after a batch or serial looks
 * like when an expiry follows it: accepting it would silently drop the expiry, so the
 * product would be announced as having none. A value that merely contains `17` without a
 * real date after it is kept.
 */
private fun containsSwallowedDate(remainder: String, currentYear: Int): Boolean {
    for (dateAi in DATE_AIS) {
        val index = remainder.length - dateAi.length - DATE_LENGTH
        if (index < 1) continue
        if (!remainder.startsWith(dateAi, index)) continue
        val firstPart = remainder.substring(0, index)
        val datePart = remainder.substring(index + dateAi.length)
        if (isValidGs1Field(firstPart) && gs1DateOf(datePart, currentYear) != null) return true
    }
    return false
}

/** The human-readable `(AI)value(AI)value...` form some generators and readers produce. */
private fun parseParenthesisedFields(text: String): Map<String, String>? {
    val fields = mutableMapOf<String, String>()
    var i = 0
    while (i < text.length) {
        if (text[i] != '(') return null
        val closeParen = text.indexOf(')', i + 1)
        if (closeParen == -1) return null
        val ai = text.substring(i + 1, closeParen)
        if (ai.length !in 2..4 || !ai.all { it in '0'..'9' }) return null

        val valueStart = closeParen + 1
        val fixedLength = FIXED_AI_LENGTHS[ai]
        val value: String
        if (fixedLength != null) {
            if (valueStart + fixedLength > text.length) return null
            value = text.substring(valueStart, valueStart + fixedLength)
            i = valueStart + fixedLength
        } else if (ai in VARIABLE_AIS || ai in NATIONAL_MEDICINE_AIS || ai in PRICE_AIS) {
            // A variable field's value ends at the next '(' that opens another AI, at a
            // stray GS, or at the end of the string -- never ambiguous here since '(' is
            // an unambiguous field boundary, unlike the concatenated form.
            var end = valueStart
            while (end < text.length && text[end] != '(' && text[end] != GS_CHAR) end++
            value = text.substring(valueStart, end)
            if (value.isEmpty()) return null
            i = if (end < text.length && text[end] == GS_CHAR) end + 1 else end
        } else {
            return null
        }
        if (fields.put(ai, value) != null) return null
    }
    return fields
}

/**
 * True when [raw] merely *looks like* it could be a GS1 element string -- after an
 * optional symbology prefix ([SYMBOLOGY_PREFIXES]) and an optional leading [GS_CHAR],
 * it starts with `01` or `(01)` followed by 14 digits -- without validating it the
 * way [parseGs1ElementString] does (GTIN check digit, dates, separators). Nothing
 * else counts: a plain EAN-13, a URL or ordinary text are all false.
 *
 * Used only so the caller can tell a GS1-shaped string that [parseGs1ElementString]
 * rejected apart from ordinary plain text, and announce it as product data that could
 * not be read safely instead of reading the raw digits as if they were unrelated text.
 */
fun looksLikeGs1ElementString(raw: String): Boolean {
    var text = raw
    for (prefix in SYMBOLOGY_PREFIXES) {
        if (text.startsWith(prefix)) {
            text = text.removePrefix(prefix)
            break
        }
    }
    if (text.startsWith(GS_CHAR)) text = text.substring(1)

    val gtinLength = FIXED_AI_LENGTHS.getValue("01")
    val afterAi = when {
        text.startsWith("(01)") -> text.substring(4)
        text.startsWith("01") -> text.substring(2)
        else -> return false
    }
    return afterAi.length >= gtinLength && afterAi.substring(0, gtinLength).all { it in '0'..'9' }
}

private val SYMBOLOGY_PREFIXES = listOf("]d2", "]Q3", "]C1", "]e0")
private val WEIGHT_AIS = (0..5).map { "310$it" }
private val PRICE_AIS = (0..9).map { "392$it" } + (0..9).map { "393$it" }
private const val CURRENCY_LENGTH = 3
private const val MAX_PRICE_DIGITS = 15
private val FIXED_AI_LENGTHS = mapOf("01" to 14, "17" to 6, "15" to 6) + WEIGHT_AIS.associateWith { 6 }
private val VARIABLE_AIS = setOf("10", "21")
private val NATIONAL_MEDICINE_AIS = listOf("710", "711", "712", "713", "714", "715")
private val DATE_AIS = listOf("17", "15")
private const val DATE_LENGTH = 6
