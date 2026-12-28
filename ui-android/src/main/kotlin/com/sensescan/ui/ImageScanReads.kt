package com.sensescan.ui

import android.content.Context
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.barcodeFormatNameFor
import com.sensescan.scanner.document.LocatedCode

internal fun Context.imageScanReadOf(decoded: DecodedBarcode): ImageScanRead =
    imageScanReadOf(decoded.content, decoded.rawValue, barcodeFormatNameFor(decoded.format))

/** The read of [content], asking Android once which app opens its link; the sentence and details are built from that answer. */
internal fun Context.imageScanReadOf(content: ScannedContent, rawValue: String, formatName: BarcodeFormatName): ImageScanRead {
    val linkApp = ContentActions.resolveLinkApp(packageManager, content)
    val description = contentDescriptionFor(resources, content, formatName, opensIn = linkApp?.name)
    val detailLines = detailLinesFor(resources, content, formatName, linkApp?.name)
    return ImageScanRead(rawValue, formatName, description, detailLines, content, linkApp)
}

/**
 * A code found in a document: the same read as an image's, plus where it was. The place is
 * a detail line of the one-code result (see [detailsWithPlace]) and the start of its button in
 * the several-codes list, never part of [ImageScanRead.description], which "Accept and go back"
 * hands back to the caller.
 */
internal fun Context.imageScanReadOf(located: LocatedCode): ImageScanRead {
    val read = imageScanReadOf(located.code)
    return read.copy(
        foundText = documentFoundText(resources, located.location),
        listLabel = documentEntryLabel(resources, located.location, read.description),
    )
}

/** The details of the result. A code found in a document says where, as the last identity line: format and code stay together first. */
internal fun ImageScanRead.detailsWithPlace(): ResultDetailLines {
    val identityCount = identityLineCountFor(content)
    val place = foundText ?: return ResultDetailLines.split(detailLines, identityCount)
    val at = identityCount.coerceAtMost(detailLines.size)
    return ResultDetailLines.split(detailLines.take(at) + place + detailLines.drop(at), at + 1)
}
