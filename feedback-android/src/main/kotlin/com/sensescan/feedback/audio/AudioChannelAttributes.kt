package com.sensescan.feedback.audio

import android.media.AudioAttributes
import com.sensescan.guidance.audio.AudioChannel

/** Attributes for sound of [contentType] on this channel's [AudioAttributes] usage. */
internal fun AudioChannel.audioAttributes(contentType: Int): AudioAttributes = AudioAttributes.Builder()
    .setUsage(
        when (this) {
            AudioChannel.ACCESSIBILITY -> AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY
            AudioChannel.MEDIA -> AudioAttributes.USAGE_MEDIA
        },
    )
    .setContentType(contentType)
    .build()
