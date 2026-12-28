package com.sensescan.ui

import android.content.res.Resources
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.LinkWarning
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.arcaVoucherTypeText as coreArcaVoucherTypeText
import com.sensescan.guidance.result.contentDescriptionFor as coreContentDescriptionFor
import com.sensescan.guidance.result.invoiceAmountText as coreInvoiceAmountText
import com.sensescan.guidance.result.linkUrlOf
import com.sensescan.guidance.result.paymentNoticeFor as corePaymentNoticeFor
import com.sensescan.guidance.result.withPaymentNotice as coreWithPaymentNotice
import com.sensescan.guidance.wording.ImageOutcomeKeys
import com.sensescan.guidance.wording.NoticeKeys
import com.sensescan.guidance.wording.PackageTextKeys
import com.sensescan.scanner.BarcodeFormatName
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

/**
 * The sentence spoken and shown for a decoded code's [ScannedContent]; see the core
 * [coreContentDescriptionFor]. The exact same [String] is used on screen ([ScanActivity],
 * [ImageScanActivity]) and spoken ([com.sensescan.feedback.speech.SpeechRenderer.speakDecodedText]),
 * so TalkBack and the user's own eyes never disagree. [opensIn] names the app that opens a link
 * when it is not a browser; [productName] is a known product's name.
 */
internal fun contentDescriptionFor(
    resources: Resources,
    content: ScannedContent,
    formatName: BarcodeFormatName?,
    productName: String? = null,
    opensIn: String? = null,
): String = coreContentDescriptionFor(resources.resultWording(), content, formatName?.toCore(), productName, opensIn)

/**
 * The typed host fields for a current Argentine DNI, null for every other kind. The dates
 * were validated as real calendar dates when the content was built, so they always convert.
 */
internal fun scanDniOf(content: ScannedContent): ScanDni? = (content as? ScannedContent.ArgentineDni)?.let { dni ->
    ScanDni(
        procedureNumber = dni.procedureNumber,
        surnames = dni.surnames,
        givenNames = dni.givenNames,
        sex = dni.sex,
        documentNumber = dni.documentNumber,
        copyLetter = dni.copyLetter,
        birthDate = LocalDate.of(dni.birthDate.year, dni.birthDate.month, dni.birthDate.day),
        issueDate = LocalDate.of(dni.issueDate.year, dni.issueDate.month, dni.issueDate.day),
        cuilFragment = dni.cuilFragment,
    )
}

/** An invoice total with its currency; see the core [coreInvoiceAmountText]. [locale] sets the separators. */
internal fun invoiceAmountText(
    resources: Resources,
    amount: String,
    currency: String,
    locale: Locale = resources.configuration.locales[0],
): String = coreInvoiceAmountText(resources.resultWording(), amount, currency, locale)

/** Today's date as a [Gs1Date], read from the device clock at the Android edge.
 *  Also used by [detailLinesFor] for the same "is this expiry already past" check. */
internal fun todayAsGs1Date(): Gs1Date {
    val calendar = Calendar.getInstance()
    return Gs1Date(
        year = calendar.get(Calendar.YEAR),
        month = calendar.get(Calendar.MONTH) + 1,
        day = calendar.get(Calendar.DAY_OF_MONTH),
    )
}

/**
 * [content]'s link warnings as data for [ScanResult.warnings]: the same sentences, in the
 * same order, [contentDescriptionFor] speaks (both read [ContentActions.linkWarningsWithSentences]),
 * each with the fixed [ScanWarningKind] a host can decide on. Empty for anything without
 * a link, and for a link with nothing suspicious. Built when the user taps "Use this
 * code", in SenseScan's language.
 */
internal fun scanWarningsFor(resources: Resources, content: ScannedContent): List<ScanWarning> =
    linkUrlOf(content)?.let { url ->
        ContentActions.linkWarningsWithSentences(resources, url).map { (warning, sentence) ->
            ScanWarning(scanWarningKindOf(warning), sentence)
        }
    }.orEmpty()

/** One [ScanWarningKind] per [LinkWarning]; exhaustive on purpose, so a new warning cannot go unmapped. */
private fun scanWarningKindOf(warning: LinkWarning): ScanWarningKind = when (warning) {
    LinkWarning.NOT_HTTPS -> ScanWarningKind.NOT_HTTPS
    LinkWarning.IP_ADDRESS -> ScanWarningKind.IP_ADDRESS
    LinkWarning.PUNYCODE -> ScanWarningKind.PUNYCODE
    LinkWarning.USER_INFO -> ScanWarningKind.USER_INFO
    LinkWarning.UNUSUAL_PORT -> ScanWarningKind.UNUSUAL_PORT
    LinkWarning.EMBEDDED_DOMAIN -> ScanWarningKind.EMBEDDED_DOMAIN
    LinkWarning.LOOKALIKE_BRAND -> ScanWarningKind.LOOKALIKE_BRAND
}

/**
 * The ready-made [ScanOutcome.Error] for [reason], its message in SenseScan's language.
 * Shared by both screens so the sentence a host receives is the one the screen shows.
 */
internal fun scanErrorFor(resources: Resources, reason: ScanErrorReason): ScanOutcome.Error =
    ScanOutcome.Error(
        reason,
        when (reason) {
            ScanErrorReason.CAMERA_PERMISSION_DENIED -> resources.wordingText(NoticeKeys.cameraPermissionDenied)
            ScanErrorReason.NO_CAMERA -> resources.wordingText(NoticeKeys.noCamera)
            ScanErrorReason.CAMERA_FAILED -> resources.wordingText(PackageTextKeys.cameraError)
            ScanErrorReason.IMAGE_UNREADABLE -> resources.wordingText(ImageOutcomeKeys.openFailed)
            ScanErrorReason.NO_CODE_FOUND -> resources.wordingText(ImageOutcomeKeys.noCode)
        },
    )

/**
 * 1.5: the line that says SenseScan does not pay, for the payment kinds; null for anything else.
 * It belongs to the result text and to Copy, never to [contentDescriptionFor], which "Accept and go back" hands back.
 */
internal fun paymentNoticeFor(resources: Resources, content: ScannedContent): String? =
    corePaymentNoticeFor(resources.wordingLanguage(), content)

/** [text] followed by the payment notice when [content] is a payment; otherwise [text] unchanged. */
internal fun withPaymentNotice(resources: Resources, text: String, content: ScannedContent?): String =
    coreWithPaymentNotice(resources.wordingLanguage(), text, content)

/** The name of an ARCA voucher type from its code; an unknown code is returned as it is. */
internal fun arcaVoucherTypeText(resources: Resources, code: String): String =
    coreArcaVoucherTypeText(resources.wordingLanguage(), code)
