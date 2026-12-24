package com.sensescan.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pins that every test's tone render loop idles instead of spinning (see [PacedAudioTrackShadow]). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PacedAudioTrackShadowTest {

    @Test
    fun `a 16-bit stream write takes time and reports every sample written`() {
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).build())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(44_100)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setBufferSizeInBytes(4096)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        val buffer = ShortArray(512)

        val startedNs = System.nanoTime()
        val written = track.write(buffer, 0, buffer.size)
        val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000

        assertEquals(buffer.size, written)
        assertTrue("write returned after $elapsedMs ms", elapsedMs >= 5)
        track.release()
    }
}
