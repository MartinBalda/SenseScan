package com.sensescan.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.wifiPasswordOf

/**
 * M1: what "Copy" puts on the clipboard for a result screen -- the decoded content first
 * (the same sentence the screen shows and speaks, without its "Scanned:" prefix), then
 * every detail line the result shows at that moment, one item per line. It is built from
 * the strings the screen already holds, so it is in SenseScan's language, includes the
 * product lookup lines once they have arrived, and never includes the "Product lookup is
 * off" hint (it is not a detail line).
 *
 * The one secret it can carry is a Wi-Fi network's password: when the scanned code has one,
 * it is added as the last line, labelled ("Password: ..."), and the clip is marked sensitive
 * so the system hides its preview. An open network, or a password that could not be read
 * from the code, adds nothing and the clip stays plain.
 *
 * An Argentine DNI or a driver license is personal data, so its clip is always marked sensitive as well; nothing
 * is added to it, since the sentence and the labelled lines already hold its fields.
 *
 * Every date line (a birthday, an event, a GS1 expiry or best-before date, the DNI dates) is
 * copied in the regional numeric form ([withNumericDates]); the screen keeps its own form.
 */
internal class CopyableResult(val text: String, val sensitive: Boolean)

internal fun copyableResult(
    resources: android.content.res.Resources,
    description: String,
    detailLines: List<String>,
    content: ScannedContent?,
    rawValue: String?,
): CopyableResult {
    val password = if (content is ScannedContent.Wifi && content.hasPassword && rawValue != null) wifiPasswordOf(rawValue) else null
    val copiedLines = if (content != null) withNumericDates(resources, content, detailLines) else detailLines
    val notice = content?.let { paymentNoticeFor(resources, it) }
    val lines = listOfNotNull(notice) + copiedLines + listOfNotNull(password?.let { resources.getString(R.string.sensescan_copy_wifi_password, it) })
    return CopyableResult(copyableResultText(description, lines), sensitive = password != null || content is ScannedContent.TwoFactorSetup || content is ScannedContent.TwoFactorExport || content is ScannedContent.PasskeySignIn || content is ScannedContent.ArgentineDni || content is ScannedContent.DriverLicense || content is ScannedContent.HealthCard || content is ScannedContent.ItalianTaxCode || content is ScannedContent.BinaryData)
}

internal fun copyableResultText(description: String, detailLines: List<String>): String =
    (listOf(description) + detailLines).filter { it.isNotBlank() }.joinToString("\n")

/** The key [ClipDescription.EXTRA_IS_SENSITIVE] has from Android 13; harmless on older versions. */
private const val EXTRA_IS_SENSITIVE_KEY = "android.content.extra.IS_SENSITIVE"

/**
 * Puts [result] on the clipboard as plain text, marked sensitive when it carries a Wi-Fi
 * password, an Argentine DNI, a driver license, a health card, an Italian tax code or binary data. Android 12 shows no system "copied" toast of its own, so each screen announces
 * the copy itself. Nothing here logs the text.
 */
internal fun Context.copyResultToClipboard(result: CopyableResult) {
    val clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val label = getString(R.string.sensescan_clipboard_label)
    val clip = ClipData.newPlainText(label, result.text)
    if (result.sensitive) {
        clip.description.extras = PersistableBundle().apply {
            val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ClipDescription.EXTRA_IS_SENSITIVE else EXTRA_IS_SENSITIVE_KEY
            putBoolean(key, true)
        }
    }
    clipboardManager.setPrimaryClip(clip)
}
