package com.sensescan.ui

import android.app.Activity
import androidx.appcompat.app.AlertDialog
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.twoFactorSecretOf

/**
 * The secret key a "Show secret key" action may reveal, or null when there is none. It is read
 * out of [rawValue] only at the moment the person taps; it is never kept, spoken, logged, copied
 * by the result's own Copy or part of the details.
 */
internal fun twoFactorSecretToShow(content: ScannedContent, rawValue: String): String? =
    if (content is ScannedContent.TwoFactorSetup && content.hasSecret) twoFactorSecretOf(rawValue) else null

/** The dialog behind "Show secret key"; its heading names the service, or the account when there is no service. */
internal fun Activity.showTwoFactorSecretDialog(setup: ScannedContent.TwoFactorSetup, secret: String, onCopied: () -> Unit): AlertDialog {
    val title = (setup.issuer ?: setup.account)?.let { getString(R.string.sensescan_two_factor_secret_title, it) }
        ?: getString(R.string.sensescan_two_factor_secret_title_blank)
    return showSecretDialog(title, secret, R.string.sensescan_two_factor_secret_copy, onCopied)
}
