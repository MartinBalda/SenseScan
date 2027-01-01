package com.sensescan.ui

import android.content.Context
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductCache
import com.sensescan.ui.lookup.personalLabelsFile
import com.sensescan.ui.lookup.ProductLookupResult
import com.sensescan.ui.lookup.productCacheFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * "Clear saved data" on [ChannelSettingsActivity]: a button (an action, not a link), a
 * confirmation, and an announced result. Cancel changes nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class ChannelSettingsActivityClearSavedDataTest {

    private val sprite = ProductLookupResult.Found("Sprite Zero", "Coca-Cola", "2.25 L")

    private fun activity(): ChannelSettingsActivity =
        Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().start().resume().visible().get()

    private fun save(activity: ChannelSettingsActivity) =
        ProductCache(productCacheFile(activity)).put("7790895000997", false, sprite, 1)

    private fun saved(activity: ChannelSettingsActivity) =
        ProductCache(productCacheFile(activity)).get("7790895000997", false)

    private fun announcements(activity: ChannelSettingsActivity): List<String> {
        val manager = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        return manager.sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
            .flatMap { it.text.map(CharSequence::toString) }
    }

    private fun talkBackOn(activity: ChannelSettingsActivity) {
        val manager = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    @Test
    fun `the clear button is a real button at least 48dp tall, and the screen offers no such link`() {
        val activity = activity()
        val button = activity.findViewById<Button>(R.id.clearSavedDataButton)

        assertNotNull(button)
        assertEquals("Clear saved data", button.text.toString())
        val minHeightDp = button.minHeight / activity.resources.displayMetrics.density
        assertTrue(minHeightDp >= 48f, "min height was $minHeightDp dp")
    }

    @Test
    fun `a short line under the button says what is saved`() {
        val activity = activity()

        assertEquals(
            "Products looked up are saved on this phone for 30 days so they can be read again without internet. " +
                "The names you give to products are saved until you delete them. " +
                "PDFs you open from a link stay in SenseScan's temporary storage. " +
                "\"Clear saved data\" deletes all of this, but not the PDFs you saved to Downloads.",
            activity.findViewById<TextView>(R.id.clearSavedDataDescription).text.toString(),
        )
    }

    @Test
    fun `pressing the button asks first and deletes nothing yet`() {
        val activity = activity()
        save(activity)

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()

        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.isShowing)
        assertEquals(
            "Delete the product data, the names and the downloaded PDFs saved on this phone?",
            dialog.findViewById<TextView>(android.R.id.message)?.text.toString(),
        )
        assertEquals("Delete", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals("Cancel", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
        assertNotNull(saved(activity))
    }

    @Test
    fun `confirming deletes the saved products and announces it`() {
        val activity = activity()
        talkBackOn(activity)
        save(activity)

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertNull(saved(activity))
        assertFalse(productCacheFile(activity).exists())
        assertEquals(listOf("Saved data deleted."), announcements(activity))
    }

    @Test
    fun `confirming also deletes the personal labels`() {
        val activity = activity()
        val labels = PersonalLabelStore(personalLabelsFile(activity))
        labels.put("7790895000997", "Jabón Dove")

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertNull(labels.get("7790895000997"))
        assertFalse(personalLabelsFile(activity).exists())
    }

    @Test
    fun `confirming also deletes the downloaded PDFs, and cancelling keeps them`() {
        val activity = activity()
        val pdf = java.io.File(activity.cacheDir, "pdf/7f1c/leaflet.pdf").apply { parentFile?.mkdirs(); writeText("%PDF-1.4") }

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(pdf.exists())

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(pdf.exists())
    }

    @Test
    fun `cancelling keeps the personal labels`() {
        val activity = activity()
        val labels = PersonalLabelStore(personalLabelsFile(activity))
        labels.put("7790895000997", "Jabón Dove")

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Jabón Dove", labels.get("7790895000997"))
    }

    @Test
    fun `cancelling keeps the saved products and announces nothing`() {
        val activity = activity()
        talkBackOn(activity)
        save(activity)

        activity.findViewById<Button>(R.id.clearSavedDataButton).performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(sprite, saved(activity)?.product)
        assertEquals(emptyList(), announcements(activity))
    }

    @Config(qualifiers = "es")
    @Test
    fun `the strings read in Spanish`() {
        val activity = activity()
        val button = activity.findViewById<Button>(R.id.clearSavedDataButton)
        assertEquals("Borrar datos guardados", button.text.toString())
        assertEquals(
            "Los productos que buscas se guardan en este teléfono por 30 días, para poder leerlos de nuevo sin internet. " +
                "Los nombres que les pones a los productos se guardan hasta que los borres. " +
                "Los PDF que abres desde un enlace quedan en la memoria temporal de SenseScan. " +
                "\"Borrar datos guardados\" borra todo esto, pero no los PDF que guardaste en Descargas.",
            activity.findViewById<TextView>(R.id.clearSavedDataDescription).text.toString(),
        )
        talkBackOn(activity)
        save(activity)

        button.performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(
            "¿Borrar los datos de productos, los nombres y los PDF descargados que se guardaron en este teléfono?",
            dialog.findViewById<TextView>(android.R.id.message)?.text.toString(),
        )
        assertEquals("Borrar", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals("Cancelar", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("Datos guardados borrados."), announcements(activity))
    }
}
