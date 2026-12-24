package com.sensescan.ui

import android.media.AudioTrack
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioTrack

/**
 * Makes a 16-bit `AudioTrack.write` take time under Robolectric, as a real stream does.
 *
 * `ToneRenderer` writes buffers back to back and relies on the device blocking until the
 * speaker drains them. Robolectric does not shadow the short-array write, so it returns
 * at once and every render thread a test leaves running spins a core. With dozens of
 * screens left open across the suite, those threads starved other tests and stalled
 * the whole run.
 *
 * Registered for every `:ui-android` test in `robolectric.properties`. Test-only: the
 * app's audio code is unchanged.
 */
@Implements(AudioTrack::class)
class PacedAudioTrackShadow : ShadowAudioTrack() {

    @Implementation
    protected fun native_write_short(
        audioData: ShortArray,
        offsetInShorts: Int,
        sizeInShorts: Int,
        format: Int,
        isBlocking: Boolean,
    ): Int {
        try {
            Thread.sleep(WRITE_PAUSE_MS)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        return sizeInShorts
    }

    private companion object {
        /** Long enough that a leaked render loop idles, short enough not to slow a test. */
        const val WRITE_PAUSE_MS = 10L
    }
}
