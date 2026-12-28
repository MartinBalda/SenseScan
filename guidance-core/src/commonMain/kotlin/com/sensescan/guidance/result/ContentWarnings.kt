package com.sensescan.guidance.result

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.isExpired
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.guidance.wording.ResultWording

/** What the result says about a code itself, besides its link's warnings ([linkWarningsWithSentences]). */
enum class ContentWarning { HIDDEN_CHARACTERS, INVALID_AMOUNT, EXPIRED_PRODUCT, UNREADABLE_CONTENT }

/**
 * Every [ContentWarning] of [content] with a sentence that stands on its own. For an app that takes
 * the code without the result screen, where the person would have heard them in the result.
 */
fun contentWarningsWithSentences(wording: ResultWording, content: ScannedContent): List<Pair<ContentWarning, String>> {
    val expired = (content as? ScannedContent.Gs1Product)?.expiry?.takeIf { isExpired(it, wording.today) }
    val unreadable = when (content) {
        ScannedContent.UnreadablePayment -> ResultKeys.unreadablePayment
        is ScannedContent.Gs1Unreadable -> ResultKeys.gs1Unreadable
        else -> null
    }
    return listOfNotNull(
        hiddenCharactersWarning(wording.language, content)?.let { ContentWarning.HIDDEN_CHARACTERS to it },
        paymentAmountWarning(wording.language, content)?.let { ContentWarning.INVALID_AMOUNT to it },
        expired?.let { ContentWarning.EXPIRED_PRODUCT to wording.text(ResultKeys.gs1ExpiredWarning, formatGs1Date(it, wording.locale)) },
        unreadable?.let { ContentWarning.UNREADABLE_CONTENT to wording.text(it) },
    ).map { (warning, sentence) -> warning to sentence.replaceFirstChar(Char::uppercaseChar).removeSuffix(".") + "." }
}
