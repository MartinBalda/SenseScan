package com.sensescan.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

/**
 * Launches [ScanActivity] and returns its confirmed result.
 *
 * By default [ScanActivity] does not return as soon as a code is decoded: it stops the camera,
 * speaks "Scanned" plus the format and value, and waits on screen with "Use this
 * code" and "Scan again" . Returning
 * immediately would cut off that announcement before the user hears it, and
 * requiring an explicit confirmation before acting on a decoded value mirrors the
 * security boundary already recorded for payment QR codes: this contract never
 * acts on the content itself (for example, never opens a URL) -- it only hands the
 * confirmed value back, and the host decides what to do with it.
 *
 * [returnAtOnce] skips that wait, for an app that goes straight to its own next screen: the code
 * vibrates and comes back as accepted, and SenseScan says nothing. Several codes still show a list,
 * and the chosen one comes back at once. The host must then show [ScanResult.warnings], which nobody
 * heard, announce its next screen, and ask for confirmation before it pays or opens anything.
 *
 * [parseResult] delegates to [parseScanResultIntent], the wire format shared with
 * [ImageScanContract]: both screens hand back the same [ScanResult] shape on
 * `RESULT_OK`, so a host can treat either contract's result identically.
 *
 * **WCAG 2.5.4 (motion actuation):** moving the phone to aim the camera is the only
 * input [ScanActivity] offers. A host that embeds this contract directly, rather than
 * going through a menu that already offers both scan paths, must also offer
 * [ImageScanContract] somewhere reachable, or it fails that success criterion for a
 * user who cannot move the phone at all. See [ImageScanContract]'s KDoc for the same
 * note from the other side.
 */
class ScanContract(private val returnAtOnce: Boolean = false) : ActivityResultContract<Unit, ScanResult?>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(context, ScanActivity::class.java).returningAtOnce(returnAtOnce)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanResult? =
        parseScanResultIntent(resultCode, intent)

    companion object {
        internal const val EXTRA_VALUE = "com.sensescan.ui.EXTRA_SCAN_VALUE"
        internal const val EXTRA_FORMAT_NAME = "com.sensescan.ui.EXTRA_SCAN_FORMAT_NAME"

        /**
         * Optional: the spoken [ScanResult.description]. Absent on a result produced
         * before this extra existed, or wherever a producer has no description to give;
         * [parseScanResultIntent] must still parse the rest of the result in that case.
         */
        internal const val EXTRA_DESCRIPTION = "com.sensescan.ui.EXTRA_SCAN_DESCRIPTION"

        /**
         * Built by [ScanActivity] when the user taps "Accept and go back", and by
         * [ImageScanActivity] when it taps its own "Accept and go back", kept here
         * next to the extra keys above so the two sides of this wire format -- and every
         * screen that produces it -- cannot drift apart.
         */
        internal fun resultIntent(result: ScanResult): Intent = Intent()
            .putExtra(EXTRA_VALUE, result.value)
            .putExtra(EXTRA_FORMAT_NAME, result.formatName)
            .putExtra(EXTRA_DESCRIPTION, result.description)
            .putExtra(EXTRA_WARNING_KINDS, result.warnings.map { it.kind.name }.toTypedArray())
            .putExtra(EXTRA_WARNING_MESSAGES, result.warnings.map { it.message }.toTypedArray())
            .also { intent -> result.dni?.let { putDni(intent, it) } }

        private fun putDni(intent: Intent, dni: ScanDni) {
            intent.putExtra(EXTRA_DNI_PROCEDURE_NUMBER, dni.procedureNumber)
                .putExtra(EXTRA_DNI_SURNAMES, dni.surnames)
                .putExtra(EXTRA_DNI_GIVEN_NAMES, dni.givenNames)
                .putExtra(EXTRA_DNI_SEX, dni.sex)
                .putExtra(EXTRA_DNI_DOCUMENT_NUMBER, dni.documentNumber)
                .putExtra(EXTRA_DNI_COPY_LETTER, dni.copyLetter)
                .putExtra(EXTRA_DNI_BIRTH_DATE, dni.birthDate.toString())
                .putExtra(EXTRA_DNI_ISSUE_DATE, dni.issueDate.toString())
            dni.cuilFragment?.let { intent.putExtra(EXTRA_DNI_CUIL_FRAGMENT, it) }
        }

        /** Optional: [ScanWarning.kind] names (`ScanWarningKind.name`), parallel to [EXTRA_WARNING_MESSAGES]. */
        internal const val EXTRA_WARNING_KINDS = "com.sensescan.ui.EXTRA_SCAN_WARNING_KINDS"

        /** Optional: [ScanWarning.message]s, parallel to [EXTRA_WARNING_KINDS]. */
        internal const val EXTRA_WARNING_MESSAGES = "com.sensescan.ui.EXTRA_SCAN_WARNING_MESSAGES"

        /**
         * Optional: the typed fields of an Argentine DNI ([ScanDni]), all as strings; the
         * two dates are ISO `yyyy-MM-dd`. Written only for a DNI, and read back only when
         * every required one is present and valid, so a half-filled DNI never arrives.
         * [EXTRA_DNI_CUIL_FRAGMENT] is the one optional member.
         */
        internal const val EXTRA_DNI_PROCEDURE_NUMBER = "com.sensescan.ui.EXTRA_SCAN_DNI_PROCEDURE_NUMBER"
        internal const val EXTRA_DNI_SURNAMES = "com.sensescan.ui.EXTRA_SCAN_DNI_SURNAMES"
        internal const val EXTRA_DNI_GIVEN_NAMES = "com.sensescan.ui.EXTRA_SCAN_DNI_GIVEN_NAMES"
        internal const val EXTRA_DNI_SEX = "com.sensescan.ui.EXTRA_SCAN_DNI_SEX"
        internal const val EXTRA_DNI_DOCUMENT_NUMBER = "com.sensescan.ui.EXTRA_SCAN_DNI_DOCUMENT_NUMBER"
        internal const val EXTRA_DNI_COPY_LETTER = "com.sensescan.ui.EXTRA_SCAN_DNI_COPY_LETTER"
        internal const val EXTRA_DNI_BIRTH_DATE = "com.sensescan.ui.EXTRA_SCAN_DNI_BIRTH_DATE"
        internal const val EXTRA_DNI_ISSUE_DATE = "com.sensescan.ui.EXTRA_SCAN_DNI_ISSUE_DATE"
        internal const val EXTRA_DNI_CUIL_FRAGMENT = "com.sensescan.ui.EXTRA_SCAN_DNI_CUIL_FRAGMENT"

        /** Optional, on `RESULT_CANCELED`: the [ScanErrorReason] name of a [ScanOutcome.Error]. */
        internal const val EXTRA_ERROR_REASON = "com.sensescan.ui.EXTRA_SCAN_ERROR_REASON"

        /** Optional, with [EXTRA_ERROR_REASON]: the ready-made [ScanOutcome.Error.message]. */
        internal const val EXTRA_ERROR_MESSAGE = "com.sensescan.ui.EXTRA_SCAN_ERROR_MESSAGE"

        /**
         * Built by both screens on `RESULT_CANCELED` when they can tell why nothing was
         * read (a denied permission, an unreadable image, no code in the image). Carries
         * only the reason and the ready-made message, never a value. A host that does
         * not know these extras sees an ordinary cancellation.
         */
        internal fun errorIntent(reason: ScanErrorReason, message: String): Intent = Intent()
            .putExtra(EXTRA_ERROR_REASON, reason.name)
            .putExtra(EXTRA_ERROR_MESSAGE, message)

        /**
         * Set on `RESULT_CANCELED` by [ScanActivity] and [ImageScanActivity] whenever a
         * code had been read and its result was on screen at the moment the user backed
         * out without tapping "Accept and go back". Deliberately carries no value: only
         * "Accept and go back" ever hands the decoded content back -- see this file's own
         * KDoc on why -- this extra says only that a read happened, never what was read.
         * Absent (or `false`) for every other way of leaving without confirming: a
         * denied permission, cancelling the image picker, or leaving before any code was
         * read at all.
         */
        internal const val EXTRA_READ_NOT_USED = "com.sensescan.ui.EXTRA_SCAN_READ_NOT_USED"
    }
}

/**
 * Every way [ScanActivity] or [ImageScanActivity] can end, without collapsing "a
 * code was read but not confirmed" into the same outcome as "nothing was ever read" --
 * both are `null` under [ScanContract]/[ImageScanContract] today, which is exactly why
 * a host backing out of a decoded result cannot tell that apart from an ordinary
 * cancellation (see [ScanOutcomeContract] and [ImageScanOutcomeContract]). [ScanContract] and
 * [ImageScanContract] keep returning the plain `ScanResult?` shape unchanged; this
 * sealed type is an additive, non-breaking alternative for a host that wants to tell
 * the three outcomes apart.
 */
sealed class ScanOutcome {

    /** The user tapped "Accept and go back", or the contract asked to return at once: [result] is what was read. */
    data class Used(val result: ScanResult) : ScanOutcome()

    /**
     * A code had been read and its result was on screen when the user backed out
     * without confirming it. Deliberately carries no value -- see
     * [ScanContract.EXTRA_READ_NOT_USED]'s KDoc for why.
     */
    object ReadNotUsed : ScanOutcome()

    /** Left without ever reading a code: a denied permission, cancelling the image
     * picker, or backing out before any code was read. */
    object Cancelled : ScanOutcome()

    /**
     * The scan could not happen or found nothing, and the screens could tell why:
     * [reason] is the fixed code a host decides on, [message] a ready-made sentence in
     * SenseScan's language. A host must handle a [ScanErrorReason] it does not know
     * with a default branch, since later versions may add reasons. [ScanContract] and
     * [ImageScanContract] keep returning `null` for this, as before.
     */
    data class Error(val reason: ScanErrorReason, val message: String) : ScanOutcome()
}

/** Why a scan ended with [ScanOutcome.Error]. Always handle an unknown reason with a default branch. */
enum class ScanErrorReason {
    /** The camera permission was denied. */
    CAMERA_PERMISSION_DENIED,

    /** The device has no back camera. */
    NO_CAMERA,

    /** The camera did not start or was taken away, for example because another app holds it. Another try may work. */
    CAMERA_FAILED,

    /** The chosen image could not be opened. */
    IMAGE_UNREADABLE,

    /** The chosen image was read, but holds no code. */
    NO_CODE_FOUND,
}

/**
 * Parses a [ScanOutcome] from an activity result exactly as [ScanActivity] and
 * [ImageScanActivity] both produce it: [parseScanResultIntent] first, since a
 * confirmed value always wins; otherwise [ScanContract.EXTRA_READ_NOT_USED] tells
 * [ScanOutcome.ReadNotUsed] apart from [ScanOutcome.Cancelled]. Shared by
 * [ScanOutcomeContract] and [ImageScanOutcomeContract] for the same one-place-only
 * reason [parseScanResultIntent] itself is shared.
 */
internal fun parseScanOutcomeIntent(resultCode: Int, intent: Intent?): ScanOutcome {
    val used = parseScanResultIntent(resultCode, intent)
    if (used != null) return ScanOutcome.Used(used)
    val error = parseScanErrorIntent(intent)
    if (error != null) return error
    val readNotUsed = intent?.getBooleanExtra(ScanContract.EXTRA_READ_NOT_USED, false) ?: false
    return if (readNotUsed) ScanOutcome.ReadNotUsed else ScanOutcome.Cancelled
}

/**
 * [ScanContract]'s [ScanOutcome] counterpart: the same [ScanActivity] and the
 * same launching intent, but [parseResult] tells "read but not used" apart from a
 * plain cancellation instead of collapsing both into `null`. See [ScanOutcome]'s KDoc.
 * [returnAtOnce]: see [ScanContract].
 */
class ScanOutcomeContract(private val returnAtOnce: Boolean = false) : ActivityResultContract<Unit, ScanOutcome>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(context, ScanActivity::class.java).returningAtOnce(returnAtOnce)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanOutcome =
        parseScanOutcomeIntent(resultCode, intent)
}

/**
 * Parses a [ScanResult] from an activity result exactly as [ScanActivity] and
 * [ImageScanActivity] both produce it: `RESULT_OK` with both of [ScanContract]'s
 * required extras present. Every other outcome -- back, a denied permission, leaving
 * without confirming -- returns null. [ScanContract.EXTRA_DESCRIPTION] is optional:
 * its absence (a result from before it existed, or a producer with no description to
 * give) still parses, with [ScanResult.description] left null; so does the absence of
 * the warning extras, with [ScanResult.warnings] left empty. Shared by
 * [ScanContract.parseResult] and [ImageScanContract.parseResult] so the parsing logic
 * exists in exactly one place.
 */
internal fun parseScanErrorIntent(intent: Intent?): ScanOutcome.Error? {
    val reason = intent?.getStringExtra(ScanContract.EXTRA_ERROR_REASON)
        ?.let { name -> ScanErrorReason.values().firstOrNull { it.name == name } }
        ?: return null
    return ScanOutcome.Error(reason, intent.getStringExtra(ScanContract.EXTRA_ERROR_MESSAGE).orEmpty())
}

/**
 * [ScanResult.warnings] from the parallel extras. Absent kinds give none; a kind this
 * version does not know is skipped; every known kind is kept, with an empty message
 * when the messages array is missing or shorter than the kinds, and messages beyond the
 * kinds are ignored.
 */
private fun parseWarnings(intent: Intent): List<ScanWarning> {
    val kinds = intent.getStringArrayExtra(ScanContract.EXTRA_WARNING_KINDS) ?: return emptyList()
    val messages = intent.getStringArrayExtra(ScanContract.EXTRA_WARNING_MESSAGES).orEmpty()
    return kinds.mapIndexedNotNull { index, name ->
        ScanWarningKind.values().firstOrNull { it.name == name }?.let { ScanWarning(it, messages.getOrElse(index) { "" }) }
    }
}

internal fun parseScanResultIntent(resultCode: Int, intent: Intent?): ScanResult? {
    if (resultCode != Activity.RESULT_OK || intent == null) return null
    val value = intent.getStringExtra(ScanContract.EXTRA_VALUE) ?: return null
    val formatName = intent.getStringExtra(ScanContract.EXTRA_FORMAT_NAME) ?: return null
    val description = intent.getStringExtra(ScanContract.EXTRA_DESCRIPTION)
    return ScanResult(value, formatName, description, parseWarnings(intent), parseDni(intent))
}

/** [ScanResult.dni] from its extras, or null unless every required one is present and the dates are real. */
private fun parseDni(intent: Intent): ScanDni? {
    fun text(key: String) = intent.getStringExtra(key)

    fun date(key: String) = text(key)?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
    return ScanDni(
        procedureNumber = text(ScanContract.EXTRA_DNI_PROCEDURE_NUMBER) ?: return null,
        surnames = text(ScanContract.EXTRA_DNI_SURNAMES) ?: return null,
        givenNames = text(ScanContract.EXTRA_DNI_GIVEN_NAMES) ?: return null,
        sex = text(ScanContract.EXTRA_DNI_SEX) ?: return null,
        documentNumber = text(ScanContract.EXTRA_DNI_DOCUMENT_NUMBER) ?: return null,
        copyLetter = text(ScanContract.EXTRA_DNI_COPY_LETTER) ?: return null,
        birthDate = date(ScanContract.EXTRA_DNI_BIRTH_DATE) ?: return null,
        issueDate = date(ScanContract.EXTRA_DNI_ISSUE_DATE) ?: return null,
        cuilFragment = text(ScanContract.EXTRA_DNI_CUIL_FRAGMENT),
    )
}
