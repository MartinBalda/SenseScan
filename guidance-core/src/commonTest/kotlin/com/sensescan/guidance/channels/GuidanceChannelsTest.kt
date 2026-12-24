package com.sensescan.guidance.channels

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuidanceChannelsTest {

    @Test
    fun `tones - ping and vibration are on by default`() {
        val channels = GuidanceChannels()

        listOf(Channel.GUIDANCE_TONES, Channel.SEARCH_PING, Channel.HAPTICS)
            .forEach { assertTrue(channels.isEnabled(it), "$it should start enabled") }
    }

    @Test
    fun `voice guidance is on by default`() {
        // Found by the tester on a fresh install on a second phone -- was off by
        // default, so a first-time user who does not yet know to open Settings never
        // hears spoken directions.
        assertTrue(GuidanceChannels().isEnabled(Channel.VOICE_GUIDANCE))
    }

    @Test
    fun `with voice guidance on - tones and vibration may both be off`() {
        val voiceOnly = GuidanceChannels(voiceGuidance = true)
            .with(Channel.GUIDANCE_TONES, enabled = false)
            ?.with(Channel.HAPTICS, enabled = false)

        assertEquals(true, voiceOnly?.isEnabled(Channel.VOICE_GUIDANCE))
        assertEquals(false, voiceOnly?.isEnabled(Channel.GUIDANCE_TONES))
        assertEquals(false, voiceOnly?.isEnabled(Channel.HAPTICS))
    }

    @Test
    fun `turning off voice guidance when it is the only guidance left is refused`() {
        val voiceOnly = GuidanceChannels(guidanceTones = false, haptics = false, voiceGuidance = true)

        assertNull(voiceOnly.with(Channel.VOICE_GUIDANCE, enabled = false))
    }

    @Test
    fun `guidance tones can be turned off while vibration stays on`() {
        val channels = GuidanceChannels().with(Channel.GUIDANCE_TONES, enabled = false)

        assertEquals(false, channels?.isEnabled(Channel.GUIDANCE_TONES))
        assertEquals(true, channels?.isEnabled(Channel.HAPTICS))
    }

    @Test
    fun `vibration can be turned off while guidance tones stay on`() {
        val channels = GuidanceChannels().with(Channel.HAPTICS, enabled = false)

        assertEquals(false, channels?.isEnabled(Channel.HAPTICS))
    }

    @Test
    fun `turning off the last guidance channel is refused`() {
        val tonesOff = GuidanceChannels(guidanceTones = false, voiceGuidance = false)

        assertNull(tonesOff.with(Channel.HAPTICS, enabled = false))
    }

    @Test
    fun `turning off guidance tones is refused when vibration is already off`() {
        val hapticsOff = GuidanceChannels(haptics = false, voiceGuidance = false)

        assertNull(hapticsOff.with(Channel.GUIDANCE_TONES, enabled = false))
    }

    @Test
    fun `the search ping can be turned off whatever else is on`() {
        val tonesOff = GuidanceChannels(guidanceTones = false)

        val channels = tonesOff.with(Channel.SEARCH_PING, enabled = false)

        assertEquals(false, channels?.isEnabled(Channel.SEARCH_PING))
    }

    @Test
    fun `turning a channel on is always allowed`() {
        val channels = GuidanceChannels(guidanceTones = false, searchPing = false)

        assertEquals(true, channels.with(Channel.GUIDANCE_TONES, enabled = true)?.isEnabled(Channel.GUIDANCE_TONES))
    }

    @Test
    fun `a refused change leaves the original untouched`() {
        val tonesOff = GuidanceChannels(guidanceTones = false)
        tonesOff.with(Channel.HAPTICS, enabled = false)

        assertTrue(tonesOff.isEnabled(Channel.HAPTICS))
        assertFalse(tonesOff.isEnabled(Channel.GUIDANCE_TONES))
    }

    @Test
    fun `sounds count as on when either tones or the ping is on`() {
        assertTrue(GuidanceChannels(guidanceTones = false, searchPing = true).soundsOn)
        assertTrue(GuidanceChannels(guidanceTones = true, searchPing = false).soundsOn)
        assertFalse(GuidanceChannels(guidanceTones = false, searchPing = false).soundsOn)
    }

    @Test
    fun `turning sounds off silences both tones and the ping`() {
        val channels = GuidanceChannels().withSounds(enabled = false)

        assertEquals(false, channels?.isEnabled(Channel.GUIDANCE_TONES))
        assertEquals(false, channels?.isEnabled(Channel.SEARCH_PING))
        assertEquals(true, channels?.isEnabled(Channel.HAPTICS))
    }

    @Test
    fun `turning sounds on restores what the switch silenced so a search ping turned off stays off`() {
        val before = GuidanceChannels(searchPing = false)
        val silenced = assertNotNull(before.withSounds(enabled = false))

        val channels = silenced.withSounds(enabled = true, restore = before.sounds)

        assertEquals(true, channels?.isEnabled(Channel.GUIDANCE_TONES))
        assertEquals(false, channels?.isEnabled(Channel.SEARCH_PING))
    }

    @Test
    fun `turning sounds on restores both tones and the ping when both were on`() {
        val before = GuidanceChannels()
        val silenced = assertNotNull(before.withSounds(enabled = false))

        val channels = silenced.withSounds(enabled = true, restore = before.sounds)

        assertEquals(true, channels?.isEnabled(Channel.GUIDANCE_TONES))
        assertEquals(true, channels?.isEnabled(Channel.SEARCH_PING))
    }

    @Test
    fun `turning sounds on with nothing remembered turns on only the guidance tones`() {
        val channels = GuidanceChannels(guidanceTones = false, searchPing = false).withSounds(enabled = true)

        assertEquals(true, channels?.isEnabled(Channel.GUIDANCE_TONES))
        assertEquals(false, channels?.isEnabled(Channel.SEARCH_PING))
    }

    @Test
    fun `a remembered state with no sound on is ignored so turning sounds on is never silent`() {
        val off = GuidanceSounds(guidanceTones = false, searchPing = false)

        val channels = GuidanceChannels(guidanceTones = false, searchPing = false).withSounds(enabled = true, restore = off)

        assertEquals(true, channels?.soundsOn)
    }

    @Test
    fun `turning sounds off is refused when tones are the only guidance left`() {
        val tonesOnly = GuidanceChannels(guidanceTones = true, haptics = false, voiceGuidance = false)

        assertNull(tonesOnly.withSounds(enabled = false))
    }

    @Test
    fun `turning sounds off is allowed when voice guidance remains`() {
        val tonesAndVoice = GuidanceChannels(guidanceTones = true, haptics = false, voiceGuidance = true)

        assertEquals(false, tonesAndVoice.withSounds(enabled = false)?.soundsOn)
    }

    @Test
    fun `a configuration with no guidance channel cannot be built`() {
        assertFailsWith<IllegalArgumentException> {
            GuidanceChannels(guidanceTones = false, haptics = false, voiceGuidance = false)
        }
    }

    @Test
    fun `omitting voiceGuidance leaves it on - so tones and haptics may both be off`() {
        // VoiceGuidance now defaults to true, so a caller that only names
        // guidanceTones and haptics still gets a buildable, valid configuration.
        val channels = GuidanceChannels(guidanceTones = false, haptics = false)

        assertTrue(channels.isEnabled(Channel.VOICE_GUIDANCE))
    }
}
