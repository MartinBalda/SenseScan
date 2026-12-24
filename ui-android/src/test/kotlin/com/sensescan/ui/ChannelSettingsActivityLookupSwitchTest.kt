package com.sensescan.ui

import android.widget.Switch
import android.widget.TextView
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The product lookup switch on [ChannelSettingsActivity]: off by default (acceptance
 * criterion 1 -- "with the switch off, nothing is sent"), persisted through
 * [LookupSettingsStore] exactly like the other switches on this screen persist through
 * [ChannelSettingsStore], and its wording in both languages.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChannelSettingsActivityLookupSwitchTest {

    @Test
    fun `the lookup switch is off by default`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertFalse(activity.findViewById<Switch>(R.id.lookupSwitch).isChecked)
    }

    @Test
    fun `turning the switch on persists it to LookupSettingsStore`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        activity.findViewById<Switch>(R.id.lookupSwitch).isChecked = true

        assertTrue(LookupSettingsStore(activity).isEnabled())
    }

    @Test
    fun `turning the switch back off persists it too`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()
        val switchView = activity.findViewById<Switch>(R.id.lookupSwitch)
        switchView.isChecked = true

        switchView.isChecked = false

        assertFalse(LookupSettingsStore(activity).isEnabled())
    }

    @Test
    fun `a previously saved on choice is restored when the screen opens`() {
        val prewarm = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()
        LookupSettingsStore(prewarm).setEnabled(true)

        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertTrue(activity.findViewById<Switch>(R.id.lookupSwitch).isChecked)
    }

    @Test
    fun `the switch label and its explanation read in English`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals(
            activity.getString(R.string.sensescan_lookup_switch),
            activity.findViewById<Switch>(R.id.lookupSwitch).text,
        )
        assertEquals(
            "Sends the barcode number to Open Food Facts and its sister databases (beauty, pet food and other products) to name the product. Spanish medicines are looked up in CIMA (AEMPS) by their national code.",
            activity.findViewById<TextView>(R.id.lookupSwitchDescription).text,
        )
    }

    @Config(qualifiers = "es")
    @Test
    fun `the switch label and its explanation read in Spanish`() {
        val activity = Robolectric.buildActivity(ChannelSettingsActivity::class.java).create().get()

        assertEquals(
            "Buscar productos en internet",
            activity.findViewById<Switch>(R.id.lookupSwitch).text,
        )
        assertEquals(
            "Envía el número del código de barras a Open Food Facts y a sus bases hermanas (cosméticos, comida para mascotas y otros productos) para identificar el producto. Los medicamentos españoles se buscan en CIMA (AEMPS) por su código nacional.",
            activity.findViewById<TextView>(R.id.lookupSwitchDescription).text,
        )
    }
}
