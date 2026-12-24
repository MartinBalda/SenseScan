package com.sensescan.ui

import androidx.appcompat.widget.Toolbar
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** Settings names its up arrow with the library's own words, not AppCompat's ("Desplazarse hacia arriba"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsUpArrowLabelTest {

    private fun label() = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()
        .findViewById<Toolbar>(R.id.toolbar).navigationContentDescription.toString()

    @Test
    @Config(sdk = [34], qualifiers = "en")
    fun `Settings says Navigate up`() = assertEquals("Navigate up", label())

    @Test
    @Config(sdk = [34], qualifiers = "es")
    fun `Settings says Navegar hacia arriba`() = assertEquals("Navegar hacia arriba", label())
}
