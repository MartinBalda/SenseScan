package com.sensescan.ui

import android.view.View
import android.widget.Button
import android.widget.TextView
import com.sensescan.feedback.speech.SpeechRenderer

/**
 * "Read details" on both scan screens: says the details of the result, with one voice at a time.
 * That is TalkBack when it is on, and otherwise the app voice, which the same button then stops.
 *
 * [details] is what the result shows right now, empty when there is no result. The app voice is
 * told to get ready with [beforeSpeaking], and [afterSpeaking] runs once it has the text.
 */
internal class DetailsReader(
    private val button: Button,
    private val resultText: TextView,
    private val voice: SpeechRenderer,
    private val details: () -> ResultDetailLines,
    private val beforeSpeaking: () -> Unit = {},
    private val afterSpeaking: () -> Unit = {},
) {
    private val store = DetailsReadingStore(button.context.applicationContext)

    /** True from when the app voice gets the details until they finish or are dropped. */
    private var speaking = false

    init {
        button.setOnClickListener { onPressed() }
        button.setActionIcon(R.drawable.sensescan_ic_practice_22)
    }

    /** The button shows whenever the result has details to read. */
    fun updateButton() {
        button.visibility = if (details().all.isEmpty()) View.GONE else View.VISIBLE
    }

    /** The Settings switch: the details follow the result's sentence, which was just said. */
    fun readAfterResult() {
        if (!store.isEnabled()) return
        // TalkBack reads the sentence from the focus, which moves two steps later.
        if (button.context.isTouchExplorationOn()) resultText.post { resultText.post(::announce) } else speak(queued = true)
    }

    private fun onPressed() {
        if (button.context.isTouchExplorationOn()) {
            announce()
        } else if (speaking) {
            voice.stop()
            setSpeaking(false)
        } else {
            speak(queued = false)
        }
    }

    private fun announce() {
        val text = details().spokenText()
        if (text.isNotEmpty()) resultText.announceForAccessibility(text)
    }

    /** [queued] waits for what is being said; a press interrupts it. */
    private fun speak(queued: Boolean) {
        val text = details().spokenText()
        if (text.isEmpty()) return
        beforeSpeaking()
        setSpeaking(voice.speakDetails(text, queued) { setSpeaking(false) })
        afterSpeaking()
    }

    private fun setSpeaking(speaking: Boolean) {
        this.speaking = speaking
        button.setText(if (speaking) R.string.sensescan_stop_reading_button else R.string.sensescan_read_details_button)
    }
}
