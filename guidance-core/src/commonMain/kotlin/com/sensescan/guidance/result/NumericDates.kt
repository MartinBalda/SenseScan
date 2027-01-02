package com.sensescan.guidance.result

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.wording.DetailKeys
import com.sensescan.guidance.wording.ResultWording

/**
 * [lines] (the result's screen lines) with every date in the regional numeric form
 * ("01/02/1990" in Spanish Argentina, "02/01/1990" in US English), for Copy: so dates paste cleanly into forms and spreadsheets. The screen and the
 * voice keep the long or medium form, which TalkBack reads well. Each of [content]'s own
 * lines is rebuilt with [numericPattern] (the platform's numeric day-month-year pattern for
 * [ResultWording.locale]) and swapped in where it differs; every other line (the format,
 * product lookup lines) is copied as shown. A GS1 expiry line is matched with and without
 * ", expired", since the screen may have been built before midnight.
 */
fun withNumericDates(wording: ResultWording, content: ScannedContent, lines: List<String>, numericPattern: String): List<String> {
    val numeric = contentDetailLines(wording, content)
        .zip(contentDetailLines(wording, content, numericPattern))
        .filter { (shown, copied) -> shown != copied }
        .toMap() + expiryLineForms(wording, content, numericPattern)
    return lines.map { numeric[it] ?: it }
}

/** The long-to-numeric expiry line of a GS1 product, both before and after it expired. */
private fun expiryLineForms(wording: ResultWording, content: ScannedContent, pattern: String): Map<String, String> {
    val expiry = (content as? ScannedContent.Gs1Product)?.expiry ?: return emptyMap()
    val long = formatGs1Date(expiry, wording.locale)
    val numeric = formatGs1Date(expiry, wording.locale, pattern)

    fun line(date: String) = detailLine(wording, DetailKeys.expires, date)

    fun expired(date: String) = wording.text(DetailKeys.expiredDate, date)
    return mapOf(line(long) to line(numeric), line(expired(long)) to line(expired(numeric)))
}
