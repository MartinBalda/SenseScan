package com.sensescan.ui

import android.content.Intent
import android.content.res.Resources
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.severalCodesMessage as coreSeveralCodesMessage
import com.sensescan.scanner.BarcodeFormatName

/**
 * What [ImageScanActivity] is showing; decides the result it hands back.
 * [NO_CLIPBOARD_IMAGE]: clipboard mode found no image on the clipboard. [CHOOSING]: the two buttons (gallery,
 * file) before anything is read; [CANCELLED]: a document read was cancelled, shown with the same two buttons.
 */
internal enum class ImageScanOutcome { READING, NONE, FAILURE, ONE, SEVERAL, NO_CLIPBOARD_IMAGE, CHOOSING, CANCELLED }

/**
 * The `RESULT_CANCELED` extras [ImageScanActivity] hands back if the user leaves now, or
 * null when the plain cancellation should stay: read-but-unused for [ImageScanOutcome.ONE],
 * a structured error for the two failures the caller can act on ([ImageScanOutcome.FAILURE]
 * is an unreadable image, [ImageScanOutcome.NONE] an image with no code). Pure so the
 * mapping is tested without the activity, which ML Kit keeps out of Robolectric.
 */
internal fun imageScanBackOutIntentFor(resources: Resources, outcome: ImageScanOutcome): Intent? = when (outcome) {
    ImageScanOutcome.ONE -> readNotUsedIntent()

    ImageScanOutcome.FAILURE -> scanErrorFor(resources, ScanErrorReason.IMAGE_UNREADABLE).let { ScanContract.errorIntent(it.reason, it.message) }

    ImageScanOutcome.NONE -> scanErrorFor(resources, ScanErrorReason.NO_CODE_FOUND).let { ScanContract.errorIntent(it.reason, it.message) }

    // A user-state condition, not a failure: backing out is a plain cancellation.
    ImageScanOutcome.NO_CLIPBOARD_IMAGE,
    ImageScanOutcome.READING, ImageScanOutcome.SEVERAL, ImageScanOutcome.CHOOSING, ImageScanOutcome.CANCELLED -> null
}

/**
 * "N codes found. Choose one.": what both screens say and show when several codes were read
 * and the person must pick, before the one button per code ([ImageScanActivity]'s several-codes
 * outcome and the live camera's, see [ScanActivity]).
 */
internal fun severalCodesMessage(resources: Resources, count: Int): String =
    coreSeveralCodesMessage(resources.wordingLanguage(), count)

/** The extras for a code that was read and left without "Accept and go back". */
internal fun readNotUsedIntent(): Intent = Intent().putExtra(ScanContract.EXTRA_READ_NOT_USED, true)

/** One code [ImageScanActivity] read, ready to show, to list among several or to hand back. */
internal data class ImageScanRead(
    val value: String,
    val formatName: BarcodeFormatName,
    val description: String,
    val detailLines: List<String>,
    val content: ScannedContent,
    /** 1.5.2: the app that opens [content]'s link, resolved once with the read; null for none. */
    val linkApp: LinkApp? = null,
    /** D2: "Found on page 3", the detail line of a code read from a document; null for an image. */
    val foundText: String? = null,
    /** D2: the several-codes button's text for a code read from a document ("Page 3: ..."); null for an image. */
    val listLabel: String? = null,
)

/** The [ScanResult] "Accept and go back" hands back, with the link warnings as data. */
internal fun imageScanUsedResult(
    resources: Resources,
    value: String,
    formatName: BarcodeFormatName?,
    description: String?,
    content: ScannedContent?,
): ScanResult = ScanResult(
    value,
    formatNameFor(resources, formatName),
    description = description,
    warnings = content?.let { scanWarningsFor(resources, it) }.orEmpty(),
    dni = content?.let(::scanDniOf),
)

/**
 * What a paste that found no image should do to the screen: the outcome to show, or null to
 * keep the current one (only announcing that there is no image). Only a paste with nothing settled on screen (nothing read yet, still reading, or already the no-image outcome) shows [ImageScanOutcome.NO_CLIPBOARD_IMAGE]; an earlier result, error or list is never replaced.
 */
internal fun outcomeAfterEmptyPaste(current: ImageScanOutcome?): ImageScanOutcome? = when (current) {
    null, ImageScanOutcome.READING, ImageScanOutcome.NO_CLIPBOARD_IMAGE -> ImageScanOutcome.NO_CLIPBOARD_IMAGE

    ImageScanOutcome.NONE, ImageScanOutcome.FAILURE, ImageScanOutcome.ONE, ImageScanOutcome.SEVERAL,
    ImageScanOutcome.CHOOSING, ImageScanOutcome.CANCELLED -> null
}
