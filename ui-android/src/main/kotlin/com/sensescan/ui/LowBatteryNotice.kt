package com.sensescan.ui

import android.app.Activity
import androidx.appcompat.app.AlertDialog

/**
 * Tells the person, once per scan session, that [torch] stays off because the battery is low: in
 * a dialog they can read on screen and on a braille display. It is modal, with a heading title and
 * one button. TalkBack reads a dialog by itself, so nothing is announced or spoken on top of it:
 * the screen pauses the search with [onOpened] and resumes it with [onClosed], whether it was
 * closed by the button or by back. Never logged.
 */
internal class LowBatteryNotice(
    private val activity: Activity,
    private val torch: ScanTorch,
    private val onOpened: () -> Unit,
    private val onClosed: () -> Unit,
) {
    /** The dialog while it is on screen; null otherwise. Settable only for a test. */
    internal var dialog: AlertDialog? = null

    /** Whether it was already read in this scan session; the screen saves it, so a rotation does not show it twice. */
    var wasShown = false

    val isOpen: Boolean get() = dialog != null

    /**
     * The darkness rule in Automatic may still open it: the battery is low, the person was not
     * told yet, and no frame came yet or dark frames are counting.
     */
    fun mayStillOpen(): Boolean = !wasShown && !isOpen && torch.mayStillWithhold()

    /** Opens it if the policy just withheld a light for a low battery. */
    fun openIfDue() {
        if (!torch.takeWithheldNotice() || wasShown || isOpen) return
        if (activity.isFinishing || activity.isDestroyed) return
        onOpened()
        dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.sensescan_low_battery_dialog_title)
            .setMessage(
                activity.getString(
                    // In the dark the notice says so: poor light may be why a code is not read.
                    if (torch.withheldInDark) {
                        R.string.sensescan_torch_withheld_low_battery_dark
                    } else {
                        R.string.sensescan_torch_withheld_low_battery
                    },
                    torch.lastBatteryLevel ?: 0,
                ),
            )
            .setPositiveButton(R.string.sensescan_low_battery_dialog_ok, null)
            .setOnDismissListener {
                dialog = null
                // Seen only once the person closed it: a rotation with it open shows it again.
                wasShown = true
                onClosed()
            }
            .showWithHeadingTitle()
    }

    /** The screen is gone: a window left open would leak, and closing it must not resume anything. */
    fun dismissSilently() {
        val open = dialog ?: return
        dialog = null
        open.setOnDismissListener(null)
        open.dismiss()
    }
}
