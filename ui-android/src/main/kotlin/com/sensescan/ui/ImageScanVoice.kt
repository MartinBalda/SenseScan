package com.sensescan.ui

import android.app.Activity
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.sensescan.feedback.speech.SpeechRenderer

/**
 * How [ImageScanActivity] says things, with one voice at a time: with touch exploration on
 * (TalkBack or an equivalent screen reader) this app's own voice stays silent, and an outcome is
 * read because accessibility focus moves to [outcomeText]; with it off, [voice] speaks, in the
 * stored voice, rate and volume.
 */
internal class ImageScanVoice(
    private val activity: Activity,
    private val outcomeText: TextView,
    private val volumeLine: TextView,
    private val voice: SpeechRenderer,
    private val settings: SpeechSettingsStore,
) {
    /**
     * A picker or a document's progress dialog has just closed: the outcome's focus waits for this
     * window to get input focus back. Asked for while the other window is still going away, it is
     * overridden when that window disappears and TalkBack falls back to "Navigate up".
     */
    var waitsForWindow = false

    /**
     * Uptime until which the outcome takes TalkBack's focus back. After a picker or the progress
     * dialog, TalkBack restores its own last focus 150-550 ms after the window returns (seen on a
     * Moto G9 Plus), even though the outcome already has it. 0 when nothing is guarded.
     */
    private var guardUntil = 0L

    /** A low-volume text said as soon as the voice's engine is ready. */
    private var volumeTextForVoice: String? = null

    init {
        guardOutcomeFocus()
    }

    /**
     * Says [text], the outcome on screen. The focus is set deliberately because the toolbar's up
     * arrow otherwise takes it after a read; a live region would then read the text twice. It is
     * requested only here, so a view recreated after a rotation does not grab it again.
     */
    fun sayOutcome(text: String) {
        if (!activity.isTouchExplorationOn()) {
            waitsForWindow = false
            speak(text)
            return
        }
        ViewCompat.setAccessibilityLiveRegion(outcomeText, ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE)
        outcomeText.text = text
        // Focus that is already on this text does not move, so TalkBack would stay silent
        // for a repeated outcome (another image, again with no code): announce it instead.
        if (outcomeText.isAccessibilityFocused) {
            // Already said: a later window focus (back from another app) must not pull focus here.
            waitsForWindow = false
            outcomeText.announceForAccessibility(text)
            return
        }
        // The other window is still closing: onWindowFocusChanged asks.
        if (waitsForWindow && !activity.hasWindowFocus()) return
        // Back from a picker or the progress dialog: TalkBack may still restore its own focus.
        val guard = waitsForWindow
        waitsForWindow = false
        focusOutcome(guard)
    }

    /** Says a message that is not the outcome, such as a missing app for an action; the outcome stays on screen. */
    fun say(text: String) {
        if (activity.isTouchExplorationOn()) outcomeText.announceForAccessibility(text) else speak(text)
    }

    /** Says the low-volume warning: TalkBack announces it; otherwise the voice queues it, or holds it until its engine is ready. */
    fun sayVolume(text: String) {
        if (activity.isTouchExplorationOn()) {
            // Posted: at the first resume the window is not attached yet.
            volumeLine.postDelayed(
                { if (!activity.isFinishing && !activity.isDestroyed) volumeLine.announceForAccessibility(text) },
                VOLUME_ANNOUNCE_DELAY_MILLIS,
            )
        } else if (voice.isReady) {
            voice.apply(settings.load())
            voice.speakTextQueued(text)
        } else {
            volumeTextForVoice = text
        }
    }

    fun onVoiceReady() {
        volumeTextForVoice?.let { text ->
            volumeTextForVoice = null
            voice.speakTextQueued(text)
        }
    }

    /** [hasOutcome] is false while an image is still being read: there is nothing to focus until its result is said. */
    fun onWindowFocusChanged(hasFocus: Boolean, hasOutcome: Boolean) {
        if (!hasFocus) guardUntil = 0L
        if (hasFocus && waitsForWindow && hasOutcome) {
            waitsForWindow = false
            focusOutcome(guard = true)
        }
    }

    private fun speak(text: String) {
        voice.apply(settings.load())
        voice.speakText(text)
    }

    /** [guard]: for [FOCUS_GUARD_MILLIS] after the move, focus taken from the outcome goes back to it. */
    private fun focusOutcome(guard: Boolean) {
        outcomeText.post {
            outcomeText.post {
                takeFocus()
                if (guard) guardUntil = SystemClock.uptimeMillis() + FOCUS_GUARD_MILLIS
            }
        }
    }

    private fun takeFocus() = outcomeText.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)

    private fun focusWasTaken() = SystemClock.uptimeMillis() < guardUntil && !outcomeText.isAccessibilityFocused

    /**
     * Watches TalkBack's focus moves on this screen. While [guardUntil] holds, a move away from the
     * outcome (TalkBack restoring the button that was focused before the picker, or the up arrow)
     * is undone. The guard is short, so a person exploring the screen is interrupted at most for
     * that moment.
     */
    private fun guardOutcomeFocus() {
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        root.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean {
                if (event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED && focusWasTaken()) {
                    outcomeText.post { if (focusWasTaken()) takeFocus() }
                }
                return super.onRequestSendAccessibilityEvent(host, child, event)
            }
        }
    }

    private companion object {
        /** How long the outcome takes focus back (TalkBack restored its own after up to ~550 ms). */
        const val FOCUS_GUARD_MILLIS = 1500L
        const val VOLUME_ANNOUNCE_DELAY_MILLIS = 600L
    }
}
