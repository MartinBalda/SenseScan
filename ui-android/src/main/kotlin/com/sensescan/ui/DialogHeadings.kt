package com.sensescan.ui

import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat

/**
 * Shows the dialog with its title announced as a heading. A dialog's title heads what
 * TalkBack reads next, so it must not be read as plain text. Every SenseScan dialog with a
 * title is shown through this.
 */
fun AlertDialog.Builder.showWithHeadingTitle(): AlertDialog = show().also { dialog ->
    dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.let {
        ViewCompat.setAccessibilityHeading(it, true)
    }
}
