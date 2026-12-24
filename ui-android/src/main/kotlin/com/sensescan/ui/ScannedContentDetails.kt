package com.sensescan.ui

import android.content.res.Resources
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.detailLinesFor as coreDetailLinesFor
import com.sensescan.guidance.result.withNumericDates as coreWithNumericDates
import com.sensescan.scanner.BarcodeFormatName

/**
 * Every field [content] carries, one "Label: value" line per field after a "Format" line; see the
 * core [coreDetailLinesFor]. Each line becomes its own TalkBack stop once rendered as its own view
 * (see [ScanActivity] and [ImageScanActivity]).
 */
internal fun detailLinesFor(
    resources: Resources,
    content: ScannedContent,
    formatName: BarcodeFormatName?,
    opensIn: String? = null,
): List<String> = coreDetailLinesFor(resources.resultWording(), content, formatName?.toCore(), opensIn)

/**
 * [lines] with every date in the regional numeric form, for Copy; see the core
 * [coreWithNumericDates]. The numeric pattern is the platform's best "ddMMyyyy" pattern for the
 * configuration's first locale.
 */
internal fun withNumericDates(resources: Resources, content: ScannedContent, lines: List<String>): List<String> {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "ddMMyyyy")
    return coreWithNumericDates(resources.resultWording(), content, lines, pattern)
}
