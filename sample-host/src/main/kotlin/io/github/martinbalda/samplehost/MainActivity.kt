package io.github.martinbalda.samplehost

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Switch
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import com.sensescan.ui.ChannelSettingsActivity
import com.sensescan.ui.ImageScanOutcomeContract
import com.sensescan.ui.ScanOutcome
import com.sensescan.ui.ScanOutcomeContract

/** The smallest app that embeds SenseScan: it opens the guided scan or an image, and shows what came back. */
class MainActivity : ComponentActivity() {

    // Registered as properties: Android wants them before the activity starts.
    private val scan = registerForActivityResult(ScanOutcomeContract()) { show(it) }
    private val readImage = registerForActivityResult(ImageScanOutcomeContract()) { show(it) }

    // The same, for an app that wants the code as soon as it is read, without SenseScan's result screen.
    private val scanAtOnce = registerForActivityResult(ScanOutcomeContract(returnAtOnce = true)) { show(it, asCode = true) }
    private val readImageAtOnce = registerForActivityResult(ImageScanOutcomeContract(returnAtOnce = true)) { show(it, asCode = true) }

    /** The answer, from the moment it arrives until this screen is back in front. */
    private var waiting: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        waiting = savedInstanceState?.getString(WAITING)
        val atOnce = findViewById<Switch>(R.id.returnAtOnce)
        findViewById<View>(R.id.scanWithCamera).setOnClickListener { (if (atOnce.isChecked) scanAtOnce else scan).launch(Unit) }
        findViewById<View>(R.id.readFromImage).setOnClickListener { (if (atOnce.isChecked) readImageAtOnce else readImage).launch(Unit) }
        findViewById<View>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, ChannelSettingsActivity::class.java))
        }
    }

    /** With [asCode] it shows the code itself, as an app that goes on by itself would use it. */
    private fun show(outcome: ScanOutcome, asCode: Boolean = false) {
        waiting = when (outcome) {
            // `value` is the code, what an app acts on; `description` is the sentence SenseScan says.
            is ScanOutcome.Used -> with(outcome.result) {
                (listOf(if (asCode) value else description ?: "$formatName: $value") + warnings.map { it.message }).joinToString("\n")
            }
            ScanOutcome.ReadNotUsed -> getString(R.string.read_not_used)
            ScanOutcome.Cancelled -> getString(R.string.nothing_read)
            is ScanOutcome.Error -> outcome.message
        }
    }

    /** The answer is a live region: TalkBack says it when it changes, once this screen is in front. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        waiting?.let { findViewById<TextView>(R.id.answer).text = it }
        waiting = null
    }

    /** Turning the phone on the way back makes a new screen, which must not lose the answer. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(WAITING, waiting)
    }

    private companion object {
        const val WAITING = "waiting"
    }
}
