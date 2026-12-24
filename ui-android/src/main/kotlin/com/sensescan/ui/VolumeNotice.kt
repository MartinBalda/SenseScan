package com.sensescan.ui

import android.content.Context
import android.media.AudioManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.TextView
import com.sensescan.guidance.audio.AudioChannel
import com.sensescan.guidance.volume.VolumeLevel
import com.sensescan.guidance.volume.classifyVolume
import com.sensescan.guidance.wording.NoticeKeys

/** How audible the app's audio is right now. A seam so the notice does not depend on the audio service. */
fun interface VolumeStatus {
    fun level(): VolumeLevel
}

/**
 * Reads the volume of the stream the app's speech and tones really play on. On the
 * [AudioChannel.ACCESSIBILITY] channel they use `USAGE_ASSISTANCE_ACCESSIBILITY`, whose stream
 * (STREAM_ACCESSIBILITY) has a volume of its own only while an accessibility service asks for it
 * (TalkBack); otherwise it follows the media volume, so a phone with the media volume at zero is
 * silent. [talkBack] says which of the two applies. On the [AudioChannel.MEDIA] channel they play on
 * the media stream, whatever the screen reader. [channel] is read at every check, so a choice made in
 * Configuración counts as soon as the screen checks again.
 */
class AndroidVolumeStatus(
    context: Context,
    private val channel: () -> AudioChannel,
    private val talkBack: () -> Boolean,
) : VolumeStatus {

    /** Always on [AudioChannel.DEFAULT], as before the channel could be chosen. */
    constructor(context: Context, talkBack: () -> Boolean) : this(context, { AudioChannel.DEFAULT }, talkBack)

    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    override fun level(): VolumeLevel {
        val manager = audio ?: return VolumeLevel.NONE
        val onAccessibility = channel() == AudioChannel.ACCESSIBILITY && talkBack()
        val stream = if (onAccessibility) AudioManager.STREAM_ACCESSIBILITY else AudioManager.STREAM_MUSIC
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) manager.getStreamMinVolume(stream) else 0
        return classifyVolume(manager.getStreamVolume(stream), min, manager.getStreamMaxVolume(stream))
    }
}

/**
 * The visible line, and the one-time warning, for a volume too low to hear the guidance. The
 * line follows the volume on every [check] (a screen shown again after the person turned it up drops
 * it); the warning itself runs only the first time ([warned], kept across a rotation by the screen):
 * zero [vibrate]s (the screen decides whether vibration is on) and low [speak]s. Zero is never
 * spoken, nothing could be heard. Every spoken hint is also the text of [line].
 */
class VolumeNotice(
    val line: TextView,
    private val status: VolumeStatus,
    private val vibrate: () -> Unit,
    private val speak: (String) -> Unit,
) {
    /** True once this screen entry has been checked; saved and restored by the screen. */
    var warned = false

    /*
     * Volume changes while the screen is open arrive as writes to Settings.System (the volume keys and
     * the slider both persist the stream volume there), so a ContentObserver on that URI sees them with
     * only public API. VOLUME_CHANGED_ACTION is an undocumented broadcast, so it is not used.
     */
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            render(status.level())
        }
    }
    private var watching = false

    /** Follows the volume live from [check] on; only the visible line updates, nothing is said. */
    private fun watch() {
        if (watching) return
        line.context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        watching = true
    }

    /** Stops following the volume (call on pause). */
    fun stopWatching() {
        if (!watching) return
        line.context.contentResolver.unregisterContentObserver(observer)
        watching = false
    }

    private fun textFor(level: VolumeLevel): String? = when (level) {
        VolumeLevel.ZERO -> line.context.resources.wordingText(NoticeKeys.volumeZero)
        VolumeLevel.LOW -> line.context.resources.wordingText(NoticeKeys.volumeLow)
        VolumeLevel.NONE -> null
    }

    private fun render(level: VolumeLevel) {
        val text = textFor(level)
        if (text == null) {
            line.visibility = View.GONE
        } else {
            line.text = text
            line.visibility = View.VISIBLE
        }
    }

    fun check() {
        val level = status.level()
        val text = textFor(level)
        render(level)
        watch()
        if (warned) return
        warned = true
        when (level) {
            VolumeLevel.ZERO -> vibrate()
            VolumeLevel.LOW -> speak(text.orEmpty())
            VolumeLevel.NONE -> Unit
        }
    }
}
