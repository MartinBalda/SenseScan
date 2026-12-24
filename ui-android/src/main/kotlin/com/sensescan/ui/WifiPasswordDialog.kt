package com.sensescan.ui

import android.app.Activity
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.wifiPasswordOf

/**
 * The password a "Show password" action may reveal, or null when there is nothing to
 * show (an open network, or a code whose password is empty). It is read out of [rawValue]
 * only at the moment the person taps; it is never kept, spoken, logged or part of the details.
 */
internal fun wifiPasswordToShow(content: ScannedContent, rawValue: String): String? =
    if (content is ScannedContent.Wifi && content.hasPassword) wifiPasswordOf(rawValue) else null

/**
 * The dialog behind "Show password". The heading names the network, the message is the
 * password exactly as it is (selectable, and read by TalkBack as plain text), "Copy password"
 * puts only the password on a sensitive clip and then calls [onCopied] so the screen can
 * confirm it the way its own Copy does. The app voice says nothing here.
 */
internal fun Activity.showWifiPasswordDialog(wifi: ScannedContent.Wifi, password: String, onCopied: () -> Unit): AlertDialog {
    val title = if (wifi.ssid.isBlank()) {
        getString(R.string.sensescan_wifi_password_title_blank)
    } else {
        getString(R.string.sensescan_wifi_password_title, wifi.ssid)
    }
    return showSecretDialog(title, password, R.string.sensescan_wifi_password_copy, onCopied)
}

/**
 * The dialog behind "Show password" and "Show secret key": a heading [title], the [secret] exactly as
 * it is (selectable, and read by TalkBack as plain text), and [copyLabel], which puts only the
 * secret on a sensitive clip and then calls [onCopied]. The app voice says nothing here.
 */
internal fun Activity.showSecretDialog(title: String, secret: String, @StringRes copyLabel: Int, onCopied: () -> Unit): AlertDialog =
    AlertDialog.Builder(this)
        .setTitle(title)
        .setMessage(secret)
        .setPositiveButton(R.string.sensescan_pdf_close, null)
        .setNegativeButton(copyLabel) { _, _ ->
            copyResultToClipboard(CopyableResult(secret, sensitive = true))
            onCopied()
        }
        .showWithHeadingTitle()
        .also { dialog ->
            dialog.findViewById<TextView>(android.R.id.message)?.apply {
                setTextIsSelectable(true)
                // Use the room the dialog already had to set the key apart from the title.
                setPadding(paddingLeft, resources.getDimensionPixelSize(R.dimen.sensescan_secret_dialog_key_gap), paddingRight, paddingBottom)
            }
        }
