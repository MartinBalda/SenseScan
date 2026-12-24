package com.sensescan.scanner

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.contentFromText
import java.util.Calendar

/**
 * Classifies the raw text a ZXing read decoded into a [ScannedContent] -- used only for a
 * ZXing read (see [decodeWithZxing]). ZXing has no typed-field API the way ML Kit does, so
 * this is the ZXing-only counterpart to [scannedContentOf]. The prefix dispatch and its
 * fallback live in `:guidance-core` ([contentFromText]), shared with iOS; this adapter only
 * supplies the year.
 *
 * [currentYear] resolves a GS1 date's sliding-window century; it defaults to the device
 * clock's own year, read here -- the Android edge -- rather than inside
 * `:guidance-core`. Tests pass an explicit value instead.
 */
fun scannedContentFromZxingText(text: String, currentYear: Int = Calendar.getInstance().get(Calendar.YEAR)): ScannedContent =
    contentFromText(text, currentYear)
