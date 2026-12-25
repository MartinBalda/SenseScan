package io.github.martinbalda.samplehost

import android.content.Intent
import android.os.Bundle
import android.view.View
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
    private val scan = registerForActivityResult(ScanOutcomeContract(), ::show)
    private val readImage = registerForActivityResult(ImageScanOutcomeContract(), ::show)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.scanWithCamera).setOnClickListener { scan.launch(Unit) }
        findViewById<View>(R.id.readFromImage).setOnClickListener { readImage.launch(Unit) }
        findViewById<View>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, ChannelSettingsActivity::class.java))
        }
    }

    private fun show(outcome: ScanOutcome) {
        val text = when (outcome) {
            // `value` is what an app acts on; `description` is the sentence SenseScan said.
            is ScanOutcome.Used -> with(outcome.result) {
                (listOf(description ?: "$formatName: $value") + warnings.map { it.message }).joinToString("\n")
            }
            ScanOutcome.ReadNotUsed -> getString(R.string.read_not_used)
            ScanOutcome.Cancelled -> getString(R.string.nothing_read)
            is ScanOutcome.Error -> outcome.message
        }
        // The answer is a live region: TalkBack says it when it changes, but only once this screen is
        // back in front.
        val answer = findViewById<TextView>(R.id.answer)
        answer.postDelayed({ answer.text = text }, RETURN_DELAY_MILLIS)
    }

    private companion object {
        const val RETURN_DELAY_MILLIS = 500L
    }
}
