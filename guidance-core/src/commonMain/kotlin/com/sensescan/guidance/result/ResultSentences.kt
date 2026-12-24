package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Decimal
import com.sensescan.guidance.content.Gs1Price
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.decimalSeparatorOf
import com.sensescan.guidance.content.formatInvoiceAmount
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.isExpired
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.ResultWording

/** The address whose warnings the result sentence names: a web link's, or a GS1 Digital Link's. */
fun linkUrlOf(content: ScannedContent): String? = when (content) {
    is ScannedContent.WebLink -> content.url
    is ScannedContent.Gs1Product -> content.link
    is ScannedContent.ArcaInvoice -> content.url
    is ScannedContent.SpainInvoice -> content.url
    is ScannedContent.CryptoPayment -> content.requestUrl
    else -> null
}

/**
 * "Product"[, expires/expired on/best before <date>][, batch <batch>], generically --
 * the GTIN is never spoken, only shown in the details, and the code
 * is never called "medicine" or any other guess at what the product actually is (the
 * safety rule: this is offline GS1 data with no lookup performed). When there is no
 * date at all, a batch alone reads as "Product with batch <batch>" in English but,
 * since Spanish naturally reads the same as the with-date form, as "Producto, lote
 * <batch>" via its own dedicated phrase -- see [ResultKeys.gs1WithBatchOnly].
 *
 * [isExpired]'s "today" is [ResultWording.today], read by the host from the device clock --
 * the core stays pure and takes no clock reading of its own.
 */
fun gs1ProductSentence(wording: ResultWording, product: ScannedContent.Gs1Product, productName: String?): String =
    gs1ProductOpening(wording, product, productName) + gs1MeasureClauses(wording, product)

/**
 * ", net weight <kg> kg"[, price <amount>]: the weight and price of weighed food (GS1 DataBar
 * Expanded), said last so the dates and batch keep their place; empty when neither is present.
 */
private fun gs1MeasureClauses(wording: ResultWording, product: ScannedContent.Gs1Product): String = buildString {
    product.netWeightKg?.let { append(wording.text(ResultKeys.gs1NetWeight, gs1WeightText(wording, it))) }
    product.price?.let { price -> gs1PriceText(wording, price)?.let { append(wording.text(ResultKeys.gs1Price, it)) } }
}

/** A net weight with every decimal the code wrote, in the reader's decimal separator: "0,750". */
fun gs1WeightText(wording: ResultWording, weight: Gs1Decimal): String =
    weight.toPlainString().replace('.', decimalSeparatorOf(wording.locale))

/**
 * A GS1 price formatted like an invoice total ("1.234,50"), with its currency named only when the
 * code carried one that [emvAmountText] knows; null when it does not format.
 */
fun gs1PriceText(wording: ResultWording, price: Gs1Price): String? {
    val formatted = formatInvoiceAmount(price.amount.toPlainString(), wording.locale) ?: return null
    return emvAmountText(wording.language, formatted, price.currencyCode)
}

private fun gs1ProductOpening(wording: ResultWording, product: ScannedContent.Gs1Product, productName: String?): String {
    val locale = wording.locale
    val expiry = product.expiry
    val bestBefore = product.bestBefore

    if (expiry == null && bestBefore == null) {
        if (productName != null) {
            return productName + (product.batch?.let { batch -> wording.text(ResultKeys.gs1Batch, batch) } ?: "")
        }
        return product.batch?.let { batch -> wording.text(ResultKeys.gs1WithBatchOnly, batch) }
            ?: wording.text(ResultKeys.gs1Product)
    }

    // The generic word "Product" gives way to the product's name when one is known.
    val sentence = StringBuilder(productName ?: wording.text(ResultKeys.gs1Product))
    if (expiry != null) {
        val dateText = formatGs1Date(expiry, locale)
        val dateKey = if (isExpired(expiry, wording.today)) ResultKeys.gs1Expired else ResultKeys.gs1Expires
        sentence.append(wording.text(dateKey, dateText))
    } else if (bestBefore != null) {
        sentence.append(wording.text(ResultKeys.gs1BestBefore, formatGs1Date(bestBefore, locale)))
    }

    product.batch?.let { batch -> sentence.append(wording.text(ResultKeys.gs1Batch, batch)) }
    return sentence.toString()
}

/** "Two-step verification code for {service}, account {account}", each part only when the code names it. */
fun twoFactorSetupSentence(wording: ResultWording, content: ScannedContent.TwoFactorSetup): String {
    val issuer = content.issuer
    val account = content.account
    return when {
        issuer != null && account != null -> wording.text(ResultKeys.twoFactorIssuerAccount, issuer, account)
        issuer != null -> wording.text(ResultKeys.twoFactorIssuer, issuer)
        account != null -> wording.text(ResultKeys.twoFactorAccount, account)
        else -> wording.text(ResultKeys.twoFactorPlain)
    }
}
