package com.sensescan.guidance.result

import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.CryptoRequest
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatAmount
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.ResultWording

/** "Payment request to <name>[, for <amount>]": shared by the EPC and Swiss QR-bill sentences. Announced only, never paid. */
fun paymentRequestSentence(wording: ResultWording, name: String, amount: String?, currency: String?): String =
    buildString {
        append(wording.text(ResultKeys.paymentRequest, name))
        if (amount != null && currency != null) {
            append(wording.text(ResultKeys.paymentRequestAmount, invoiceAmountText(wording, amount, currency)))
        }
    }

/**
 * "[Pix ]Payment to <merchant>[, <city>][ for <amount>[ <currency>]]". City and amount are each
 * appended only when present; [emvAmountText] names pesos, reais and US dollars, and leaves any
 * other code alone. A Pix code says so; its Pix key is never read. [formatAmount] itself refuses to
 * present an amount it cannot parse, in which case the amount is left out here, rather than
 * speaking whatever malformed text a hostile payload carried, and [paymentAmountWarning] says so.
 */
fun paymentSentence(wording: ResultWording, payment: ScannedContent.Payment): String {
    val opening = if (payment.pix) ResultKeys.paymentPix else ResultKeys.paymentTo
    val sentence = StringBuilder(wording.text(opening, payment.merchantName))

    payment.city?.takeIf { it.isNotBlank() }?.let { city ->
        sentence.append(wording.text(ResultKeys.paymentCity, city))
    }

    payment.amount?.let { amount ->
        val formatted = formatAmount(amount, wording.locale)
        if (formatted != null) {
            sentence.append(wording.text(ResultKeys.paymentAmount, emvAmountText(wording.language, formatted, payment.currencyCode)))
        }
    }

    return sentence.toString()
}

/**
 * "UPI payment[ to <payee>][ for <amount> <currency>]". The UPI address is never in the
 * model, so it can never be said; an amount [formatAmount] cannot read is left out.
 */
fun upiPaymentSentence(wording: ResultWording, payment: ScannedContent.UpiPayment): String = buildString {
    append(
        payment.payeeName?.let { wording.text(ResultKeys.paymentUpi, it) }
            ?: wording.text(ResultKeys.paymentUpiUnnamed),
    )
    upiAmountText(wording, payment)?.let { append(wording.text(ResultKeys.paymentAmount, it)) }
}

/** "pagoPA payment notice[ for <amount> euros]"; the QR names no payee. */
fun pagoPaSentence(wording: ResultWording, notice: ScannedContent.PagoPaNotice): String = buildString {
    append(wording.text(ResultKeys.pagoPaNotice))
    pagoPaAmountText(wording, notice)?.let { append(wording.text(ResultKeys.paymentAmount, it)) }
}

/**
 * A crypto link: the network, then what the link asks for. The address is said only by
 * its last four characters, like a card, and "invalid" comes first when its check digits do not match. A
 * contract call is said not to be a payment, and a website's transaction request names the website.
 */
fun cryptoSentence(wording: ResultWording, payment: ScannedContent.CryptoPayment): String {
    val network = cryptoNetworkName(payment.network)
    val isName = payment.network == CryptoNetwork.ETHEREUM && payment.address?.startsWith("0x", ignoreCase = true) == false
    val ending = payment.address?.takeLast(4)
    val addressPart = when {
        payment.address == null -> ""

        isName -> wording.text(ResultKeys.cryptoAddressName, payment.address)

        else -> wording.text(
            if (payment.addressValid) ResultKeys.cryptoAddressEnding else ResultKeys.cryptoAddressInvalidEnding,
            ending,
        )
    }
    val contractPart = ending?.let {
        wording.text(
            if (payment.addressValid) ResultKeys.cryptoContractEnding else ResultKeys.cryptoContractInvalidEnding,
            it,
        )
    }.orEmpty()
    return when (payment.request) {
        CryptoRequest.PAYMENT -> buildString {
            append(
                when {
                    payment.chainId != null -> wording.text(ResultKeys.cryptoPaymentOtherChain, payment.chainId)
                    payment.label != null -> wording.text(ResultKeys.cryptoPaymentTo, network, payment.label)
                    else -> wording.text(ResultKeys.cryptoPayment, network)
                },
            )
            cryptoAmountText(wording, payment)?.let { append(wording.text(ResultKeys.paymentAmount, it)) }
            append(addressPart)
        }

        CryptoRequest.TOKEN_TRANSFER -> wording.text(ResultKeys.cryptoTokenTransfer, network) + addressPart

        CryptoRequest.CONTRACT_AUTHORIZATION -> wording.text(ResultKeys.cryptoContractCall, network) + contractPart

        CryptoRequest.CONTRACT_CALL -> wording.text(ResultKeys.cryptoContractFunction, network) + contractPart

        CryptoRequest.TRANSACTION_REQUEST ->
            wording.text(ResultKeys.cryptoWebsiteRequest, network, payment.requestHost.orEmpty())
    }
}
