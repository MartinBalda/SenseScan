package com.sensescan.guidance.channels

/** A feedback channel the user can switch on or off. */
enum class Channel {
    /** The tone that follows the code's position. */
    GUIDANCE_TONES,

    /** The soft ping that says the scan is running while nothing is in view. */
    SEARCH_PING,

    /** The vibration patterns. */
    HAPTICS,

    /** Spoken directions such as "left" or "closer", for users who prefer words to tones. */
    VOICE_GUIDANCE,
}

/**
 * Which feedback channels are on.
 *
 * The user can silence any channel, with one exception: guidance tones, vibration and
 * voice guidance cannot all be off, because they are the only channels that say where
 * the code is, and a scanner that finds a code without telling the user how to reach it
 * is useless to someone who cannot see the preview. The search ping is not guidance, so
 * it may always be turned off; the searching vibration still signals that the scan is
 * running.
 *
 * Voice guidance starts on: a first-time user who has not yet found the Settings
 * screen should still hear spoken directions, not only tones and vibration, from the
 * very first scan. An explicitly stored choice -- on or off -- always wins over this
 * default; the Android-side settings store (`:ui-android`'s `ChannelSettingsStore`)
 * applies it only once, for an install with nothing stored yet.
 *
 * A configuration without guidance cannot be built, and a change that would produce one
 * is refused by [with] rather than silently corrected, so the caller can tell the user
 * why the switch did not move.
 */
data class GuidanceChannels(
    val guidanceTones: Boolean = true,
    val searchPing: Boolean = true,
    val haptics: Boolean = true,
    val voiceGuidance: Boolean = true,
) {
    init {
        require(guidanceTones || haptics || voiceGuidance) {
            "guidance tones, haptics and voice guidance cannot all be off; the user would have no guidance"
        }
    }

    fun isEnabled(channel: Channel): Boolean = when (channel) {
        Channel.GUIDANCE_TONES -> guidanceTones
        Channel.SEARCH_PING -> searchPing
        Channel.HAPTICS -> haptics
        Channel.VOICE_GUIDANCE -> voiceGuidance
    }

    /** True when anything audible plays while scanning: the guidance tones or the search ping. */
    val soundsOn: Boolean get() = guidanceTones || searchPing

    /** The two sounds as they are now; what the scan screen's switch remembers when it silences them. */
    val sounds: GuidanceSounds get() = GuidanceSounds(guidanceTones = guidanceTones, searchPing = searchPing)

    /**
     * The scan screen's single «Sounds» control, so the user can silence the scan without
     * leaving it (WCAG 1.4.2). Off silences the guidance tones and the search ping together;
     * the caller keeps [sounds] from before, to pass back as [restore]. On restores [restore]
     * when it has a sound on; otherwise (the sounds were turned off in Settings) it turns on
     * only the guidance tones, so a search ping turned off on purpose stays off. Returns null
     * when that would leave no guidance, exactly like [with].
     */
    fun withSounds(enabled: Boolean, restore: GuidanceSounds? = null): GuidanceChannels? {
        if (!enabled) {
            if (!haptics && !voiceGuidance) return null
            return copy(guidanceTones = false, searchPing = false)
        }
        val back = restore?.takeIf { (it.guidanceTones || it.searchPing) && (it.guidanceTones || haptics || voiceGuidance) }
            ?: return copy(guidanceTones = true)
        return copy(guidanceTones = back.guidanceTones, searchPing = back.searchPing)
    }

    /** Returns the configuration with [channel] switched, or null when that would leave no guidance. */
    fun with(channel: Channel, enabled: Boolean): GuidanceChannels? {
        val tones = if (channel == Channel.GUIDANCE_TONES) enabled else guidanceTones
        val ping = if (channel == Channel.SEARCH_PING) enabled else searchPing
        val vibration = if (channel == Channel.HAPTICS) enabled else haptics
        val voice = if (channel == Channel.VOICE_GUIDANCE) enabled else voiceGuidance
        if (!tones && !vibration && !voice) return null
        return GuidanceChannels(guidanceTones = tones, searchPing = ping, haptics = vibration, voiceGuidance = voice)
    }
}

/** Which of the two scan sounds are on: the guidance tones and the search ping. */
data class GuidanceSounds(val guidanceTones: Boolean, val searchPing: Boolean)
