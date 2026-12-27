package com.sensescan.guidance.result

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.isExpired
import com.sensescan.guidance.wording.WordingLanguage

/**
 * Whether a scan ends as soon as it read [content], handing it to the app that opened it, instead
 * of showing the result with "Accept and go back". Only when that app asked for it ([requested]),
 * the read found one code, and there is nothing the person should know before it is used: no
 * warning, no expired product and no code that could not be read safely. [wholeSourceRead] is false
 * for a document read only in part, where another code may remain and the result says so.
 */
fun returnsAtOnce(
    requested: Boolean,
    codesRead: Int,
    wholeSourceRead: Boolean,
    content: ScannedContent,
    today: Gs1Date,
): Boolean = requested && codesRead == 1 && wholeSourceRead && !needsAttention(content, today)

private fun needsAttention(content: ScannedContent, today: Gs1Date): Boolean = when (content) {
    ScannedContent.UnreadablePayment, is ScannedContent.Gs1Unreadable -> true
    is ScannedContent.Gs1Product -> content.expiry?.let { isExpired(it, today) } == true || hasWarnings(content)
    else -> hasWarnings(content)
}

/** The language only words the warnings; whether there are any does not depend on it. */
private fun hasWarnings(content: ScannedContent): Boolean = resultWarnings(WordingLanguage.ENGLISH, content).isNotEmpty()
