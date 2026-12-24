package com.sensescan.sample

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.sensescan.ui.applySystemBarInsets
import androidx.core.view.ViewCompat
import com.sensescan.ui.ChannelSettingsActivity
import com.sensescan.ui.ClipboardImageScanContract
import com.sensescan.ui.ImageScanOutcomeContract
import com.sensescan.ui.ScanOutcome
import com.sensescan.ui.ScanOutcomeContract
import com.sensescan.ui.SenseScanLanguage
import com.sensescan.ui.SenseScanTheme

/**
 * The home screen: only what a user needs (H2). Scan with the camera, read a code from
 * an image, the last result and its status, a way into the practice screen, and settings.
 * The tuning bench (tone, vibration, voice, capability report) lives in
 * [PracticeActivity].
 *
 * Every control is reachable and nameable by TalkBack, in reading order, with text
 * instead of icons.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var lastResultText: TextView
    private lateinit var scanStatusText: TextView

    /**
     * Whether a scan result was accepted since this screen was created. Until one is,
     * [lastResultText] says nothing was scanned yet, which would contradict "you read a code
     * but went back without using it" right under it; [handleScanOutcome] hides it then.
     */
    private var hasAcceptedResult = false

    /** The [SenseScanLanguage] choice [attachBaseContext] resolved this instance with --
     * see [SenseScanLanguage.isStale]'s KDoc for why [onResume] compares against this
     * rather than any locale. */
    private var appliedLanguage: SenseScanLanguage = SenseScanLanguage.SYSTEM

    /** The [SenseScanTheme] choice [onCreate] applied; [onResume] compares against it. */
    private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

    /** Registered as a property, not inside [onCreate], since
     * [androidx.activity.result.ActivityResultRegistry] requires registration before
     * this activity reaches STARTED -- the same reasoning as ScanActivity's own
     * camera-permission launcher.
     *
     * Uses [ScanOutcomeContract] rather than plain `ScanContract`, so backing out
     * of an unused, already-decoded result ([ScanOutcome.ReadNotUsed]) can be told apart
     * from an ordinary cancellation ([ScanOutcome.Cancelled]) in [handleScanOutcome]. */
    private val scanLauncher = registerForActivityResult(ScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }

    /** The WCAG 2.5.4 alternative to [scanLauncher], reporting through the same [handleScanOutcome]. */
    private val imageScanLauncher =
        registerForActivityResult(ImageScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }

    /** Reads an image the user copied; reports through the same [handleScanOutcome]. */
    private val clipboardImageScanLauncher =
        registerForActivityResult(ClipboardImageScanContract()) { outcome -> handleScanOutcome(outcome) }

    /**
     * The sample app opts its home screen in to SenseScan's language choice through
     * this public `:ui-android` entry point, exactly as every `:ui-android` screen does
     * -- see [ChannelSettingsActivity.attachBaseContext]'s KDoc. Not required of a host
     * app; the sample app does it so the tester sees the whole app change language.
     */
    override fun attachBaseContext(newBase: Context) {
        val applied = SenseScanLanguage.wrapAndRemember(newBase)
        appliedLanguage = applied.choice
        super.attachBaseContext(applied.context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Opts this screen in to SenseScan's theme choice (this activity only, never the app).
        appliedTheme = SenseScanTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applySystemBarInsets()
        // The window title is what TalkBack announces when this screen opens. Set in code,
        // not left to the manifest label, so it follows SenseScan's language, not the phone's.
        title = getString(R.string.app_name)

        // The visible "SenseScan" title, exposed to TalkBack as a heading --
        // the default action bar title cannot carry accessibilityHeading, so this
        // Toolbar's own title is disabled and mainTitleHeading (a plain TextView)
        // carries it instead, the same pattern ChannelSettingsActivity already uses.
        val toolbar: Toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        val mainTitleHeading: TextView = findViewById(R.id.mainTitleHeading)
        ViewCompat.setAccessibilityHeading(mainTitleHeading, true)
        ViewCompat.setAccessibilityHeading(findViewById<TextView>(R.id.homeMoreOptionsHeading), true)

        lastResultText = findViewById(R.id.lastResultText)
        scanStatusText = findViewById(R.id.scanStatusText)

        findViewById<Button>(R.id.liveGuidanceButton).setOnClickListener {
            scanLauncher.launch(Unit)
        }
        findViewById<Button>(R.id.imageScanButton).setOnClickListener {
            imageScanLauncher.launch(Unit)
        }
        findViewById<Button>(R.id.clipboardImageButton).setOnClickListener {
            clipboardImageScanLauncher.launch(Unit)
        }
        findViewById<Button>(R.id.practiceButton).setOnClickListener {
            startActivity(Intent(this, PracticeActivity::class.java))
        }
        findViewById<Button>(R.id.channelSettingsButton).setOnClickListener {
            startActivity(Intent(this, ChannelSettingsActivity::class.java))
        }
        findViewById<Button>(R.id.helpButton).setOnClickListener {
            startActivity(Intent(this, HelpActivity::class.java))
        }
        findViewById<Button>(R.id.aboutButton).setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
        // A fresh install opens the first steps guide once, on its own. Only on a real start
        // (savedInstanceState == null), so a rotation never asks again; the store also marks it
        // shown at once, so killing the app, or coming back to home, never repeats it either.
        if (savedInstanceState == null && FirstStepsStore(applicationContext).claimFirstLaunch()) {
            startActivity(FirstStepsActivity.intent(this, firstLaunch = true))
        }
    }

    override fun onResume() {
        super.onResume()
        // The language or theme may have been changed in the settings screen while this
        // one sat in the back stack; its resources were built for the old choice.
        if (SenseScanLanguage.isStale(appliedLanguage, this) || SenseScanTheme.isStale(appliedTheme, this)) {
            recreate()
        }
    }

    /**
     * Reports what [scanLauncher] returned; reused for
     * [imageScanLauncher], since both hand back the same [ScanOutcome] shape.
     *
     * [ScanOutcome.ReadNotUsed] and [ScanOutcome.Cancelled] are reported on
     * [scanStatusText], never on [lastResultText] -- the original complaint was that backing out of an already-decoded, unconfirmed result replaced the
     * previous confirmed one on screen, which looked exactly like that earlier result
     * had been discarded. Only [ScanOutcome.Used] ever writes a result to [lastResultText],
     * and it clears [scanStatusText] so a later successful scan does not leave a stale "went
     * back" or "cancelled" message sitting next to a brand new confirmed result. The one
     * other change: before any result was accepted, [ScanOutcome.ReadNotUsed] hides the
     * "nothing scanned yet" line, which would contradict it ([hasAcceptedResult]).
     *
     * Each branch announces its own text explicitly, like [onSpeechStatusChanged],
     * since this screen has no other speech competing for attention right after either
     * scan screen closes.
     */
    private fun handleScanOutcome(outcome: ScanOutcome) {
        when (outcome) {
            is ScanOutcome.Used -> {
                val result = outcome.result
                // When result.description is present it is shown on its own -- it is
                // already the human sentence the scan screen spoke, so prefixing it with
                // the raw result.value would repeat information; otherwise this falls
                // back to the format-and-value wording.
                // A DNI is the exception: its type and names are shown, never its numbers,
                // because this line stays visible on the home screen.
                val text = lastResultText(this, result)
                // Warnings travel inside the successful result (ScanResult.warnings): shown
                // under it, one line each, in SenseScan's own words.
                val shown = lastResultWithWarnings(text, result.warnings) { getString(R.string.last_result_warning, it) }
                lastResultText.showAndAnnounce(shown)
                scanStatusText.showLine("")
                hasAcceptedResult = true
            }

            ScanOutcome.ReadNotUsed -> {
                val text = getString(R.string.scan_read_not_used)
                // A code was read, so "nothing scanned yet" would contradict this line.
                if (!hasAcceptedResult) lastResultText.showLine("")
                scanStatusText.showAndAnnounce(text)
            }

            ScanOutcome.Cancelled -> {
                val text = getString(R.string.scan_cancelled)
                showEmptyResultUntilAccepted()
                scanStatusText.showAndAnnounce(text)
            }

            // A failure the screens could tell apart from a cancellation: SenseScan's own
            // message goes on the status line. A host would branch on outcome.reason (with
            // a default branch for reasons a later version adds); the sample just shows it.
            is ScanOutcome.Error -> {
                showEmptyResultUntilAccepted()
                scanStatusText.showAndAnnounce(outcome.message)
            }
        }
    }

    /** Brings back "nothing scanned yet" if a read-but-not-used outcome hid it and no result was accepted since. */
    private fun showEmptyResultUntilAccepted() {
        if (!hasAcceptedResult) lastResultText.showLine(getString(R.string.last_result_none))
    }
}
