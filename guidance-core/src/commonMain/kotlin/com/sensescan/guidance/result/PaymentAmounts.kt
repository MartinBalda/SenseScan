package com.sensescan.guidance.result

import com.sensescan.guidance.content.CryptoNetwork
import com.sensescan.guidance.content.PlatformLocale
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatAmount
import com.sensescan.guidance.content.formatInvoiceAmount
import com.sensescan.guidance.content.languageOf
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage

/**
 * The locale whose separators an invoice total is read with. In Spanish, the invoices of one country
 * print their amounts the way that country does, whatever the phone's region (a phone set to es-US
 * would otherwise say "36,856.37" for an Argentine invoice): ARCA es-AR, the Spanish tax agency es-ES,
 * the Chilean stamp es-CL. Every other content (Swiss QR-bill, EPC, payments) has no single Spanish-speaking
 * country, and every other locale language keeps [ResultWording.locale]. Decided by the recognised
 * content type, never by currency. The language checked is the formatting locale's, not the wording's.
 */
fun invoiceAmountLocale(wording: ResultWording, content: ScannedContent): PlatformLocale {
    val appLocale = wording.locale
    if (languageOf(appLocale) != "es") return appLocale
    return when (content) {
        is ScannedContent.ArcaInvoice -> platformLocaleOf("es", "AR")
        is ScannedContent.SpainInvoice -> platformLocaleOf("es", "ES")
        is ScannedContent.ChileTaxStamp -> platformLocaleOf("es", "CL")
        else -> appLocale
    }
}

/**
 * An invoice total with its currency: ARCA's `PES` and `DOL` are named ("12100 pesos",
 * "12100 US dollars"), any other 3-character code follows the amount as it is ("12100 060").
 * Shared by the sentence and the details so they never differ; [locale] sets the separators.
 */
fun invoiceAmountText(
    wording: ResultWording,
    amount: String,
    currency: String,
    locale: PlatformLocale = wording.locale,
): String {
    val shown = formatInvoiceAmount(amount, locale) ?: amount
    return when (currency) {
        "PES" -> wording.text(ResultKeys.amountPesos, shown)
        "DOL" -> wording.text(ResultKeys.amountUsDollars, shown)
        "EUR" -> wording.text(ResultKeys.amountEuros, shown)
        "CHF" -> wording.text(ResultKeys.amountSwissFrancs, shown)
        "CLP" -> wording.text(ResultKeys.amountChileanPesos, shown)
        else -> wording.text(ResultKeys.amountCode, shown, currency)
    }
}

/**
 * An EMV payment amount, already formatted, with its currency named for the ISO 4217 numeric codes a
 * traveller from Argentina meets: `032` pesos, `986` reais (Pix, Brazil) and `840` US dollars. Any
 * other code, or none, leaves the amount alone. Shared by the sentence and the details so they never differ.
 */
fun emvAmountText(language: WordingLanguage, formatted: String, currencyCode: String?): String = when (currencyCode) {
    "032" -> SenseScanWording.catalog.text(ResultKeys.amountPesos, language, formatted)
    "986" -> SenseScanWording.catalog.text(ResultKeys.amountBrazilianReais, language, formatted)
    "840" -> SenseScanWording.catalog.text(ResultKeys.amountUsDollars, language, formatted)
    else -> formatted
}

/** A UPI amount with its currency, «rupias indias» for INR and the code for any other; null when unreadable. */
fun upiAmountText(wording: ResultWording, payment: ScannedContent.UpiPayment): String? {
    val formatted = payment.amount?.let { formatAmount(it, wording.locale) } ?: return null
    return if (payment.currency == "INR") {
        wording.text(ResultKeys.amountIndianRupees, formatted)
    } else {
        wording.text(ResultKeys.amountCode, formatted, payment.currency)
    }
}

/** A pagoPA amount in euros in the wording's number format, or null when unreadable. */
fun pagoPaAmountText(wording: ResultWording, notice: ScannedContent.PagoPaNotice): String? =
    formatAmount(notice.amount, wording.locale)?.let { wording.text(ResultKeys.amountEuros, it) }

/** The network's name as people say it; the same in every language. */
fun cryptoNetworkName(network: CryptoNetwork): String = when (network) {
    CryptoNetwork.BITCOIN -> "Bitcoin"
    CryptoNetwork.LITECOIN -> "Litecoin"
    CryptoNetwork.DOGECOIN -> "Dogecoin"
    CryptoNetwork.ETHEREUM -> "Ethereum"
    CryptoNetwork.SOLANA -> "Solana"
}

/** A crypto amount with the coin's ticker ("0.001 BTC"), or null when absent or unreadable. */
fun cryptoAmountText(wording: ResultWording, payment: ScannedContent.CryptoPayment): String? =
    payment.amount?.let { formatAmount(it, wording.locale) }
        ?.let { if (payment.chainId != null) it else wording.text(ResultKeys.amountCode, it, payment.network.ticker) }
