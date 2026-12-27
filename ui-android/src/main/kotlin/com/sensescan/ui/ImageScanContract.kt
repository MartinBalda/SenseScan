package com.sensescan.ui

import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

/**
 * Launches [ImageScanActivity] and returns its confirmed result.
 *
 * **T12a-2, the WCAG 2.5.4 alternative to [ScanContract]:** moving the phone to aim a
 * camera is not the only way to read a code. A code already sitting in a picture --
 * received by message, or photographed by someone else -- needs no guidance at all,
 * just a single decode, so [ImageScanActivity] has no camera, tone, ping or guidance
 * of its own. See [ImageScanActivity]'s own KDoc for how it reads the image and
 * announces the outcome.
 *
 * A host that embeds [ScanContract] directly must also offer this contract somewhere
 * reachable to meet 2.5.4 for a user who cannot move the phone at all; see
 * [ScanContract]'s KDoc for the same note from the other side.
 *
 * [parseResult] delegates to [parseScanResultIntent], shared with [ScanContract]:
 * both screens hand back the same [ScanResult] shape on `RESULT_OK`.
 * [returnAtOnce]: see [ScanContract].
 */
class ImageScanContract(private val returnAtOnce: Boolean = false) : ActivityResultContract<Unit, ScanResult?>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(context, ImageScanActivity::class.java).returningAtOnce(returnAtOnce)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanResult? =
        parseScanResultIntent(resultCode, intent)
}

/**
 * [ImageScanContract]'s [ScanOutcome] counterpart: the same [ImageScanActivity]
 * and the same launching intent, but [parseResult] tells "read but not used" apart
 * from a plain cancellation instead of collapsing both into `null`. See
 * [ScanOutcome]'s KDoc.
 * [returnAtOnce]: see [ScanContract].
 */
class ImageScanOutcomeContract(private val returnAtOnce: Boolean = false) : ActivityResultContract<Unit, ScanOutcome>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(context, ImageScanActivity::class.java).returningAtOnce(returnAtOnce)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanOutcome =
        parseScanOutcomeIntent(resultCode, intent)
}

/**
 * Opens [ImageScanActivity] straight into clipboard mode (see
 * [ImageScanActivity.intentForClipboardImage]) and returns the same [ScanOutcome] as
 * [ImageScanOutcomeContract]. An empty or non-image clipboard is [ScanOutcome.Cancelled]
 * (a state of the user's clipboard, not a failure), so a host needs no special handling.
 * The screen reads the clipboard only once it has window focus, and only its first image.
 * [returnAtOnce]: see [ScanContract].
 */
class ClipboardImageScanContract(private val returnAtOnce: Boolean = false) : ActivityResultContract<Unit, ScanOutcome>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        ImageScanActivity.intentForClipboardImage(context).returningAtOnce(returnAtOnce)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanOutcome =
        parseScanOutcomeIntent(resultCode, intent)
}

/**
 * D7: opens [ImageScanActivity] straight into the system photo picker, for an app that already
 * knows the person wants a picture from the gallery and does not want a screen with two choices.
 * Backing out of that first picker ends the screen as [ScanOutcome.Cancelled] (there is nothing
 * to go back to). After a read, "Choose another image" opens the same picker. Returns the same
 * [ScanOutcome] as [ImageScanOutcomeContract]; the screen is titled "Read a code from an image".
 * [returnAtOnce]: see [ScanContract].
 */
class GalleryImageScanContract(private val returnAtOnce: Boolean = false) : ActivityResultContract<Unit, ScanOutcome>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        ImageScanActivity.intentForGallery(context).returningAtOnce(returnAtOnce)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanOutcome =
        parseScanOutcomeIntent(resultCode, intent)
}

/**
 * D7: like [GalleryImageScanContract] but straight into the system document picker, which
 * offers images and the supported documents (PDF, Word, PowerPoint, Excel, LibreOffice). The
 * screen is titled "Read a code from a file" and "Choose another file" opens the same picker.
 * [returnAtOnce]: see [ScanContract].
 */
class FileImageScanContract(private val returnAtOnce: Boolean = false) : ActivityResultContract<Unit, ScanOutcome>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        ImageScanActivity.intentForFile(context).returningAtOnce(returnAtOnce)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanOutcome =
        parseScanOutcomeIntent(resultCode, intent)
}
