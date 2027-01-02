package com.sensescan.sample

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import com.sensescan.ui.ImageScanActivity

/**
 * The share target a system share sheet shows as "Read with SenseScan" /
 * "Leer con SenseScan" for any image mime type, and for a PDF, a Word, PowerPoint or
 * Excel document and a LibreOffice document. This is the host-owned `ACTION_SEND` /
 * `ACTION_SEND_MULTIPLE` intent filter that [ImageScanActivity.intentForSharedImage]'s
 * KDoc says the library deliberately does not register itself, so :ui-android never
 * adds itself to another app's share menu without this app's own explicit say.
 *
 * `ACTION_SEND_MULTIPLE` stays images only (see the manifest): several documents at once
 * have no useful single answer, and offering SenseScan for them would only tell the person
 * that all but the first were ignored. One document at a time is the simple, predictable rule.
 *
 * This screen has almost no UI of its own: it reads the shared Uri, hands it to
 * [ImageScanActivity] in shared mode (which tells an image from a document), and finishes
 * immediately. The one exception is a share it cannot forward: the sender's read grant can
 * fail to carry over, and then a dialog says "Could not open the shared file." (visible,
 * and read by TalkBack as the dialog opens) rather than the app crashing. It deliberately
 * extends the plain platform [Activity] rather than
 * [androidx.appcompat.app.AppCompatActivity]: it shows nothing, so it needs none of
 * AppCompat's theming, and `@android:style/Theme.Translucent.NoTitleBar` (declared in the
 * manifest) is a plain platform theme that AppCompatActivity would refuse to start under.
 * This is the one deliberate exception to "every new activity declares a SenseScan theme
 * explicitly" in this codebase: there is nothing here for that theme to style.
 *
 * Only the first shared item is read (see [ImageScanActivity]'s KDoc on shared mode);
 * with `ACTION_SEND_MULTIPLE`, [sharedImageCount] still reports how many were offered so
 * the outcome screen can say so. Shared content is untrusted: only a `content://` Uri is
 * forwarded (see [isAcceptableSharedImageUri]); anything else finishes silently with a
 * log line rather than being opened. No storage permission is requested or needed --
 * [ImageScanActivity] reads through the `content://` grant alone.
 */
class ShareImageActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uris = sharedImageUris(intent)
        val firstUri = uris.firstOrNull()
        if (firstUri == null || !isAcceptableSharedImageUri(firstUri)) {
            if (firstUri != null) {
                Log.w(TAG, "Rejected shared item with untrusted scheme: ${firstUri.scheme}")
            }
            finish()
            return
        }

        try {
            forwardToReader(this, ImageScanActivity.intentForSharedImage(this, firstUri, sharedImageCount = uris.size))
        } catch (denied: SecurityException) {
            // The sender's read grant cannot be handed on. Say so instead of crashing; the Uri is not logged.
            Log.w(TAG, "The shared item's read grant could not be forwarded")
            showOpenFailed()
            return
        }
        finish()
    }

    private var openFailedDialog: AlertDialog? = null

    override fun onDestroy() {
        // A rotation recreates this screen: the old message must not leak its window.
        openFailedDialog?.dismiss()
        openFailedDialog = null
        super.onDestroy()
    }

    private fun showOpenFailed() {
        val message = getString(R.string.share_open_failed)
        val dialog = AlertDialog.Builder(this)
            .setTitle(message)
            .setPositiveButton(android.R.string.ok) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
        dialog.setOwnerActivity(this)
        openFailedDialog = dialog
        // The platform dialog title is a plain TextView on the oldest supported versions: make it a heading.
        dialog.window?.decorView?.let { root -> findText(root, message)?.let { ViewCompat.setAccessibilityHeading(it, true) } }
    }

    private fun findText(view: View, text: String): TextView? {
        if (view is TextView && view.text.toString() == text) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) findText(view.getChildAt(index), text)?.let { return it }
        }
        return null
    }

    /** `EXTRA_STREAM` holds one Uri for `ACTION_SEND`, or a list for `ACTION_SEND_MULTIPLE`. */
    private fun sharedImageUris(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()

        else ->
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.let { uri -> listOf(uri) }
                .orEmpty()
    }

    companion object {
        private const val TAG = "ShareImageActivity"

        /** Test seam: how the shared item reaches the reading screen. `startActivity` throws when the grant cannot be forwarded. */
        internal var forwardToReader: (Activity, Intent) -> Unit = { activity, intent -> activity.startActivity(intent) }
    }
}
