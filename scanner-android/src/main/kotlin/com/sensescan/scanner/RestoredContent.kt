package com.sensescan.scanner

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.contentForRead
import java.util.Calendar

/**
 * Rebuilds the typed content of a code whose [rawValue] and [formatName] survived a screen
 * rotation (the typed content itself is not saved), with the mapping the live camera path used.
 *
 * The rule lives in `:guidance-core` ([contentForRead]): every retail product format is a
 * [ScannedContent.ProductNumber], as ML Kit reports it, and anything else is classified from its
 * text, as a ZXing read is. This adapter maps the format and reads the device clock's year.
 */
fun scannedContentForRestored(rawValue: String, formatName: BarcodeFormatName?): ScannedContent =
    contentForRead(rawValue, formatName?.toCoreFormat(), Calendar.getInstance().get(Calendar.YEAR))

/** The core constant of the same name; [BarcodeFormat] mirrors [BarcodeFormatName] constant for constant. */
internal fun BarcodeFormatName.toCoreFormat(): BarcodeFormat =
    BarcodeFormat.entries.firstOrNull { it.name == name } ?: BarcodeFormat.UNKNOWN
