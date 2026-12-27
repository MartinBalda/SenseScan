package com.sensescan.ui

import android.app.Activity
import android.content.Intent
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.guidance.result.returnsAtOnce as coreReturnsAtOnce

/** Set by a contract built with `returnAtOnce = true`; absent, the screens wait as always. */
private const val EXTRA_RETURN_AT_ONCE = "com.sensescan.ui.EXTRA_SCAN_RETURN_AT_ONCE"

/** The launching intent of a contract, asking for the answer at once when [asked]. */
internal fun Intent.returningAtOnce(asked: Boolean): Intent = if (asked) putExtra(EXTRA_RETURN_AT_ONCE, true) else this

/**
 * Whether the only code read, [content], goes back to the caller without the result screen: the
 * caller asked for it and the shared core finds nothing the person should know first.
 * [wholeSourceRead] is false for a document read only in part.
 */
internal fun Activity.returnsAtOnce(content: ScannedContent, wholeSourceRead: Boolean = true): Boolean = coreReturnsAtOnce(
    requested = intent.getBooleanExtra(EXTRA_RETURN_AT_ONCE, false),
    codesRead = 1,
    wholeSourceRead = wholeSourceRead,
    content = content,
    today = todayAsGs1Date(),
)

/**
 * Closes the screen with the same result "Accept and go back" would give. Nothing is said, since
 * closing would cut it: the vibration of the read, which goes on after the screen is gone, is the
 * confirmation, and the caller says what comes next. No product is looked up either.
 */
internal fun Activity.returnAtOnce(value: String, formatName: BarcodeFormatName?, content: ScannedContent, haptics: HapticRenderer) {
    val opensIn = ContentActions.resolveLinkApp(packageManager, content)?.name
    val description = contentDescriptionFor(resources, content, formatName, opensIn = opensIn)
    setResult(Activity.RESULT_OK, ScanContract.resultIntent(imageScanUsedResult(resources, value, formatName, description, content)))
    haptics.leavePlaying()
    finish()
}
