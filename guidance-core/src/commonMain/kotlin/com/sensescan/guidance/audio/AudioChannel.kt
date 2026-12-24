package com.sensescan.guidance.audio

/**
 * Which of the phone's audio channels SenseScan's own voice and tones play on, and so
 * which system volume controls them («Canal de audio» in Configuración).
 *
 * [ACCESSIBILITY] is the default: the channel TalkBack speaks on, so the guidance and
 * TalkBack share one volume. [MEDIA] is for a screen reader that speaks on the media
 * volume (Jieshuo, for one), so the guidance follows the volume that reader's user
 * already controls. Vibration is not affected by this choice.
 */
enum class AudioChannel {
    ACCESSIBILITY,
    MEDIA,
    ;

    companion object {
        /** Today's channel, kept for every caller that does not choose one. */
        val DEFAULT: AudioChannel = ACCESSIBILITY
    }
}
