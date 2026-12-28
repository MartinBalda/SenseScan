package com.sensescan.ui

import android.app.Activity
import android.content.Intent
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.ContentWarning
import com.sensescan.guidance.result.contentWarningsWithSentences
import com.sensescan.scanner.BarcodeFormatName

/** Set by a contract built with `returnAtOnce = true`; absent, the screens wait as always. */
private const val EXTRA_RETURN_AT_ONCE = "com.sensescan.ui.EXTRA_SCAN_RETURN_AT_ONCE"

/** The launching intent of a contract, asking for the answer at once when [asked]. */
internal fun Intent.returningAtOnce(asked: Boolean): Intent = if (asked) putExtra(EXTRA_RETURN_AT_ONCE, true) else this

/** Whether the caller asked for the code, the only one or the chosen one, without the result screen. */
internal fun Activity.returnsAtOnce(): Boolean = intent.getBooleanExtra(EXTRA_RETURN_AT_ONCE, false)

/**
 * Closes the screen with the result "Accept and go back" would give, plus every warning the person
 * would have heard on the result screen; [partlyRead] is the one of a document not read whole.
 * Nothing is said, since
 * closing would cut it: the vibration of the read, which goes on after the screen is gone, is the
 * confirmation, and the caller says what comes next. No product is looked up either.
 */
internal fun Activity.returnAtOnce(
    value: String,
    formatName: BarcodeFormatName?,
    content: ScannedContent,
    haptics: HapticRenderer,
    partlyRead: String? = null,
) {
    val opensIn = ContentActions.resolveLinkApp(packageManager, content)?.name
    val description = contentDescriptionFor(resources, content, formatName, opensIn = opensIn)
    val result = imageScanUsedResult(resources, value, formatName, description, content)
    val unheard = contentWarningsWithSentences(resources.resultWording(), content).map { (warning, sentence) -> ScanWarning(kindOf(warning), sentence) } +
        listOfNotNull(partlyRead?.let { ScanWarning(ScanWarningKind.PARTLY_READ, it) })
    setResult(Activity.RESULT_OK, ScanContract.resultIntent(result.copy(warnings = result.warnings + unheard)))
    haptics.leavePlaying()
    finish()
}

private fun kindOf(warning: ContentWarning): ScanWarningKind = when (warning) {
    ContentWarning.HIDDEN_CHARACTERS -> ScanWarningKind.HIDDEN_CHARACTERS
    ContentWarning.INVALID_AMOUNT -> ScanWarningKind.INVALID_AMOUNT
    ContentWarning.EXPIRED_PRODUCT -> ScanWarningKind.EXPIRED_PRODUCT
    ContentWarning.UNREADABLE_CONTENT -> ScanWarningKind.UNREADABLE_CONTENT
}
