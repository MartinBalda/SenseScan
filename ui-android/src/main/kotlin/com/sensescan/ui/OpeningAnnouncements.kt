package com.sensescan.ui

import android.app.Activity
import android.os.SystemClock
import android.util.Log
import android.widget.TextView
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.guidance.wording.NoticeKeys

/**
 * What the camera screen says when it opens: how to use it and, after that, that the volume is too
 * low to hear the guidance. TalkBack gets both as announcements, each at its time so neither talks
 * over the title; without it the app's voice queues them, or keeps them until its engine is ready.
 *
 * With no camera to use ([cameraNotice]), that is what the person hears instead of the hint.
 *
 * Nothing is said behind the low-battery dialog ([dialogIsOpen]), which TalkBack reads by itself,
 * and the hint waits while that dialog may still open ([dialogMayCome]).
 */
internal class OpeningAnnouncements(
    private val activity: Activity,
    private val title: TextView,
    private val volumeLine: TextView,
    private val voice: SpeechRenderer,
    private val dialogIsOpen: () -> Boolean,
    private val dialogMayCome: () -> Boolean,
    private val cameraNotice: () -> String?,
) {
    private val hintStore = FirstTimeHintStore(activity.applicationContext)

    /** Set once the hint was handed over, so the resume and the engine getting ready do not both say it. */
    private var hintHandled = false

    /** The delayed TalkBack announcements while they wait to fire; see [cancelPending]. */
    private var pendingHint: Runnable? = null
    private var pendingVolume: Runnable? = null

    /** The text of [pendingVolume]; said again when the low-battery dialog closes. */
    private var volumeText: String? = null

    /** A low-volume announcement the low-battery dialog dropped; it is said once the dialog is closed. */
    private var volumeTextHeldByDialog: String? = null

    /** A low-volume text the app's voice says as soon as its engine is ready. */
    private var volumeTextForVoice: String? = null

    /** The engine starts asynchronously, so when the screen first opens it usually is not ready. */
    fun onVoiceReady() {
        volumeTextForVoice?.let { text ->
            volumeTextForVoice = null
            voice.speakTextQueued(text)
        }
        sayHint()
    }

    /** A new scan starts from its result, or the camera turned out not to work: there is something to say again. */
    fun sayAgain() {
        hintHandled = false
        sayHint()
    }

    /**
     * H4: how to use the screen, every time it opens (testers did not know what moves). The stored
     * flag is still set when the hint was really handed over, but no longer silences it.
     */
    fun sayHint() {
        if (hintHandled || pendingHint != null) return
        // The dialog's dismissal asks again.
        if (dialogIsOpen()) return
        // H9: with TalkBack on the app voice would be talked over by TalkBack announcing the
        // title and preview, so the hint goes through the accessibility system instead, a
        // moment after the title, and is marked seen only once it was handed over.
        if (activity.isTouchExplorationOn()) return announceHintLater()
        if (!voice.isReady) return
        handOver(voice::speakTextQueued)
    }

    private fun announceHintLater() {
        // Pending, not handled: it counts only once it fires with the screen resumed, and
        // cancelPending lets the next resume schedule it again.
        val holdUntil = SystemClock.elapsedRealtime() + HINT_DELAY_MILLIS + HINT_HOLD_MILLIS
        var held = false
        lateinit var announce: Runnable
        announce = Runnable {
            pendingHint = null
            if (activity.isFinishing || activity.isDestroyed) return@Runnable
            // Once handed over, TalkBack reads the hint even after a dialog's heading, so it is
            // held while the low-battery dialog may still open.
            val mayCome = cameraNotice() == null && dialogMayCome()
            if (mayCome && SystemClock.elapsedRealtime() < holdUntil) {
                held = true
                pendingHint = announce
                title.postDelayed(announce, RECHECK_MILLIS)
                return@Runnable
            }
            if (held) {
                Log.i(DIAG_TAG, if (mayCome) "scan hint: held until the cap" else "scan hint: held until the low-battery dialog could no longer open")
            }
            handOver(title::announceForAccessibility)
        }
        pendingHint = announce
        title.postDelayed(announce, HINT_DELAY_MILLIS)
    }

    private fun handOver(say: (String) -> Unit) {
        hintHandled = true
        val notice = cameraNotice()
        say(notice ?: activity.resources.wordingText(NoticeKeys.firstTime))
        if (notice == null) hintStore.markSeen()
    }

    /** Says the low-volume warning. Behind the low-battery dialog its line is on screen, and nothing speaks. */
    fun sayVolume(text: String) {
        if (dialogIsOpen()) return
        if (activity.isTouchExplorationOn()) {
            announceVolumeLater(text)
        } else if (voice.isReady) {
            voice.speakTextQueued(text)
        } else {
            volumeTextForVoice = text
        }
    }

    private fun announceVolumeLater(text: String) {
        // Posted: at the first resume the window is not attached yet, and the title and the hint go first.
        // A hint still held for the low-battery dialog keeps it waiting, so it never comes first.
        lateinit var announce: Runnable
        announce = Runnable {
            pendingVolume = null
            if (activity.isFinishing || activity.isDestroyed) return@Runnable
            if (pendingHint != null) {
                pendingVolume = announce
                volumeLine.postDelayed(announce, RECHECK_MILLIS)
                return@Runnable
            }
            volumeLine.announceForAccessibility(text)
        }
        pendingVolume = announce
        volumeText = text
        volumeLine.postDelayed(announce, HINT_DELAY_MILLIS + VOLUME_EXTRA_DELAY_MILLIS)
    }

    /**
     * Drops the TalkBack announcements still waiting, so none speaks over another screen. The hint
     * is not marked as said: the next resume, or closing the low-battery dialog, schedules it again.
     */
    fun cancelPending() {
        pendingHint?.let(title::removeCallbacks)
        pendingVolume?.let(volumeLine::removeCallbacks)
        pendingVolume = null
        pendingHint = null
    }

    /** What was waiting would be read over the low-battery dialog; the volume warning is kept for after it. */
    fun onDialogOpened() {
        if (pendingVolume != null) volumeTextHeldByDialog = volumeText
        cancelPending()
    }

    fun onDialogClosed() {
        sayHint()
        volumeTextHeldByDialog?.let { text ->
            volumeTextHeldByDialog = null
            sayVolume(text)
        }
    }

    private companion object {
        /** Diagnostic log tag the device checks read with `adb logcat -s SenseScanDiag`. */
        const val DIAG_TAG = "SenseScanDiag"

        /** How long after the title takes focus TalkBack gets before the hint. */
        const val HINT_DELAY_MILLIS = 1500L

        /** How often a held hint asks again whether the low-battery dialog may still open. */
        const val RECHECK_MILLIS = 250L

        /** The longest a hint is held for the low-battery dialog, after its usual delay. */
        const val HINT_HOLD_MILLIS = 6000L

        /** The low-volume announcement follows the hint. */
        const val VOLUME_EXTRA_DELAY_MILLIS = 2500L
    }
}
