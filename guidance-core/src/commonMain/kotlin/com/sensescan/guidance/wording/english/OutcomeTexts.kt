package com.sensescan.guidance.wording.english

import com.sensescan.guidance.wording.DocumentKeys
import com.sensescan.guidance.wording.ImageOutcomeKeys
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.PdfStatusKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.PluralKey
import com.sensescan.guidance.wording.PluralText

/** How a read, a document, an image, a link or a PDF went, in English. */
internal val outcomeTexts: Map<PhraseKey, String> = mapOf(
    DocumentKeys.reading to "Reading the document…",
    DocumentKeys.progressOpening to "Opening the document…",
    DocumentKeys.progressPage to "Reading page %1\$d of %2\$d",
    DocumentKeys.progressPageNoTotal to "Reading page %1\$d",
    DocumentKeys.progressSlide to "Reading slide %1\$d of %2\$d",
    DocumentKeys.progressSlideNoTotal to "Reading slide %1\$d",
    DocumentKeys.progressImage to "Reading image %1\$d of %2\$d",
    DocumentKeys.progressImageNoTotal to "Reading image %1\$d",
    DocumentKeys.foundPage to "Found on page %1\$d",
    DocumentKeys.foundSlide to "Found on slide %1\$d",
    DocumentKeys.foundImage to "Found in image %1\$d of the document",
    DocumentKeys.foundSheet to "Found on sheet %1\$s",
    DocumentKeys.foundSheetCell to "Found on sheet %1\$s, cell %2\$s",
    DocumentKeys.noCode to "No code found in the document.",
    DocumentKeys.noCodeFormFields to "No code found. This document has form fields SenseScan cannot read yet, and a code may be inside them. If you have it printed, scan it with the camera.",
    DocumentKeys.noReadableImages to "The document has no images that can be read.",
    DocumentKeys.errorPassword to "The PDF is password protected. Open it in another app, remove the password and try again.",
    DocumentKeys.errorUnreadable to "The document could not be read.",
    DocumentKeys.errorUnsupported to "This kind of file cannot be read.",
    DocumentKeys.errorTooLarge to "The document is too large to read.",
    OutcomeKeys.decodedValue to "Scanned: %1\$s",
    OutcomeKeys.imageScan to "Scanned: %1\$s",
    OutcomeKeys.hiddenMarkerInvisible to "[invisible space]",
    OutcomeKeys.hiddenMarkerDirection to "[direction change]",
    OutcomeKeys.paymentNotice to "SenseScan does not make payments or transfers. To pay, open your bank or wallet app and scan the code from there.",
    OutcomeKeys.wifiChooseNetwork to "Choose the network %1\$s in Wi-Fi settings.",
    OutcomeKeys.wifiAlreadySaved to "This network is already saved on the phone.",
    OutcomeKeys.wifiAddFailed to "Could not add the network.",
    OutcomeKeys.noApp to "No app on this phone can do this.",
    OutcomeKeys.copiedToClipboard to "Copied to the clipboard.",
    OutcomeKeys.detailLine to "%1\$s: %2\$s",
    LinkWarningKeys.notHttps to "It does not use a secure connection.",
    LinkWarningKeys.ipAddress to "It uses an IP address instead of a name.",
    LinkWarningKeys.punycode to "Its name uses unusual characters that can imitate another site.",
    LinkWarningKeys.userInfo to "It hides another address before the '@'.",
    LinkWarningKeys.unusualPort to "It uses an unusual port.",
    LinkWarningKeys.embeddedDomain to "Its name includes another domain, %1\$s, before the real one.",
    LinkWarningKeys.lookalikeBrand to "Its name looks like %1\$s, but it is not its official site.",
    ImageOutcomeKeys.cancelled to "Reading canceled.",
    ImageOutcomeKeys.reading to "Reading the image…",
    ImageOutcomeKeys.noCode to "No code found in the image.",
    ImageOutcomeKeys.openFailed to "Could not open the image.",
    ImageOutcomeKeys.noClipboardImage to "There is no image on the clipboard.",
    ImageOutcomeKeys.sharedJoin to "%1\$s %2\$s",
    PdfStatusKeys.checking to "Checking the link…",
    PdfStatusKeys.downloading to "The link leads to a PDF document. Downloading…",
    PdfStatusKeys.opening to "PDF downloaded. Opening…",
    PdfStatusKeys.tooLarge to "The PDF is too large to download here (limit %1\$d MB).",
    PdfStatusKeys.downloadFailed to "The PDF could not be downloaded.",
    PdfStatusKeys.noReader to "There is no PDF reader app installed.",
    PdfStatusKeys.saveFailed to "The PDF could not be saved to Downloads.",
    PdfStatusKeys.saved to "PDF saved to Downloads.",
)

internal val outcomePlurals: Map<PluralKey, PluralText> = mapOf(
    DocumentKeys.skippedPages to PluralText(one = "%1\$d page could not be read.", other = "%1\$d pages could not be read."),
    DocumentKeys.skippedImages to PluralText(one = "%1\$d image could not be read.", other = "%1\$d images could not be read."),
    DocumentKeys.skippedOfLimit to PluralText(one = "%1\$d of them could not be read.", other = "%1\$d of them could not be read."),
    DocumentKeys.limitPages to PluralText(one = "Only the first page was read.", other = "The first %1\$d pages were read."),
    DocumentKeys.limitImages to PluralText(one = "Only the first image was read.", other = "The first %1\$d images were read."),
    OutcomeKeys.multipleFound to PluralText(one = "One code found. Choose one.", other = "%1\$d codes found. Choose one."),
    ImageOutcomeKeys.sharedCount to PluralText(one = "One image was shared; it was read.", other = "%1\$d images were shared; the first one was read."),
)
