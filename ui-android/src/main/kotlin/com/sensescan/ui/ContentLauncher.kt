package com.sensescan.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.wording.OutcomeKeys

/**
 * Starts what the actions of a result open, for [ScanActivity] and [ImageScanActivity]: links, the
 * Wi-Fi dialog and any other app. Every action is reached only through an explicit tap (a button
 * or a dialog's "Open"), never automatically.
 *
 * What it has to tell the person goes through [say], the screen's own way of speaking. Build it
 * with the activity, as [androidx.activity.ComponentActivity.registerForActivityResult] requires.
 */
internal class ContentLauncher(private val activity: AppCompatActivity, private val say: (String) -> Unit) {

    private val addNetworkLauncher =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult(), ::onAddNetworkResult)

    /**
     * What [content] can be used for, in the order a result offers it, each wired to what it opens.
     * [rawValue] is only read at a tap, so a Wi-Fi password or a secret key is never kept.
     * [onOpenLink] asks before opening a link; [onCopied] confirms a password or a key copied.
     */
    fun actionsFor(
        content: ScannedContent,
        rawValue: String,
        linkApp: LinkApp?,
        onOpenLink: (ScannedContent.WebLink) -> Unit,
        onCopied: () -> Unit,
    ): List<ResultActionSpec> = activity.contentActionSpecs(
        content,
        rawValue,
        opensIn = { link -> linkApp?.nameFor(link.url) },
        handlers = ContentActionHandlers(
            openLink = onOpenLink,
            connectWifi = { wifi -> connectToWifi(wifi, rawValue) },
            showWifiPassword = { wifi, password -> activity.showWifiPasswordDialog(wifi, password, onCopied) },
            showTwoFactorSecret = { setup, secret -> activity.showTwoFactorSecretDialog(setup, secret, onCopied) },
            perform = { intent -> open(intent) },
        ),
    )

    /** Starts [intent] and returns whether it started; without an app for it, says so. */
    fun open(intent: Intent): Boolean = sayingWhenNoApp { activity.startActivity(intent) }

    /**
     * "Open link"'s confirmation: names the real host and every warning
     * [ContentActions.openLinkDialogMessage] found before anything opens, per the feature's
     * "announce first, act never" rule. Only "Open" does anything, through [onOpen]; "Cancel" (or
     * leaving the dialog) does nothing, and nothing is requested before "Open".
     */
    fun confirmOpenLink(link: ScannedContent.WebLink, linkApp: LinkApp?, onOpen: (String) -> Unit) {
        AlertDialog.Builder(activity)
            .setMessage(ContentActions.openLinkDialogMessage(activity.resources, link, linkApp?.nameFor(link.url)))
            .setPositiveButton(R.string.sensescan_open_link_dialog_open) { _, _ -> onOpen(link.url) }
            .setNegativeButton(R.string.sensescan_open_link_dialog_cancel, null)
            .show()
    }

    /** The app the person chose for [url], or the browser; [PdfLinkFlow] falls back to it for anything that is not a PDF. */
    fun openLink(url: String, linkApp: LinkApp?) {
        open(linkApp?.openIntentFor(url) ?: ContentActions.openLinkIntent(url, null))
    }

    /**
     * "Connect": Android's own add-network confirmation from API 30 (see
     * [ContentActions.canSuggestWifiNetwork]); below that, or for a security type suggestions
     * cannot express (WEP, unknown), this only opens plain Wi-Fi settings and tells the user which
     * network to choose there -- the password is never touched in that fallback at all.
     *
     * The system dialog must be started *for a result*, not with plain
     * [android.app.Activity.startActivity] -- on Android 11, `Settings`' own
     * `AddAppNetworksActivity` reads the calling package to decide who is asking, which a plain
     * `startActivity` never supplies, so the dialog finished itself in about 40 ms with nothing
     * shown (found by the tester on a Moto G9 Plus). See [onAddNetworkResult] for the second half.
     */
    fun connectToWifi(wifi: ScannedContent.Wifi, rawValue: String) {
        val addNetwork = if (ContentActions.canSuggestWifiNetwork(wifi.security)) ContentActions.wifiAddNetworkIntent(wifi, rawValue) else null
        if (addNetwork != null) {
            sayingWhenNoApp { addNetworkLauncher.launch(addNetwork) }
        } else if (open(ContentActions.wifiSettingsIntent())) {
            say(activity.resources.wordingText(OutcomeKeys.wifiChooseNetwork, wifi.ssid))
        }
    }

    /**
     * For a network already saved on the phone, Android's add-network dialog shows nothing at all
     * and finishes at once -- found by the tester with an invented network still working while a
     * real, already-saved one did not. Only
     * [ALREADY_SAVED][com.sensescan.guidance.content.WifiAddOutcome.ALREADY_SAVED] and
     * [FAILED][com.sensescan.guidance.content.WifiAddOutcome.FAILED] are said here, since those
     * are the two outcomes with no dialog of their own to have told the user already -- see
     * [ContentActions.wifiAddResultMessage].
     */
    private fun onAddNetworkResult(result: ActivityResult) {
        ContentActions.wifiAddResultMessage(activity.resources, result.resultCode, result.data)?.let(say)
    }

    private fun sayingWhenNoApp(start: () -> Unit): Boolean = try {
        start()
        true
    } catch (error: ActivityNotFoundException) {
        say(activity.resources.wordingText(OutcomeKeys.noApp))
        false
    }
}
