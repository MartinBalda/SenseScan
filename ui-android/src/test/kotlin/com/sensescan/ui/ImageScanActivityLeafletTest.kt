package com.sensescan.ui

import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.ui.lookup.HttpResponse
import com.sensescan.ui.lookup.HttpTransport
import com.sensescan.ui.lookup.ProductLookupClient
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * A Spanish medicine named from CIMA on [ImageScanActivity] offers the "Patient information" link
 * (the same wiring [ScanActivity] has; the link opens only after the person confirms).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanActivityLeafletTest {

    private val cimaBody = """
        {"nombre":"ENALAPRIL CINFA 10 mg COMPRIMIDOS","labtitular":"Laboratorios Cinfa S.A.","receta":true,
         "docs":[{"tipo":2,"urlHtml":"https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html","fecha":1752877813000}]}
    """.trimIndent()

    private class FakeTransport(private val response: HttpResponse) : HttpTransport {
        val urls = mutableListOf<String>()

        override fun fetch(url: String): HttpResponse {
            urls.add(url)
            return response
        }
    }

    private fun activityWithLookup(response: HttpResponse): Pair<ImageScanActivity, FakeTransport> {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()
        LookupSettingsStore(activity).setEnabled(true)
        val transport = FakeTransport(response)
        val work = mutableListOf<Runnable>()
        activity.lookupClient = ProductLookupClient(transport, Executor { it.run() }) { work.add(it) }
        activity.simulateDecodedForTest(ScannedContent.ProductNumber("8470006773819"), "8470006773819", BarcodeFormatName.EAN_13)
        work.forEach { it.run() }
        shadowOf(Looper.getMainLooper()).idle()
        return activity to transport
    }

    private fun actionButtons(activity: ImageScanActivity): List<Button> {
        val container = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        return (0 until container.childCount).mapNotNull { container.getChildAt(it) as? Button }
    }

    private fun textsIn(view: android.view.View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is android.view.ViewGroup -> (0 until view.childCount).flatMap { textsIn(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun `a Spanish medicine from CIMA offers the leaflet as a link`() {
        val (activity, transport) = activityWithLookup(HttpResponse(200, cimaBody))

        assertEquals(listOf("https://cima.aemps.es/cima/rest/medicamento?cn=677381"), transport.urls)
        val leaflet = actionButtons(activity).single { it.text.toString() == "Patient information" }
        val info = AccessibilityNodeInfoCompat.wrap(leaflet.createAccessibilityNodeInfo())
        assertEquals("Link", info.roleDescription.toString())
    }

    @Test
    fun `the leaflet link asks for confirmation naming aemps dot es before anything opens`() {
        val (activity, _) = activityWithLookup(HttpResponse(200, cimaBody))
        while (shadowOf(activity).nextStartedActivity != null) Unit

        actionButtons(activity).single { it.text.toString() == "Patient information" }.performClick()

        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.isShowing)
        val message = textsIn(dialog.window!!.decorView).joinToString(" ")
        assertTrue(message.contains("aemps.es"), "dialog message: $message")
        assertNull(shadowOf(activity).nextStartedActivity, "nothing opens before the person confirms")
    }

    @Test
    fun `a medicine CIMA does not know offers no leaflet`() {
        val (activity, _) = activityWithLookup(HttpResponse(204, ""))

        assertTrue(actionButtons(activity).none { it.text.toString() == "Patient information" })
    }
}
