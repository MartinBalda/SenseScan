package com.sensescan.guidance.content


private val BIP21_NETWORKS = mapOf(
    "bitcoin" to CryptoNetwork.BITCOIN,
    "litecoin" to CryptoNetwork.LITECOIN,
    "dogecoin" to CryptoNetwork.DOGECOIN,
)

/**
 * Parses a crypto payment link into a [ScannedContent.CryptoPayment], or null:
 * BIP21 for Bitcoin, Litecoin and Dogecoin (`bitcoin:<address>?amount=&label=&message=`, amount in
 * coins), EIP-681 for Ethereum (`ethereum:[pay-]<address>[@chain][/function][?value=&address=]`, value
 * in wei) and Solana Pay (`solana:<recipient>?amount=&spl-token=&label=&message=`, or `solana:<https URL>`
 * for a payment a website builds). The scheme is read in any case. The address is kept with whether its
 * check digits match ([isValidCryptoAddress]); it is announced only by its last four characters.
 */
fun parseCryptoPayment(text: String): ScannedContent.CryptoPayment? {
    val trimmed = text.trim()
    val scheme = trimmed.substringBefore(':', missingDelimiterValue = "").lowercase()
    val rest = trimmed.substringAfter(':', missingDelimiterValue = "")
    if (rest.isEmpty()) return null
    BIP21_NETWORKS[scheme]?.let { return bip21(it, rest) }
    return when (scheme) {
        "ethereum" -> eip681(rest)
        "solana" -> solanaPay(rest)
        else -> null
    }
}

private fun queryOf(rest: String): Map<String, String> {
    val parameters = LinkedHashMap<String, String>()
    val query = rest.substringAfter('?', missingDelimiterValue = "")
    for (pair in query.split('&')) {
        if (pair.isEmpty()) continue
        val value = pair.substringAfter('=', missingDelimiterValue = "").replace('+', ' ')
        parameters.getOrPut(pair.substringBefore('=').lowercase()) { percentDecodeOrNull(value) ?: value }
    }
    return parameters
}

private const val MAX_AMOUNT_INTEGER_DIGITS = 15
private const val MAX_AMOUNT_DECIMALS = 18
/** Wei to ether is a scale change of 18 on the same unscaled digits, never a multiplication. */
private const val WEI_PER_ETHER_DECIMALS = 18

/** An address-shaped token: letters and digits only, so prose such as "Bitcoin: I bought some" is not a payment. */
private val ADDRESS_SHAPE = Regex("[A-Za-z0-9]{8,100}")

/** An ENS name such as `shop.eth`: labels of letters, digits and hyphens joined by dots, ending in a letters-only label (so `2.0` is not a name). */
private val ENS_NAME = Regex("""[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")

/** A chain id is a plain number; anything else could make SenseScan say free text the QR's author chose. */
private val CHAIN_ID = Regex("[0-9]{1,10}")

/** The recipient of a token transfer must itself be an address, never free text. */
private val HEX_ADDRESS = Regex("0x[0-9a-fA-F]{40}")

/** ERC-20 and ERC-721 calls that hand someone else the right to move the user's tokens. */
private val APPROVAL_FUNCTIONS = setOf("approve", "setapprovalforall", "increaseallowance", "permit")

private fun plainAmount(text: String?): String? = plainAmount(text?.let { DecimalNumber.parseOrNull(it) })

/**
 * [value] as a plain decimal, or null when it is not positive or is out of range: at most
 * [MAX_AMOUNT_INTEGER_DIGITS] integer digits and [MAX_AMOUNT_DECIMALS] decimals. The range is checked on the
 * exponent before any expansion, so a QR amount such as `1e999999999` is dropped instead of being written out
 * as a billion-character string.
 */
private fun plainAmount(value: DecimalNumber?): String? = runCatching {
    val positive = value?.takeIf { it.signum > 0 }?.stripTrailingZeros() ?: return null
    val integerDigits = positive.precision.toLong() - positive.scale.toLong()
    if (integerDigits > MAX_AMOUNT_INTEGER_DIGITS || positive.scale > MAX_AMOUNT_DECIMALS) null else positive.toPlainString()
}.getOrNull()

private fun bip21(network: CryptoNetwork, rest: String): ScannedContent.CryptoPayment? {
    val address = rest.substringBefore('?').trim()
    if (!ADDRESS_SHAPE.matches(address)) return null
    val parameters = queryOf(rest)
    return ScannedContent.CryptoPayment(
        network = network,
        request = CryptoRequest.PAYMENT,
        address = address,
        addressValid = isValidCryptoAddress(network, address),
        amount = plainAmount(parameters["amount"]),
        label = capped(parameters["label"]),
        message = capped(parameters["message"]),
        requestHost = null,
    )
}

private fun eip681(rest: String): ScannedContent.CryptoPayment? {
    val path = rest.substringBefore('?').removePrefix("pay-")
    val target = path.substringBefore('@').substringBefore('/')
    val isName = !target.startsWith("0x", ignoreCase = true)
    if (if (isName) !ENS_NAME.matches(target) else !ADDRESS_SHAPE.matches(target)) return null
    val chainText = path.substringAfter('@', missingDelimiterValue = "").substringBefore('/')
    if (chainText.isNotEmpty() && !CHAIN_ID.matches(chainText)) return null
    val chainId = chainText.takeIf { it.isNotEmpty() && it != "1" }
    val function = path.substringAfter('/', missingDelimiterValue = "").takeIf { it.isNotEmpty() }
    val parameters = queryOf(rest)
    val request = when (function?.lowercase()) {
        null -> CryptoRequest.PAYMENT
        "transfer" -> CryptoRequest.TOKEN_TRANSFER
        else -> if (function.lowercase() in APPROVAL_FUNCTIONS) CryptoRequest.CONTRACT_AUTHORIZATION else CryptoRequest.CONTRACT_CALL
    }
    val address = if (request == CryptoRequest.TOKEN_TRANSFER) parameters["address"] ?: target else target
    if (address != target && !HEX_ADDRESS.matches(address)) return null
    val amount = if (request == CryptoRequest.PAYMENT) {
        plainAmount(parameters["value"]?.let { runCatching { DecimalNumber.parseOrNull(it)?.movePointLeft(WEI_PER_ETHER_DECIMALS) }.getOrNull() })
    } else {
        null
    }
    return ScannedContent.CryptoPayment(
        network = CryptoNetwork.ETHEREUM,
        request = request,
        address = address,
        addressValid = (address == target && isName) || isValidCryptoAddress(CryptoNetwork.ETHEREUM, address),
        amount = amount,
        label = null,
        message = null,
        requestHost = null,
        chainId = chainId,
    )
}

private fun solanaPay(rest: String): ScannedContent.CryptoPayment? {
    val decoded = percentDecodeOrNull(rest) ?: rest
    if (decoded.startsWith("https:", ignoreCase = true)) {
        val host = linkHostOf(decoded) ?: return null
        return ScannedContent.CryptoPayment(
            network = CryptoNetwork.SOLANA, request = CryptoRequest.TRANSACTION_REQUEST, address = null,
            addressValid = false, amount = null, label = null, message = null, requestHost = host, requestUrl = decoded,
        )
    }
    val recipient = rest.substringBefore('?').trim()
    if (!ADDRESS_SHAPE.matches(recipient)) return null
    val parameters = queryOf(rest)
    val token = parameters["spl-token"] != null
    return ScannedContent.CryptoPayment(
        network = CryptoNetwork.SOLANA,
        request = if (token) CryptoRequest.TOKEN_TRANSFER else CryptoRequest.PAYMENT,
        address = recipient,
        addressValid = isValidCryptoAddress(CryptoNetwork.SOLANA, recipient),
        // An SPL token amount is in the token's own units, not SOL, and the token's name is not known.
        amount = if (token) null else plainAmount(parameters["amount"]),
        label = capped(parameters["label"]),
        message = capped(parameters["message"]),
        requestHost = null,
    )
}
