package com.sensescan.ui

import com.sensescan.guidance.text.packageTextHintKey
import com.sensescan.guidance.text.packageTextName
import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.feedback.speech.SpeechStatus
import com.sensescan.guidance.channels.Channel
import com.sensescan.guidance.haptics.HapticPlan
import com.sensescan.guidance.haptics.planHaptics
import com.sensescan.guidance.state.GuidanceState
import com.sensescan.guidance.text.MAX_PACKAGE_LINES
import com.sensescan.guidance.text.PackageTextStability
import com.sensescan.guidance.text.TextOrientation
import com.sensescan.guidance.text.TextReading
import com.sensescan.guidance.text.findPackageExpiry
import com.sensescan.guidance.wording.PackageTextKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.personalLabelsFile
import kotlin.math.roundToInt

/**
 * "Package text": reads the text printed on a package (live camera, or one image) with the
 * on-device recognizer, lists the lines largest first as real check boxes, and turns the checked
 * ones into a product name through the same save-name dialog the result screens use
 * ([PersonalLabelController]). Nothing is saved until the user confirms in that dialog, the
 * expiry date found in the text is only said, never stored, and recognized text is never logged.
 *
 * Open it with [intentForCamera] or [intentForImage]. After a name is saved the screen finishes
 * with `RESULT_OK` and the name ([savedNameFrom]) so the caller can refresh its result; any other
 * exit is `RESULT_CANCELED`.
 *
 * Accessibility: the title is a heading and takes TalkBack's focus on entry; every message is
 * visible text and also spoken (the app voice) or announced (TalkBack); the camera preview is
 * hidden from TalkBack; the "Use as name" button is never disabled (an empty selection says so).
 */
class PackageTextActivity : AppCompatActivity() {

    private enum class Phase { SEARCHING, LIST, NONE, ERROR }

    private lateinit var mode: String
    private lateinit var labelKey: String
    private var imageUri: Uri? = null

    private lateinit var source: PackageTextSource
    private lateinit var heading: TextView
    private lateinit var contextText: TextView
    private lateinit var permissionText: TextView
    private lateinit var statusText: TextView
    private lateinit var expiryText: TextView
    private lateinit var preview: PreviewView
    private lateinit var listContainer: LinearLayout
    private lateinit var selectionError: TextView
    private lateinit var useButton: Button
    private lateinit var againButton: Button

    private lateinit var personalLabels: PersonalLabelController
    private lateinit var speechRenderer: SpeechRenderer
    private lateinit var channelSettingsStore: ChannelSettingsStore
    private lateinit var speechSettingsStore: SpeechSettingsStore
    private lateinit var audioChannelSettingsStore: AudioChannelSettingsStore
    private lateinit var hapticRenderer: HapticRenderer
    private lateinit var accessibilityManager: AccessibilityManager

    /** The line and one-time warning for a volume too low to hear the guidance. */
    private lateinit var volumeNotice: VolumeNotice

    /** Test seam: what vibrating means, after the vibration channel was checked. */
    internal var playHaptic: (HapticPlan) -> Unit = { hapticRenderer.play(it) }

    private var phase = Phase.SEARCHING
    private var errorMessage: PhraseKey = PackageTextKeys.readError
    private var lines: List<String> = emptyList()

    /** How the text was turned when it was read; when not upright, the status also tells the person to turn the product. */
    private var orientation = TextOrientation.UPRIGHT

    /** The orientation of the latest live analysis, kept for the one that settles. */
    private var cameraOrientation = TextOrientation.UPRIGHT
    private var checked: BooleanArray = BooleanArray(0)
    private var cameraRunning = false
    private var cameraPermissionGranted = false
    private var cameraPermissionDenied = false

    /**
     * True from the moment the permission dialog is requested until its real answer arrives. A rotation
     * recreates this screen while the dialog is still open; asking again would cancel it, and the
     * cancelled request answers "denied" before the person has decided anything.
     */
    private var permissionRequestInFlight = false

    /** True only when [permissionRequestInFlight] was restored from a saved state and no answer has come since. */
    private var restoredRequestUnanswered = false

    /** First creation only: the heading takes TalkBack's focus at the first window focus, not after rotation or a return. */
    private var headingFocusWaitsForWindow = false

    /** A fresh outcome arrived before the first window focus: the status, not the heading, takes focus then. */
    private var outcomeFocusWaitsForWindow = false
    private var pendingSpeech: String? = null
    private val stability = PackageTextStability()
    private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

    private val requestCameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            permissionRequestInFlight = false
            restoredRequestUnanswered = false
            cameraPermissionGranted = granted
            cameraPermissionDenied = !granted
            if (granted) {
                permissionText.visibility = View.GONE
                startCameraIfNeeded()
            } else {
                showPermissionDenied()
            }
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(SenseScanLanguage.wrapAndRemember(newBase).context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedTheme = SenseScanTheme.applyTo(this)
        dropFrameworkPermissionFlagFromSavedState()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_package_text)
        applySystemBarInsets()
        installUpToolbar()
        title = getString(R.string.sensescan_package_text_title)

        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_CAMERA
        labelKey = intent.getStringExtra(EXTRA_LABEL_KEY).orEmpty()
        imageUri = IntentCompat.getParcelableExtra(intent, EXTRA_IMAGE_URI, Uri::class.java)

        heading = findViewById(R.id.packageTextHeading)
        ViewCompat.setAccessibilityHeading(heading, true)
        contextText = findViewById(R.id.packageTextContext)
        permissionText = findViewById(R.id.packageTextPermission)
        statusText = findViewById(R.id.packageTextStatus)
        expiryText = findViewById(R.id.packageTextExpiry)
        preview = findViewById(R.id.packageTextPreview)
        listContainer = findViewById(R.id.packageTextList)
        selectionError = findViewById(R.id.packageTextSelectionError)
        useButton = findViewById(R.id.packageTextUseButton)
        againButton = findViewById(R.id.packageTextAgainButton)
        useButton.setOnClickListener { useAsName() }
        againButton.setOnClickListener { readAgain() }

        intent.getStringExtra(EXTRA_DESCRIPTION)?.takeIf { it.isNotBlank() }?.let {
            contextText.text = it
            contextText.visibility = View.VISIBLE
        }

        accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        channelSettingsStore = ChannelSettingsStore(applicationContext)
        speechSettingsStore = SpeechSettingsStore(applicationContext)
        audioChannelSettingsStore = AudioChannelSettingsStore(applicationContext)
        hapticRenderer = HapticRenderer(applicationContext)
        speechRenderer = SpeechRenderer(applicationContext, SpeechLanguage.localeFor(this)) { status ->
            if (status == SpeechStatus.READY) pendingSpeech?.let { speakNow(it) }
            pendingSpeech = null
        }
        volumeNotice = VolumeNotice(
            line = findViewById(R.id.volumeNoticeLine),
            status = AndroidVolumeStatus(applicationContext, { audioChannelSettingsStore.load() }, ::isTouchExplorationOn),
            vibrate = {
                if (channelSettingsStore.load().isEnabled(Channel.HAPTICS)) playHaptic(planHaptics(GuidanceState.DECODED, 1f))
            },
            speak = { say(it, delayMillis = TALKBACK_DELAY_MILLIS) },
        )
        volumeNotice.warned = savedInstanceState?.getBoolean(STATE_VOLUME_WARNED) ?: false
        source = sourceFactory(applicationContext)

        personalLabels = PersonalLabelController(
            activity = this,
            store = PersonalLabelStore(personalLabelsFile(applicationContext)),
            buttons = LinearLayout(this),
            status = TextView(this),
            // The screen finishes right after a save; the result screen shows and says the confirmation.
            speak = {},
            onNameChanged = ::onNameSaved,
            focusTarget = { heading },
        )
        personalLabels.startKey(labelKey)

        cameraPermissionGranted = mode == MODE_IMAGE || hasCameraPermission()
        if (savedInstanceState != null) {
            restore(savedInstanceState)
        } else {
            // A focus taken here was lost on the phone (opened from an image): the window
            // change moved TalkBack to the up arrow afterwards. The heading takes it once the window has focus.
            headingFocusWaitsForWindow = true
            beginReading(announce = true)
        }
    }

    /**
     * The permission dialog is a window above this one. If this screen was rebuilt while the dialog was
     * open ([permissionRequestInFlight] restored) and then gets focus back with no answer delivered, the
     * answer was lost (for example with the process): waiting would strand the person on the rationale,
     * so it asks again. The framework's own open-request flag is removed from the saved state
     * ([dropFrameworkPermissionFlagFromSavedState]); kept, it would answer this
     * request "denied" at once and send someone who never refused to the settings.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && headingFocusWaitsForWindow) {
            headingFocusWaitsForWindow = false
            if (isTouchExplorationOn()) {
                // An outcome that already arrived owns the focus; the heading must not take it back.
                focusLater(if (outcomeFocusWaitsForWindow) statusText else heading)
            }
            outcomeFocusWaitsForWindow = false
        }
        if (hasFocus && restoredRequestUnanswered && permissionRequestInFlight) {
            restoredRequestUnanswered = false
            permissionRequestInFlight = false
            askCameraPermission()
        }
    }

    /**
     * The framework saves its own "a request is open" flag after [onSaveInstanceState] and restores it before
     * [onCreate]. Restored, it answers the next request "denied" at once with no dialog and never clears it,
     * which would send someone who never refused to the system settings. This screen tracks its open request
     * itself ([permissionRequestInFlight]), so the flag is removed once the framework has stored it. The
     * post-save callback exists from Android 10; before that the old behavior stays.
     */
    private fun dropFrameworkPermissionFlagFromSavedState() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPostSaveInstanceState(activity: Activity, outState: Bundle) {
                outState.remove(FRAMEWORK_PERMISSION_REQUEST_KEY)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun onResume() {
        super.onResume()
        speechRenderer.setChannel(audioChannelSettingsStore.load())
        if (mode == MODE_CAMERA && !cameraPermissionGranted && hasCameraPermission()) {
            cameraPermissionGranted = true
            cameraPermissionDenied = false
            permissionText.visibility = View.GONE
        }
        volumeNotice.check()
        startCameraIfNeeded()
    }

    override fun onPause() {
        volumeNotice.stopWatching()
        stopCamera()
        speechRenderer.stop()
        super.onPause()
    }

    override fun onDestroy() {
        personalLabels.dismiss()
        source.close()
        hapticRenderer.stop()
        speechRenderer.shutdown()
        super.onDestroy()
    }

    override fun onSupportNavigateUp(): Boolean = navigateUpLikeBack()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PHASE, phase.name)
        outState.putString(STATE_ERROR, errorMessage.id)
        outState.putStringArrayList(STATE_LINES, ArrayList(lines))
        outState.putString(STATE_ORIENTATION, orientation.name)
        outState.putBooleanArray(STATE_CHECKED, checked)
        outState.putBoolean(STATE_PERMISSION_DENIED, cameraPermissionDenied)
        outState.putBoolean(STATE_PERMISSION_IN_FLIGHT, permissionRequestInFlight)
        outState.putBoolean(STATE_VOLUME_WARNED, volumeNotice.warned)
        personalLabels.dialogState()?.let { outState.putBundle(STATE_DIALOG, it) }
    }

    // -- reading -------------------------------------------------------------------------

    private fun restore(state: Bundle) {
        phase = runCatching { Phase.valueOf(state.getString(STATE_PHASE).orEmpty()) }.getOrDefault(Phase.SEARCHING)
        errorMessage = listOf(PackageTextKeys.cameraError, PackageTextKeys.readError)
            .firstOrNull { it.id == state.getString(STATE_ERROR) } ?: PackageTextKeys.readError
        lines = state.getStringArrayList(STATE_LINES).orEmpty()
        orientation = runCatching { TextOrientation.valueOf(state.getString(STATE_ORIENTATION).orEmpty()) }.getOrDefault(TextOrientation.UPRIGHT)
        checked = state.getBooleanArray(STATE_CHECKED)?.takeIf { it.size == lines.size } ?: BooleanArray(lines.size)
        cameraPermissionDenied = state.getBoolean(STATE_PERMISSION_DENIED) && !cameraPermissionGranted
        permissionRequestInFlight = state.getBoolean(STATE_PERMISSION_IN_FLIGHT) && !cameraPermissionGranted
        restoredRequestUnanswered = permissionRequestInFlight
        when (phase) {
            Phase.SEARCHING -> beginReading(announce = false)
            Phase.LIST -> showList(announce = false)
            Phase.NONE -> showNone(announce = false)
            Phase.ERROR -> showError(errorMessage, announce = false)
        }
        personalLabels.restoreKey(labelKey, state.getBundle(STATE_DIALOG))
        if (cameraPermissionDenied) showPermissionDenied()
    }

    /** Resets the screen to "looking for text" and starts reading (the image now, the camera when resumed). */
    private fun beginReading(announce: Boolean) {
        phase = Phase.SEARCHING
        lines = emptyList()
        orientation = TextOrientation.UPRIGHT
        cameraOrientation = TextOrientation.UPRIGHT
        checked = BooleanArray(0)
        stability.reset()
        listContainer.removeAllViews()
        expiryText.visibility = View.GONE
        selectionError.visibility = View.GONE
        useButton.visibility = View.GONE
        againButton.visibility = View.GONE
        if (mode == MODE_CAMERA) {
            preview.visibility = View.VISIBLE
            setStatus(resources.wordingText(PackageTextKeys.guidance), speak = announce)
            if (!cameraPermissionGranted && !cameraPermissionDenied) {
                if (permissionRequestInFlight) showPermissionRationale() else askCameraPermission()
            }
        } else {
            preview.visibility = View.GONE
            // Reading a picture takes a moment; the message is visible only, the list announces itself.
            setStatus(getString(R.string.sensescan_package_text_reading), speak = false)
            val uri = imageUri
            if (uri == null) {
                showError(PackageTextKeys.readError, announce = announce)
            } else {
                source.readImage(uri, onLines = ::onImageLines, onError = { showError(PackageTextKeys.readError, announce = true) })
            }
        }
    }

    private fun readAgain() {
        stopCamera()
        // The button TalkBack was on is gone now: with TalkBack the guidance takes focus (and is read from it).
        val talkBack = isTouchExplorationOn()
        beginReading(announce = !talkBack)
        if (talkBack) focusLater(statusText)
        startCameraIfNeeded()
    }

    private fun startCameraIfNeeded() {
        if (mode != MODE_CAMERA || phase != Phase.SEARCHING || cameraRunning || !cameraPermissionGranted) return
        cameraRunning = true
        source.startCamera(
            owner = this,
            previewView = preview,
            onLines = ::onCameraLines,
            onError = {
                cameraRunning = false
                showError(PackageTextKeys.cameraError, announce = true)
            },
        )
    }

    private fun stopCamera() {
        if (!cameraRunning) return
        cameraRunning = false
        source.stopCamera()
    }

    private fun onCameraLines(reading: TextReading) {
        if (phase != Phase.SEARCHING) return
        if (reading.lines.isNotEmpty()) cameraOrientation = reading.orientation
        val stable = stability.feed(reading.lines) ?: return
        stopCamera()
        if (channelSettingsStore.load().isEnabled(Channel.HAPTICS)) playHaptic(planHaptics(GuidanceState.DECODED, 1f))
        onLinesRead(TextReading(stable, cameraOrientation))
    }

    private fun onImageLines(reading: TextReading) {
        if (phase != Phase.SEARCHING) return
        onLinesRead(reading)
    }

    private fun onLinesRead(reading: TextReading) {
        orientation = reading.orientation
        lines = reading.lines.map { it.text.trim() }.filter { it.isNotEmpty() }.take(MAX_PACKAGE_LINES)
        checked = BooleanArray(lines.size)
        if (lines.isEmpty()) showNone(announce = true) else showList(announce = true)
    }

    private fun showPermissionRationale() {
        permissionText.text = resources.wordingText(PackageTextKeys.cameraRationale)
        permissionText.visibility = View.VISIBLE
    }

    private fun askCameraPermission() {
        showPermissionRationale()
        permissionText.announceForAccessibility(permissionText.text)
        permissionRequestInFlight = true
        requestCameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun showPermissionDenied() {
        val text = resources.wordingText(PackageTextKeys.cameraDenied)
        permissionText.text = text
        permissionText.visibility = View.VISIBLE
        permissionText.announceForAccessibility(text)
    }

    // -- showing -------------------------------------------------------------------------

    private fun showList(announce: Boolean) {
        phase = Phase.LIST
        preview.visibility = View.GONE
        selectionError.visibility = View.GONE
        listContainer.removeAllViews()
        val density = resources.displayMetrics.density
        lines.forEachIndexed { index, line ->
            val box = CheckBox(this).apply {
                text = line
                textSize = 18f
                minHeight = (MIN_TOUCH_TARGET_DP * density).roundToInt()
                isChecked = checked[index]
                setOnCheckedChangeListener { _, isChecked ->
                    checked[index] = isChecked
                    selectionError.visibility = View.GONE
                }
            }
            listContainer.addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        // The hint rides in the status, so TalkBack reads it with the count from the focused status (never twice)
        // and the app voice says it with the count.
        val found = listOfNotNull(
            resources.wordingQuantityText(PackageTextKeys.found, lines.size, lines.size),
            orientationHint(orientation),
        ).joinToString(" ")
        val expiry = findPackageExpiry(lines)?.let { packageExpiryLine(resources, it) }
        if (expiry != null) {
            expiryText.text = expiry
            expiryText.visibility = View.VISIBLE
        } else {
            expiryText.visibility = View.GONE
        }
        setStatus(found, speak = false)
        // TalkBack reads the count from the focused status and the swipes reach the expiry and the boxes.
        if (announce && !focusOutcome()) say(listOfNotNull(found, expiry).joinToString(" "))
        useButton.visibility = View.VISIBLE
        againButton.visibility = if (mode == MODE_CAMERA) View.VISIBLE else View.GONE
    }

    /** What to tell the person so the text faces the camera upright; null when it already does. */
    private fun orientationHint(orientation: TextOrientation): String? =
        packageTextHintKey(orientation)?.let { resources.wordingText(it) }

    private fun showNone(announce: Boolean) {
        phase = Phase.NONE
        preview.visibility = View.GONE
        listContainer.removeAllViews()
        expiryText.visibility = View.GONE
        useButton.visibility = View.GONE
        againButton.visibility = if (mode == MODE_CAMERA) View.VISIBLE else View.GONE
        setStatus(resources.wordingText(PackageTextKeys.none), speak = announce && !focusOutcome())
    }

    private fun showError(message: PhraseKey, announce: Boolean) {
        phase = Phase.ERROR
        errorMessage = message
        preview.visibility = View.GONE
        listContainer.removeAllViews()
        expiryText.visibility = View.GONE
        useButton.visibility = View.GONE
        againButton.visibility = if (mode == MODE_CAMERA) View.VISIBLE else View.GONE
        setStatus(resources.wordingText(message), speak = announce && !focusOutcome())
    }

    // -- using the lines -------------------------------------------------------------------

    private fun useAsName() {
        val name = packageTextName(lines, checked.indices.filter { checked[it] }.toSet())
        if (name == null) {
            val message = resources.wordingText(PackageTextKeys.checkOne)
            selectionError.text = message
            selectionError.visibility = View.VISIBLE
            say(message)
            return
        }
        selectionError.visibility = View.GONE
        personalLabels.showSaveDialog(name)
    }

    private fun onNameSaved(name: String?) {
        if (name == null) return
        setResult(RESULT_OK, Intent().putExtra(EXTRA_SAVED_NAME, name))
        finish()
    }

    // -- saying ----------------------------------------------------------------------------

    private fun setStatus(text: String, speak: Boolean) {
        statusText.text = text
        statusText.visibility = View.VISIBLE
        if (speak) say(text, delayMillis = if (isTouchExplorationOn()) TALKBACK_DELAY_MILLIS else 0L)
    }

    /**
     * With TalkBack on, moves its focus to the status so it reads the fresh outcome and the next swipes
     * reach what follows. Returns false (nothing done) when TalkBack is off, so the caller speaks instead.
     */
    private fun focusOutcome(): Boolean {
        if (!isTouchExplorationOn()) return false
        if (headingFocusWaitsForWindow) outcomeFocusWaitsForWindow = true else focusLater(statusText)
        return true
    }

    private fun focusLater(view: TextView) {
        // Read now, before the layout pass: TalkBack already there (the guidance after Scan text again) would
        // ignore a focus request, so the new text is announced instead.
        val alreadyFocused = view.isAccessibilityFocused
        view.post {
            view.post {
                if (isFinishing || isDestroyed) return@post
                if (alreadyFocused) {
                    view.announceForAccessibility(view.text)
                } else {
                    view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                }
            }
        }
    }

    /** Says [text] aloud: announced through TalkBack when it is on, else spoken by the app voice. */
    private fun say(text: String, delayMillis: Long = 0L) {
        if (isTouchExplorationOn()) {
            statusText.postDelayed({
                if (!isFinishing && !isDestroyed) statusText.announceForAccessibility(text)
            }, delayMillis)
        } else {
            speakNow(text)
        }
    }

    private fun speakNow(text: String) {
        if (!speechRenderer.isReady) {
            pendingSpeech = text
            return
        }
        speechRenderer.apply(speechSettingsStore.load())
        speechRenderer.speakText(text)
    }

    private fun isTouchExplorationOn(): Boolean = accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val EXTRA_MODE = "com.sensescan.ui.PACKAGE_TEXT_MODE"
        private const val EXTRA_LABEL_KEY = "com.sensescan.ui.PACKAGE_TEXT_LABEL_KEY"
        private const val EXTRA_IMAGE_URI = "com.sensescan.ui.PACKAGE_TEXT_IMAGE_URI"
        private const val EXTRA_DESCRIPTION = "com.sensescan.ui.PACKAGE_TEXT_DESCRIPTION"

        /** The extra of the `RESULT_OK` intent: the name the user saved. */
        const val EXTRA_SAVED_NAME = "com.sensescan.ui.PACKAGE_TEXT_SAVED_NAME"

        private const val MODE_CAMERA = "camera"
        private const val MODE_IMAGE = "image"

        private const val STATE_PHASE = "packageTextPhase"
        private const val STATE_ERROR = "packageTextError"
        private const val STATE_LINES = "packageTextLines"
        private const val STATE_ORIENTATION = "packageTextOrientation"
        private const val STATE_CHECKED = "packageTextChecked"
        private const val STATE_PERMISSION_DENIED = "packageTextPermissionDenied"
        private const val STATE_PERMISSION_IN_FLIGHT = "packageTextPermissionInFlight"
        private const val STATE_VOLUME_WARNED = "packageTextVolumeWarned"
        private const val FRAMEWORK_PERMISSION_REQUEST_KEY = "android:hasCurrentPermissionsRequest"
        private const val STATE_DIALOG = "packageTextDialog"

        private const val MIN_TOUCH_TARGET_DP = 48
        private const val TALKBACK_DELAY_MILLIS = 600L

        /** Test seam: where the text comes from. The default reads with the camera and ML Kit. */
        internal var sourceFactory: (Context) -> PackageTextSource = { PackageTextSources.default(it) }

        /**
         * Live camera mode. [codeKey] is the key the personal label is saved under (the one
         * `PersonalLabelStore` uses, a canonical GTIN); [description] is shown for context.
         */
        fun intentForCamera(context: Context, codeKey: String, description: String? = null): Intent =
            Intent(context, PackageTextActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_CAMERA)
                .putExtra(EXTRA_LABEL_KEY, codeKey)
                .putExtra(EXTRA_DESCRIPTION, description)

        /** Image mode: reads [imageUri] and goes straight to the list. Same extras as [intentForCamera]. */
        fun intentForImage(context: Context, codeKey: String, imageUri: Uri, description: String? = null): Intent =
            Intent(context, PackageTextActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_IMAGE)
                .putExtra(EXTRA_LABEL_KEY, codeKey)
                .putExtra(EXTRA_IMAGE_URI, imageUri)
                .putExtra(EXTRA_DESCRIPTION, description)

        /** The name saved, from the `RESULT_OK` intent; null for any other result. */
        fun savedNameFrom(data: Intent?): String? = data?.getStringExtra(EXTRA_SAVED_NAME)
    }
}
