package com.sensescan.ui

import android.content.res.Resources
import com.sensescan.guidance.wording.DocumentKeys
import com.sensescan.scanner.document.DocumentFailure
import com.sensescan.scanner.document.DocumentKind
import com.sensescan.scanner.document.DocumentLimit
import com.sensescan.scanner.document.DocumentLocation
import com.sensescan.scanner.document.DocumentProgress

/**
 * Every sentence the document flow shows and says, as pure functions of [Resources] so each
 * wording is tested without a screen. Visible text and spoken text are the same strings. The
 * announced ones come from the shared catalog ([DocumentKeys]) in the language of [Resources];
 * the several-codes entry labels are screen labels and stay Android strings.
 */

/** "Reading page 3 of 12", "Reading slide 2 of 5", "Reading image 4 of 9"; no total when it is unknown. */
internal fun documentProgressText(resources: Resources, progress: DocumentProgress): String {
    val total = progress.total
    val position = progress.position
    return when (progress.location) {
        is DocumentLocation.PdfPage ->
            if (total != null) {
                resources.wordingText(DocumentKeys.progressPage, position, total)
            } else {
                resources.wordingText(DocumentKeys.progressPageNoTotal, position)
            }

        is DocumentLocation.Slide ->
            if (total != null) {
                resources.wordingText(DocumentKeys.progressSlide, position, total)
            } else {
                resources.wordingText(DocumentKeys.progressSlideNoTotal, position)
            }

        is DocumentLocation.EmbeddedImage ->
            if (total != null) {
                resources.wordingText(DocumentKeys.progressImage, position, total)
            } else {
                resources.wordingText(DocumentKeys.progressImageNoTotal, position)
            }
    }
}

/** The detail line of a one-code result: "Found on page 3". */
internal fun documentFoundText(resources: Resources, location: DocumentLocation): String = when (location) {
    is DocumentLocation.PdfPage -> resources.wordingText(DocumentKeys.foundPage, location.number)
    is DocumentLocation.Slide -> resources.wordingText(DocumentKeys.foundSlide, location.number)
    is DocumentLocation.EmbeddedImage -> resources.wordingText(DocumentKeys.foundImage, location.number)
}

/** One entry of the several-codes list: its place first, so a list read by swiping can be skipped through. */
internal fun documentEntryLabel(resources: Resources, location: DocumentLocation, description: String): String = when (location) {
    is DocumentLocation.PdfPage -> resources.getString(R.string.sensescan_document_entry_page, location.number, description)
    is DocumentLocation.Slide -> resources.getString(R.string.sensescan_document_entry_slide, location.number, description)
    is DocumentLocation.EmbeddedImage -> resources.getString(R.string.sensescan_document_entry_image, location.number, description)
}

/**
 * "No code found in the document.", plus why when not a single page or image could be read. A PDF with form
 * fields ([hasFormFields]) says instead that a code may be inside them: their widgets are never rendered.
 */
internal fun documentNoCodeMessage(resources: Resources, itemsScanned: Int, hasFormFields: Boolean = false): String {
    val none = resources.wordingText(if (hasFormFields) DocumentKeys.noCodeFormFields else DocumentKeys.noCode)
    if (itemsScanned > 0) return none
    return "$none ${resources.wordingText(DocumentKeys.noReadableImages)}"
}

/**
 * "The first 50 pages were read." when the read stopped at a limit, else null. [itemsCovered] is every item the
 * limit let through, read or skipped: skipped ones are not subtracted here, [documentSkippedNote] says them.
 */
internal fun documentLimitNote(resources: Resources, limit: DocumentLimit?, itemsCovered: Int): String? = when (limit) {
    null -> null

    DocumentLimit.Pages -> resources.wordingQuantityText(DocumentKeys.limitPages, itemsCovered, itemsCovered)

    DocumentLimit.Images, DocumentLimit.TotalSize ->
        resources.wordingQuantityText(DocumentKeys.limitImages, itemsCovered, itemsCovered)
}

/**
 * "2 pages could not be read." for a PDF, "2 images could not be read." for the rest; null when none were skipped.
 * What counts as skipped: an image of an unsupported format, one that would not decode, a page or image that
 * could not be prepared for reading. After a limit note ([withLimit]) it says "2 of them could not be read."
 * so the same items are not counted twice.
 */
internal fun documentSkippedNote(resources: Resources, skipped: Int, kind: DocumentKind?, withLimit: Boolean = false): String? {
    if (skipped <= 0) return null
    if (withLimit) return resources.wordingQuantityText(DocumentKeys.skippedOfLimit, skipped, skipped)
    val plural = if (kind == DocumentKind.Pdf) DocumentKeys.skippedPages else DocumentKeys.skippedImages
    return resources.wordingQuantityText(plural, skipped, skipped)
}

internal fun documentFailureMessage(resources: Resources, failure: DocumentFailure): String = resources.wordingText(
    when (failure) {
        DocumentFailure.PasswordProtected -> DocumentKeys.errorPassword
        DocumentFailure.Unreadable -> DocumentKeys.errorUnreadable
        DocumentFailure.Unsupported -> DocumentKeys.errorUnsupported
        DocumentFailure.TooLarge -> DocumentKeys.errorTooLarge
    },
)

/** What a file chosen with "Choose a file" is. */
internal enum class PickedFile { IMAGE, DOCUMENT, UNSUPPORTED }

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif")

/**
 * A type starting with `image/` is an image; a document type (or, when the provider gives a generic one,
 * the file name's extension) is a document; anything else cannot be read.
 */
internal fun classifyPickedFile(mimeType: String?, name: String?): PickedFile {
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase()
    if (mime != null && mime.startsWith("image/")) return PickedFile.IMAGE
    if (DocumentKind.of(mimeType, name) != null) return PickedFile.DOCUMENT
    val extension = name?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()
    return if (extension in IMAGE_EXTENSIONS) PickedFile.IMAGE else PickedFile.UNSUPPORTED
}

/** The types "Choose a file" asks the system file picker for: images and the supported documents. */
internal val FILE_PICKER_MIME_TYPES: Array<String> = (listOf("image/*") + DocumentKind.mimeTypes).toTypedArray()
