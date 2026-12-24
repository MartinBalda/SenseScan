package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.channels.Channel
import com.sensescan.guidance.channels.GuidanceChannels
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Found by the tester on a fresh install on a second phone -- voice guidance
 * defaulted off, so a first-time user who does not yet know to open Settings never
 * hears spoken directions. See [GuidanceChannels]'s own KDoc and test for the same
 * default at the pure-logic level; this file covers what [ChannelSettingsStore] itself
 * does with no stored preference yet, and that an already-stored choice is never
 * overridden by the new default.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChannelSettingsStoreTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `a fresh install with no stored preference defaults voice guidance on`() {
        val store = ChannelSettingsStore(context)

        assertTrue(store.load().voiceGuidance)
    }

    @Test
    fun `a previously stored false stays false, the new default never overrides it`() {
        val store = ChannelSettingsStore(context)
        store.save(GuidanceChannels(voiceGuidance = false))

        // A fresh ChannelSettingsStore instance, same underlying SharedPreferences --
        // exactly what happens across an app restart.
        assertFalse(ChannelSettingsStore(context).load().voiceGuidance)
    }

    // -- the scan screen's «Sounds» switch ----------------------

    @Test
    fun `the Sounds switch turned off and on again keeps a search ping that was off`() {
        val before = GuidanceChannels(searchPing = false)
        ChannelSettingsStore(context).save(before)

        val off = assertNotNull(ChannelSettingsStore(context).applySounds(before, enabled = false))
        val on = assertNotNull(ChannelSettingsStore(context).applySounds(off, enabled = true))

        assertTrue(on.guidanceTones)
        assertFalse(on.searchPing)
        assertEquals(on, ChannelSettingsStore(context).load())
    }

    @Test
    fun `the Sounds switch turned off and on again brings back a search ping that was on`() {
        val before = GuidanceChannels()
        ChannelSettingsStore(context).save(before)

        val off = assertNotNull(ChannelSettingsStore(context).applySounds(before, enabled = false))
        assertFalse(ChannelSettingsStore(context).load().soundsOn)
        val on = assertNotNull(ChannelSettingsStore(context).applySounds(off, enabled = true))

        assertTrue(on.guidanceTones)
        assertTrue(on.searchPing)
    }

    @Test
    fun `sounds turned on elsewhere forget what the switch silenced`() {
        val store = ChannelSettingsStore(context)
        val off = assertNotNull(store.applySounds(GuidanceChannels(), enabled = false))
        // Settings turns the tones on and off again: the switch's memory is gone.
        store.save(assertNotNull(off.with(Channel.GUIDANCE_TONES, true)))
        store.save(off)

        val on = assertNotNull(store.applySounds(off, enabled = true))

        assertTrue(on.guidanceTones)
        assertFalse(on.searchPing)
    }

    @Test
    fun `a refused Sounds switch changes nothing stored`() {
        val tonesOnly = GuidanceChannels(guidanceTones = true, haptics = false, voiceGuidance = false)
        val store = ChannelSettingsStore(context)
        store.save(tonesOnly)

        assertNull(store.applySounds(tonesOnly, enabled = false))
        assertEquals(tonesOnly, ChannelSettingsStore(context).load())
    }
}
