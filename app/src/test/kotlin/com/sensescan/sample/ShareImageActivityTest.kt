package com.sensescan.sample

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.sensescan.ui.ImageScanActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

/**
 * D3: the share target accepts images and the supported documents, forwards a shared item to
 * the image screen, and says so on screen (instead of crashing) when the sender's grant cannot
 * be forwarded.
 */
@RunWith(RobolectricTestRunner::class)
class ShareImageActivityTest {

    private val documentTypes = listOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.oasis.opendocument.text",
        "application/vnd.oasis.opendocument.spreadsheet",
        "application/vnd.oasis.opendocument.presentation",
    )

    private val uri = Uri.parse("content://sender.provider/files/1")

    @After
    fun restoreForwarding() {
        ShareImageActivity.forwardToReader = { activity, intent -> activity.startActivity(intent) }
    }

    private fun resolves(action: String, type: String): Boolean {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val probe = Intent(action).setType(type).addCategory(Intent.CATEGORY_DEFAULT)
        return context.packageManager.queryIntentActivities(probe, 0)
            .any { it.activityInfo.name == ShareImageActivity::class.java.name }
    }

    private fun share(type: String?, stream: Uri?, action: String = Intent.ACTION_SEND): Intent =
        Intent(action).apply {
            this.type = type
            if (stream != null) putExtra(Intent.EXTRA_STREAM, stream)
        }

    private fun open(intent: Intent) = Robolectric.buildActivity(ShareImageActivity::class.java, intent).create().get()

    private fun texts(view: View): List<TextView> =
        if (view is TextView) {
            listOf(view)
        } else if (view is ViewGroup) {
            (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        } else {
            emptyList()
        }

    // -- The share filter ----------------------------------------------------------------

    @Test
    fun `a single shared image, PDF or office document offers SenseScan in the share sheet`() {
        assertTrue(resolves(Intent.ACTION_SEND, "image/png"))
        documentTypes.forEach { type -> assertTrue(resolves(Intent.ACTION_SEND, type), type) }
    }

    @Test
    fun `other single shares do not offer SenseScan`() {
        assertFalse(resolves(Intent.ACTION_SEND, "text/plain"))
        assertFalse(resolves(Intent.ACTION_SEND, "application/zip"))
        assertFalse(resolves(Intent.ACTION_SEND, "application/msword"))
    }

    @Test
    fun `sharing several items is offered for images only`() {
        assertTrue(resolves(Intent.ACTION_SEND_MULTIPLE, "image/jpeg"))
        documentTypes.forEach { type -> assertFalse(resolves(Intent.ACTION_SEND_MULTIPLE, type), type) }
    }

    // -- Forwarding ------------------------------------------------------------------------

    @Test
    fun `a shared PDF is forwarded to the image screen in shared mode`() {
        val activity = open(share("application/pdf", uri))

        val started = shadowOf(activity).nextStartedActivity
        assertEquals(ImageScanActivity::class.java.name, started.component?.className)
        assertEquals(uri, started.clipData?.getItemAt(0)?.uri)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a file uri is still rejected without opening anything`() {
        val activity = open(share("application/pdf", Uri.parse("file:///sdcard/a.pdf")))

        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.isFinishing)
    }

    // -- A grant that cannot be forwarded ----------------------------------------------------

    private fun failingForward() {
        ShareImageActivity.forwardToReader = { _, _ -> throw SecurityException("grant cannot be forwarded") }
    }

    @Test
    fun `when the sender's grant cannot be forwarded a visible message is shown instead of crashing`() {
        failingForward()

        val activity = open(share("application/pdf", uri))

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull(dialog)
        assertTrue(dialog.isShowing)
        val title = texts(dialog.window!!.decorView).first { it.text.toString() == "Could not open the shared file." }
        assertTrue(ViewCompat.isAccessibilityHeading(title), "the message is the dialog's heading")
        assertFalse(activity.isFinishing, "the screen stays until the person has seen the message")
    }

    @Test
    fun `OK closes the message and the share screen`() {
        failingForward()
        val activity = open(share("image/png", uri))

        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertTrue(activity.isFinishing)
    }

    @Test
    @Config(qualifiers = "es")
    fun `the message is in Spanish`() {
        failingForward()
        open(share("application/pdf", uri))

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertTrue(texts(dialog.window!!.decorView).any { it.text.toString() == "No se pudo abrir el archivo compartido." })
    }

    @Test
    fun `a rotation while the message is up shows it again`() {
        failingForward()
        val controller = Robolectric.buildActivity(ShareImageActivity::class.java, share("application/pdf", uri)).create()
        val state = android.os.Bundle()
        controller.saveInstanceState(state)
        val first = ShadowAlertDialog.getLatestAlertDialog()
        controller.destroy()
        assertFalse(first.isShowing, "destroying the screen closes its message, no leaked window")

        val recreated: Activity = Robolectric.buildActivity(ShareImageActivity::class.java, share("application/pdf", uri)).create(state).get()

        val second = ShadowAlertDialog.getLatestAlertDialog()
        assertTrue(second.isShowing)
        assertTrue(second !== first, "a new dialog, not the old one")
        assertEquals(recreated, second.ownerActivity, "the dialog belongs to the recreated activity")
        assertFalse(recreated.isFinishing)
    }
}
