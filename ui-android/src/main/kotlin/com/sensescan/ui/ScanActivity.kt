package com.sensescan.ui

import com.sensescan.guidance.result.PrimaryResultAction
import com.sensescan.guidance.result.primaryActionFor
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CompoundButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.sensescan.feedback.audio.AudioOutputDetector
import com.sensescan.feedback.audio.ToneRenderer
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.feedback.haptics.SystemVibrationState
import com.sensescan.feedback.haptics.VibrationSettingsProbe
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.feedback.speech.SpeechStatus
import com.sensescan.guidance.audio.AudioCuePlan
import com.sensescan.guidance.audio.AudioTuning
import com.sensescan.guidance.audio.GlideDirection
import com.sensescan.guidance.audio.planAudioCue
import com.sensescan.guidance.audio.SearchSound
import com.sensescan.guidance.audio.planSearchTone
import com.sensescan.guidance.channels.Channel
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.WifiAddOutcome
import com.sensescan.guidance.content.wifiAddOutcomeOf
import com.sensescan.guidance.cue.CueSmoother
import com.sensescan.guidance.cue.computeCue
import com.sensescan.guidance.haptics.HapticDriver
import com.sensescan.guidance.haptics.planHaptics
import com.sensescan.guidance.haptics.quantizeProximity
import com.sensescan.guidance.speech.NoCodeHint
import com.sensescan.guidance.speech.SpeechAnnouncer
import com.sensescan.guidance.speech.SpeechEvent
import com.sensescan.guidance.speech.VoiceGuide
import com.sensescan.guidance.speech.ZoomChange
import com.sensescan.guidance.speech.ZoomHintPolicy
import com.sensescan.guidance.state.DetectionFrame
import com.sensescan.guidance.state.GuidanceState
import com.sensescan.guidance.state.GuidanceStateMachine
import com.sensescan.guidance.torch.TorchMode
import com.sensescan.guidance.torch.TorchPolicy
import com.sensescan.guidance.wording.NoticeKeys
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.scanner.CodeScanner
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.barcodeFormatNameFor
import com.sensescan.scanner.scannedContentForRestored
import com.sensescan.scanner.scannedContentFromZxingText
import com.sensescan.ui.lookup.CachingProductLookup
import com.sensescan.ui.lookup.Gs1Credentials
import com.sensescan.ui.lookup.Gs1ProxySettings
import com.sensescan.ui.lookup.gs1Source
import com.sensescan.ui.lookup.HttpUrlConnectionTransport
import com.sensescan.ui.lookup.PersonalLabelStore
import com.sensescan.ui.lookup.ProductCache
import com.sensescan.ui.lookup.ProductLookupClient
import com.sensescan.ui.lookup.ProductLookupResult
import com.sensescan.ui.lookup.isDeviceOnline
import com.sensescan.ui.lookup.medicineLeafletLink
import com.sensescan.ui.lookup.productLookupDetailLines
import com.sensescan.ui.lookup.personalLabelsFile
import com.sensescan.ui.lookup.productCacheFile
import com.sensescan.ui.lookup.productLookupSpokenTextFor
import com.sensescan.ui.lookup.productNameFor
import com.sensescan.ui.lookup.productLookupUserAgent
import kotlin.math.roundToInt

/**
 * Public scan screen: real camera, real ML Kit, the full guidance pipeline (state
 * machine -> cue -> tone, haptics, speech). Originally the sample app's own
 * minimal live-guidance screen (still deliberately plain but fully TalkBack-usable,
 * per this task's acceptance criteria); moved into `:ui-android` so a
 * third-party app can launch it exactly as the sample app does, through [ScanContract].
 *
 * After a decoded value is announced, this screen does not finish on its own.
 * It waits with [useThisCodeButton] ("Accept and go back", `RESULT_OK` with the decoded
 * value) and [scanAgainButton] ("Scan again", restarts scanning) both on screen, -- see [ScanContract]'s KDoc for why. Leaving
 * by the back button, without tapping either, finishes with the default
 * `RESULT_CANCELED` Android already gives an activity that never called [setResult].
 *
 * The torch control is the platform [Switch], deliberately: `SwitchCompat` announced
 * inverted states to TalkBack on a device (see [ChannelSettingsActivity]).
 *
 * T12b adds [soundsSwitch] ("Sounds" / "Sonidos"), right after the torch switch: WCAG
 * 1.4.2 requires a way to silence audio without leaving the screen it plays on, and the
 * only place to switch off guidance tones and the search ping was previously the
 * separate settings screen. It is governed by the same no-guidance-left rule as every
 * other channel ([GuidanceChannels.withSounds]); a refused toggle reverts without
 * re-entering its own listener (same technique as [ChannelSettingsActivity]) and is
 * explained through [speechRenderer], queued, rather than
 * [android.view.View.announceForAccessibility] -- this screen's own state
 * announcements already compete with TalkBack for the same speech, unlike the settings
 * screen where a direct announcement is fine.
 *
 * T12a briefly added a "Read code from an image" button here that opened the system
 * photo picker without leaving this screen. T12a-2 moved that entirely out to
 * [ImageScanActivity]: mixing live camera and gallery reading on one screen confused
 * the tester, and the picker returning while the camera restarted with its search ping
 * buried the very message ("no code found") that mattered most. This screen has no
 * image-reading code left; a host reaches the gallery path through [ImageScanContract].
 */
@Suppress("UseSwitchCompatOrMaterialCode")
class ScanActivity : AppCompatActivity() {

    private lateinit var permissionRationaleText: TextView
    private lateinit var previewView: PreviewView
    private lateinit var frozenPreview: ImageView
    private lateinit var scanTitle: TextView
    private lateinit var decodedValueText: TextView
    private lateinit var resultDetailsHeading: TextView
    private lateinit var detailsToggle: DetailsToggle
    private lateinit var readDetailsButton: Button
    private lateinit var detailsReadingStore: DetailsReadingStore
    private lateinit var resultDetailViews: ResultDetailViews
    private lateinit var lookupOffHint: TextView
    private lateinit var lookupOffSettingsButton: Button
    private lateinit var resultActionsContainer: LinearLayout
    private lateinit var useThisCodeButton: Button
    private lateinit var scanAgainButton: Button
    private lateinit var resultActionsStash: LinearLayout
    private lateinit var personalLabelButtonsView: LinearLayout
    private lateinit var personalLabelStatusView: TextView

    /** The level the current scan-again button was built at; it is rebuilt only when the primary rule changes it. */
    private var scanAgainLevel = ActionLevel.SECONDARY
    private lateinit var torchSwitch: Switch

    /** The "Battery low: N%" line below [torchSwitch]; shown while the torch is on by hand on a low battery. */
    private lateinit var torchBatteryLine: TextView
    private var torchBatteryLineReadAt = 0L

    /** The "No code found yet" hint as text below the preview; hidden whenever a scan starts or ends. */
    private lateinit var noCodeHintText: TextView
    private lateinit var soundsSwitch: Switch

    private lateinit var codeScanner: CodeScanner
    private lateinit var channelSettingsStore: ChannelSettingsStore
    private lateinit var torchSettingsStore: TorchSettingsStore
    private lateinit var speechSettingsStore: SpeechSettingsStore
    private lateinit var audioChannelSettingsStore: AudioChannelSettingsStore
    private lateinit var lookupSettingsStore: LookupSettingsStore

    /** Internal, not private, so a Robolectric test can substitute a fake-transport
     * client (see `ScanActivityProductLookupTest`) without touching a real network. */
    internal lateinit var lookupClient: ProductLookupClient

    /** What "Open" in the open-link dialog runs: PDF links are downloaded and read in-app, the rest go to the browser. */
    internal lateinit var pdfLinkFlow: PdfLinkFlow

    /** M4 seam: the frame to freeze when a read is accepted. A test supplies a bitmap, since Robolectric draws no camera frame. */
    internal var capturePreviewFrame: () -> Bitmap? = { previewView.bitmap }
    private lateinit var audioOutputDetector: AudioOutputDetector
    private lateinit var toneRenderer: ToneRenderer
    private lateinit var hapticRenderer: HapticRenderer
    private lateinit var speechRenderer: SpeechRenderer
    private lateinit var firstTimeHintStore: FirstTimeHintStore

    /** Test seam: where the battery state comes from. A test replaces it after `create()`. */
    internal lateinit var batteryStatus: BatteryStatus
    private var lastBatteryLevel: Int? = null

    /**
     * The low-battery dialog while it is on screen; null otherwise. Guidance is paused behind it
     * (see [showLowBatteryDialog]).
     */
    private var lowBatteryDialog: AlertDialog? = null

    /** True from pause or destroy until the next scan starts: frames arriving meanwhile are dropped. */
    private var liveFeedbackStopped = false

    /** Whether the dialog was already shown in this scan session; saved so a rotation does not show it twice. */
    private var lowBatteryNoticeShown = false

    /** Set once [speakFirstTimeHintOnce] has decided for this instance, so it never runs twice. */
    private var firstTimeHintHandled = false

    /** The delayed TalkBack hint while it is waiting to fire; [onPause] removes it so it never speaks over another screen. */
    private var pendingTalkBackHint: Runnable? = null

    /** The line and one-time warning for a volume too low to hear the guidance. */
    private lateinit var volumeNotice: VolumeNotice
    private var pendingVolumeText: String? = null

    /** The low-volume text of [pendingVolumeAnnouncement]; said again when the low-battery dialog closes. */
    private var volumeAnnouncementText: String? = null

    /** A low-volume announcement the low-battery dialog dropped; it is said once the dialog is closed. */
    private var volumeTextHeldByDialog: String? = null
    private var pendingVolumeAnnouncement: Runnable? = null

    /**
     * Whether this instance already moved accessibility focus to the title. A recreated
     * instance (rotation, language, theme) is a new screen to TalkBack, which drops its
     * focus, so it counts as a first entry; returns from a dialog, the result screen or
     * the permission prompt keep the same instance and leave TalkBack where it was.
     */
    private var titleFocusHandled = false
    private lateinit var vibrationSettingsProbe: VibrationSettingsProbe

    private val stateMachine = GuidanceStateMachine()
    private val cueSmoother = CueSmoother()
    private val hapticDriver = HapticDriver()
    private val speechAnnouncer = SpeechAnnouncer()
    private val voiceGuide = VoiceGuide()

    /** M3: says "No code found yet" once per scan; reset by [startScanning] and [scanAgain]. */
    private val noCodeHint = NoCodeHint()

    /** Z1: each automatic-zoom hint at most once per scan; reset by [startScanning]. */
    private val zoomHintPolicy = ZoomHintPolicy()

    /** Rebuilt from the stored mode in [onResume] (re-read like [channels]) and
     * [TorchPolicy.reset] each time [startScanning] (re)starts a scan; see T10f. */
    private var torchPolicy = TorchPolicy(TorchMode.AUTOMATIC)

    /**
     * The torch state the person chose with the switch during this visit, or null when
     * they have not touched it. Stopping the camera at a result turns the torch off, so
     * "Scan again" (and coming back from another screen, and a rotation) re-requests it on
     * the new camera binding. It is dropped when the torch mode changes in Settings.
     */
    private var userTorchChoice: Boolean? = null

    /** The torch mode [torchPolicy] was last built from, to notice a change made in Settings. */
    private var torchModeInUse: TorchMode? = null

    /** True while a decoded result is on screen (camera off); see [enterResultState]. */
    private var resultStateShown = false

    /** Whether [torchSwitch] was shown when the result replaced the live screen, so "Scan again" restores it. */
    private var torchSwitchShownBeforeResult = false

    /** What [previewView]'s accessibility importance was (the framework makes it YES from its description) before the result. */
    private var previewImportanceBeforeResult = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO

    /** Whether the "Product lookup is off" hint is showing; restored on rotation. */
    private var lookupOffHintShown = false

    /** Mirrors whether the torch is currently lit, for [torchSwitch]. */
    private var torchOn = false

    /** Set once per [startScanning] after [torchSwitch]'s visibility has been decided
     * from [CodeScanner.hasTorch], which is only known once binding completes; see
     * [handleFrame]. */
    private var torchVisibilityKnown = false

    // Shared explicitly with pushSearchTone's planSearchTone call, so the search ping's
    // "above the guidance range" pitch is computed against the exact tuning the
    // guidance cue itself uses, not a second default instance that happens to match.
    private val audioTuning = AudioTuning()

    private var lastDecodedValue: String? = null
    private var lastDecodedFormatName: BarcodeFormatName? = null

    /**
     * What [lastDecodedValue] *is*, set by [onDecoded] and read by [finishDecoding]
     * moments later in the same [handleFrame] invocation (see [CodeScanner]'s KDoc on
     * why [onDecoded] always fires first). Not persisted across rotation itself --
     * [ScannedContent] is not [android.os.Parcelable] -- [lastDecodedDescription] is
     * what survives [onSaveInstanceState] instead.
     */
    private var lastDecodedContent: ScannedContent? = null

    /** The sentence [finishDecoding] built from [lastDecodedContent]; restored on rotation. */
    private var lastDecodedDescription: String? = null

    /**
     * 1.5.2: the app that opens [lastDecodedContent]'s link, resolved once by [finishDecoding] and
     * reused by the sentence, details, button, confirmation and launch. Only its name survives a
     * rotation (see [restoredLinkApp]).
     */
    private var lastLinkApp: LinkApp? = null

    /** Every field [finishDecoding] built from [lastDecodedContent], one per line in the three parts
     * [resultDetailViews] shows in order (identity, lookup, rest); restored on rotation, the same
     * reason as [lastDecodedDescription]. */
    private var lastDecodedDetails = ResultDetailLines()
    private var decodeHandled = false

    /**
     * M5: the codes the camera read together while the list is on screen, empty otherwise. Only
     * their text and format survive a rotation (see [onSaveInstanceState]); the typed content is rebuilt from
     * the raw value and format with the mapping the live path uses (see [scannedContentForRestored]).
     */
    private var severalCodes: List<SeveralCode> = emptyList()

    /** The frame frozen when the result (or the list) appeared, kept so choosing from the list needs no second capture. */
    private var heldFrozenFrame: Bitmap? = null
    private var cameraPermissionGranted = false

    /** The user denied the camera and has not allowed it since; survives recreation so the
     * error result set in the permission callback is reapplied (like [markResultReadNotUsed]). */
    private var cameraPermissionDenied = false

    /**
     * The token [lookupClient] returned for the lookup currently in flight, or
     * [NO_ACTIVE_LOOKUP] when none is (no lookup started, or the scan it belonged to
     * has since moved on). [maybeStartProductLookup] sets this; [handleLookupResult]'s
     * caller compares its own token against this field and drops a mismatch -- the
     * same class of stale-result bug `bcf5771` fixed before. Reset on "Scan again"
     * ([scanAgain]) and [onDestroy], per this feature's constraint.
     */
    private var activeLookupToken: Int = NO_ACTIVE_LOOKUP

    /**
     * G6: the decoded-value announcement waiting for the product lookup, or null when none is.
     * Cancelled with the scan it belongs to, like [activeLookupToken].
     */
    private var heldAnnouncement: Runnable? = null

    /** Runs [heldAnnouncement]'s timeout; a view would queue it until attached, a handler never does. */
    private val announceHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Save, change and delete of the user's own name for the code on screen; see [PersonalLabelController]. */
    private lateinit var personalLabels: PersonalLabelController

    /** Tracks whether haptics was active on the previous frame, so [updateHaptics] can
     * stop the vibrator and invalidate [hapticDriver] once, on the on-to-off transition,
     * instead of every frame while the channel stays off (~13 binder calls per second
     * otherwise). */
    private var hapticsWasActive = false

    /** Which feedback channels are on; re-read in [onResume] so a change made on the
     * settings screen applies as soon as the user comes back to this one. */
    private var channels: GuidanceChannels = GuidanceChannels()

    /** The [SenseScanLanguage] choice [attachBaseContext] resolved this instance with --
     * see [SenseScanLanguage.isStale]'s KDoc for why [onResume] compares against this
     * rather than any locale. */
    private var appliedLanguage: SenseScanLanguage = SenseScanLanguage.SYSTEM

    private val requestCameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            cameraPermissionGranted = granted
            cameraPermissionDenied = !granted
            if (granted) {
                permissionRationaleText.visibility = View.GONE
                // A denial reported earlier no longer applies once the camera is allowed.
                resetResultToCancelled()
                startScanning()
            } else {
                showPermissionDenied()
                markPermissionDeniedResult()
            }
        }

    /**
     * See [performWifiAddNetworkAction]'s KDoc for why "Connect" needs this rather
     * than plain `startActivity`. Reopened the same day: launching for a result was not
     * enough on its own -- see [handleWifiAddNetworkResult] for the second half.
     */
    private val wifiAddNetworkLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            handleWifiAddNetworkResult(result)
        }

    /** "Scan the package text": the package-text screen answers with the name it saved, or is cancelled. */
    private val packageTextLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                personalLabels.onPackageTextSaved(PackageTextActivity.savedNameFrom(result.data))
            } else {
                personalLabels.onPackageTextCancelled()
            }
        }

    /** See [ChannelSettingsActivity.attachBaseContext]'s KDoc. Remembers [appliedLanguage]
     * so [onResume] can call [SenseScanLanguage.isStale] without reading a locale. */
    override fun attachBaseContext(newBase: Context) {
        val applied = SenseScanLanguage.wrapAndRemember(newBase)
        appliedLanguage = applied.choice
        super.attachBaseContext(applied.context)
    }

    /** The [SenseScanTheme] choice [onCreate] applied to this instance; see [SenseScanTheme.isStale]. */
    private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedTheme = SenseScanTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_scan)
        applySystemBarInsets()
        installUpToolbar(withActions = true)
        // The window title is what TalkBack announces when this screen opens. Set in code,
        // not left to the manifest label, so it follows SenseScan's language, not the phone's.
        title = getString(R.string.sensescan_live_guidance_title)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        permissionRationaleText = findViewById(R.id.permissionRationaleText)
        scanTitle = findViewById(R.id.scanTitle)
        ViewCompat.setAccessibilityHeading(scanTitle, true)
        previewView = findViewById(R.id.previewView)
        frozenPreview = findViewById(R.id.frozenPreview)
        decodedValueText = findViewById(R.id.decodedValueText)
        resultDetailsHeading = findViewById(R.id.resultDetailsHeading)
        readDetailsButton = findViewById(R.id.readDetailsButton)
        readDetailsButton.setOnClickListener { readDetails() }
        readDetailsButton.setActionIcon(R.drawable.sensescan_ic_practice_22)
        detailsReadingStore = DetailsReadingStore(applicationContext)
        detailsToggle = DetailsToggle(resultDetailsHeading, findViewById(R.id.resultDetailsRegion), findViewById(R.id.resultDetailsCard), DetailsExpandedStore(applicationContext)).also { it.bind() }
        resultDetailViews = ResultDetailViews(
            identity = findViewById(R.id.resultIdentity),
            lookup = findViewById(R.id.resultLookup),
            rest = findViewById(R.id.resultMoreDetails),
        )
        lookupOffHint = findViewById(R.id.lookupOffHint)
        lookupOffSettingsButton = findViewById(R.id.lookupOffSettingsButton)
        lookupOffSettingsButton.setOnClickListener { startActivity(lookupSettingsIntent(this)) }
        resultActionsContainer = findViewById(R.id.resultActionsContainer)
        bindResultCard(findViewById(R.id.resultCard), decodedValueText, resultActionsContainer)
        resultActionsStash = findViewById(R.id.resultActionsStash)
        personalLabelButtonsView = findViewById(R.id.personalLabelButtons)
        personalLabelStatusView = findViewById(R.id.personalLabelStatus)
        useThisCodeButton = findViewById(R.id.useThisCodeButton)
        useThisCodeButton.setOnClickListener { useThisCode() }
        useThisCodeButton.setActionIcon(R.drawable.sensescan_ic_check_22)
        scanAgainButton = findViewById(R.id.scanAgainButton)
        scanAgainButton.setOnClickListener { scanAgain() }
        torchSwitch = findViewById(R.id.torchSwitch)
        torchBatteryLine = findViewById(R.id.torchBatteryLine)
        noCodeHintText = findViewById(R.id.noCodeHintText)
        torchSwitch.setOnCheckedChangeListener { _, checked -> if (checked != torchOn) toggleTorch() }
        soundsSwitch = findViewById(R.id.soundsSwitch)

        channelSettingsStore = ChannelSettingsStore(applicationContext)
        channels = channelSettingsStore.load()
        soundsSwitch.isChecked = channels.soundsOn
        val soundsListener = CompoundButton.OnCheckedChangeListener { _, checked -> onSoundsToggled(checked) }
        soundsSwitch.setOnCheckedChangeListener(soundsListener)
        soundsSwitch.tag = soundsListener
        torchSettingsStore = TorchSettingsStore(applicationContext)
        speechSettingsStore = SpeechSettingsStore(applicationContext)
        audioChannelSettingsStore = AudioChannelSettingsStore(applicationContext)
        lookupSettingsStore = LookupSettingsStore(applicationContext)
        personalLabels = PersonalLabelController(
            activity = this,
            store = PersonalLabelStore(personalLabelsFile(applicationContext)),
            buttons = personalLabelButtonsView,
            status = personalLabelStatusView,
            speak = { speechRenderer.speakTextQueued(it) },
            onNameChanged = ::onPersonalLabelChanged,
            focusTarget = { decodedValueText },
            onReadPackageText = { key ->
                packageTextLauncher.launch(readPackageTextIntent(this, key, lastDecodedDescription))
            },
        )
        val gs1Proxy = Gs1ProxySettings.fromBuildConfig()
        val lookupTransport = HttpUrlConnectionTransport(productLookupUserAgent(applicationContext), gs1Proxy.host)
        lookupClient = ProductLookupClient(
            transport = lookupTransport,
            isOnline = { isDeviceOnline(applicationContext) },
            gs1 = gs1Source(lookupTransport, Gs1Credentials.fromBuildConfig(), gs1Proxy),
        )
        pdfLinkFlow = PdfLinkFlow(activity = this, openInBrowser = ::openLinkInBrowser)

        audioOutputDetector = AudioOutputDetector(applicationContext)
        toneRenderer = ToneRenderer()
        hapticRenderer = HapticRenderer(applicationContext)
        // See ImageScanActivity's own construction of SpeechRenderer for why the locale
        // is passed explicitly here rather than left for SpeechRenderer to derive from
        // its own (never-wrapped) appContext.
        // The status callback speaks the first-time hint the moment the engine is ready:
        // the engine starts asynchronously, so at the first onResume it usually is not.
        speechRenderer = SpeechRenderer(applicationContext, SpeechLanguage.localeFor(this)) { status ->
            if (status == SpeechStatus.READY) {
                pendingVolumeText?.let { text ->
                    pendingVolumeText = null
                    speechRenderer.speakTextQueued(text)
                }
                speakFirstTimeHintOnce()
            }
        }
        firstTimeHintStore = FirstTimeHintStore(applicationContext)
        vibrationSettingsProbe = VibrationSettingsProbe(applicationContext)
        batteryStatus = AndroidBatteryStatus(applicationContext)
        volumeNotice = VolumeNotice(
            line = findViewById(R.id.volumeNoticeLine),
            status = AndroidVolumeStatus(applicationContext, { audioChannelSettingsStore.load() }, ::isTouchExplorationOn),
            vibrate = { if (lowBatteryDialog == null && channels.isEnabled(Channel.HAPTICS)) hapticRenderer.play(planHaptics(GuidanceState.DECODED, 1f)) },
            speak = ::speakVolumeNotice,
        )
        codeScanner = CodeScanner(
            context = applicationContext,
            onFrame = { frame, luma -> handleFrame(frame, luma) },
            onDecoded = { decoded -> onDecoded(decoded) },
            onSeveralDecoded = { codes -> showSeveral(codes) },
            onZoomChange = { change -> announceZoom(change) },
        )

        cameraPermissionGranted = hasCameraPermission()

        // A rotation recreates this Activity. If a code had already been decoded
        // and its result was on screen, restore that result instead of falling through
        // to startScanning() in onResume -- which would restart the camera under the
        // result and announce the same value again, exactly the bug T9b fixed for the
        // non-rotation case (see finishDecoding's KDoc). Before a decode, rotation is
        // meant to simply restart scanning, so nothing is restored in that case.
        if (savedInstanceState != null) {
            decodeHandled = savedInstanceState.getBoolean(STATE_DECODE_HANDLED)
            lowBatteryNoticeShown = savedInstanceState.getBoolean(STATE_LOW_BATTERY_NOTICE_SHOWN)
            volumeNotice.warned = savedInstanceState.getBoolean(STATE_VOLUME_WARNED)
            if (savedInstanceState.getBoolean(STATE_TORCH_CHOSEN)) {
                userTorchChoice = savedInstanceState.getBoolean(STATE_TORCH_CHOICE)
            }
            torchModeInUse = savedInstanceState.getString(STATE_TORCH_MODE_IN_USE)
                ?.let { name -> runCatching { TorchMode.valueOf(name) }.getOrNull() }
            lastDecodedValue = savedInstanceState.getString(STATE_DECODED_VALUE)
            lastDecodedFormatName = savedInstanceState.getString(STATE_DECODED_FORMAT_NAME)
                ?.let { name -> runCatching { BarcodeFormatName.valueOf(name) }.getOrNull() }
            lastDecodedDescription = savedInstanceState.getString(STATE_DECODED_DESCRIPTION)
            cameraPermissionDenied = savedInstanceState.getBoolean(STATE_PERMISSION_DENIED) && !cameraPermissionGranted
            // setResult does not survive recreation on its own (see T13 below).
            if (cameraPermissionDenied) markPermissionDeniedResult()
            // The content is rebuilt first: how many saved lines identify the code depends on its kind.
            val restoredContent = lastDecodedValue?.let { value -> scannedContentForRestored(value, lastDecodedFormatName) }
            lastLinkApp = restoredLinkApp(restoredContent, savedInstanceState.getString(STATE_LINK_APP), savedInstanceState.getString(STATE_LINK_APP_PACKAGE))
            lastDecodedDetails = ResultDetailLines.restore(
                savedInstanceState.getStringArrayList(STATE_DECODED_DETAIL_LINES).orEmpty(),
                identityCount = savedInstanceState.getInt(STATE_IDENTITY_LINE_COUNT, restoredContent?.let(::identityLineCountFor) ?: 0),
                lookupCount = savedInstanceState.getInt(STATE_LOOKUP_LINE_COUNT),
            )
            val restoredSeveral = decodeHandled && restoreSeveralCodes(savedInstanceState)
            if (restoredSeveral) {
                // M5: the list was on screen; a rotation only redraws it (no announcement, no preview, no result).
                renderSeveralList(severalCodesMessage(resources, severalCodes.size), null)
            } else if (decodeHandled) {
                // Falls back to the raw value only if this rotated in from a version of
                // this screen that predates the description; a fresh decode always sets it.
                val description = lastDecodedDescription ?: lastDecodedValue.orEmpty()
                decodedValueText.text = endSentence(resources.wordingText(OutcomeKeys.decodedValue, withPaymentNotice(resources, description, restoredContent)))
                decodedValueText.setTextIsSelectable(true)
                if (lastDecodedDetails.all.isNotEmpty()) {
                    detailsToggle.show(true)
                    updateReadDetailsButton()
                    resultDetailViews.show(lastDecodedDetails)
                }
                setLookupOffHint(savedInstanceState.getBoolean(STATE_LOOKUP_OFF_HINT))
                useThisCodeButton.visibility = View.VISIBLE
                enterResultState()
                // ScannedContent is not Parcelable (see this field's own KDoc), so a
                // rotation rebuilds it from the raw value with the same classifier a
                // ZXing read uses, with the saved format so a product code stays a product. Any typed detail ML Kit alone would have carried but
                // that never made it into the raw text (a contact's structured fields
                // beyond what MECARD/VCARD text itself encodes, for instance) is not
                // reconstructed; the description and detail lines above already survived
                // rotation as plain strings regardless, so only the action buttons below
                // can differ from what was first shown.
                lastDecodedContent = restoredContent
                rebuildResultActions(lastDecodedContent ?: ScannedContent.PlainText(lastDecodedValue.orEmpty()), lastDecodedValue.orEmpty())
                personalLabels.restore(
                    lastDecodedContent,
                    savedInstanceState.getBoolean(STATE_LABEL_OFFERED),
                    savedInstanceState.getString(STATE_LABEL_STATUS),
                    savedInstanceState.getBundle(STATE_LABEL_DIALOG),
                )
                // SetResult does not survive this recreation on its own -- only the
                // instance that eventually calls finish() decides what is returned, so a
                // rotation while the result is on screen must reapply it here.
                markResultReadNotUsed()
            }
        }

        if (cameraPermissionGranted) {
            permissionRationaleText.visibility = View.GONE
        } else {
            showPermissionRationale()
        }
    }

    /**
     * Rebuilds [severalCodes] from the saved lists and reports whether there was a list. The typed content
     * is not saved (see [severalCodes]); it comes back from the raw value like a restored single result's.
     */
    private fun restoreSeveralCodes(saved: Bundle): Boolean {
        val values = saved.getStringArrayList(STATE_SEVERAL_VALUES).orEmpty()
        if (values.size < 2) return false
        val formatNames = saved.getStringArrayList(STATE_SEVERAL_FORMAT_NAMES).orEmpty()
        val descriptions = saved.getStringArrayList(STATE_SEVERAL_DESCRIPTIONS).orEmpty()
        severalCodes = values.mapIndexed { index, value ->
            val formatName = formatNames.getOrNull(index)?.let { name -> runCatching { BarcodeFormatName.valueOf(name) }.getOrNull() }
            val content = scannedContentForRestored(value, formatName)
            SeveralCode(value, formatName, descriptions.getOrNull(index) ?: contentDescriptionFor(resources, content, formatName), content)
        }
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_DECODE_HANDLED, decodeHandled)
        outState.putBoolean(STATE_LOW_BATTERY_NOTICE_SHOWN, lowBatteryNoticeShown)
        outState.putBoolean(STATE_VOLUME_WARNED, volumeNotice.warned)
        outState.putBoolean(STATE_PERMISSION_DENIED, cameraPermissionDenied)
        outState.putString(STATE_DECODED_VALUE, lastDecodedValue)
        outState.putString(STATE_DECODED_FORMAT_NAME, lastDecodedFormatName?.name)
        outState.putString(STATE_DECODED_DESCRIPTION, lastDecodedDescription)
        outState.putString(STATE_LINK_APP, lastLinkApp?.name)
        outState.putString(STATE_LINK_APP_PACKAGE, lastLinkApp?.packageName)
        outState.putStringArrayList(STATE_DECODED_DETAIL_LINES, ArrayList(lastDecodedDetails.all))
        outState.putBoolean(STATE_LOOKUP_OFF_HINT, lookupOffHintShown)
        outState.putInt(STATE_LOOKUP_LINE_COUNT, lastDecodedDetails.lookup.size)
        outState.putInt(STATE_IDENTITY_LINE_COUNT, lastDecodedDetails.identity.size)
        outState.putBoolean(STATE_LABEL_OFFERED, personalLabels.saveOffered)
        outState.putString(STATE_LABEL_STATUS, personalLabels.statusText)
        outState.putBundle(STATE_LABEL_DIALOG, personalLabels.dialogState())
        outState.putStringArrayList(STATE_SEVERAL_VALUES, ArrayList(severalCodes.map { it.value }))
        outState.putStringArrayList(STATE_SEVERAL_FORMAT_NAMES, ArrayList(severalCodes.map { it.formatName?.name.orEmpty() }))
        outState.putStringArrayList(STATE_SEVERAL_DESCRIPTIONS, ArrayList(severalCodes.map { it.description }))
        outState.putBoolean(STATE_TORCH_CHOSEN, userTorchChoice != null)
        outState.putBoolean(STATE_TORCH_CHOICE, userTorchChoice == true)
        // The mode the choice was made under, so a mode changed in Settings while this screen
        // is recreated still drops the choice on the next resume.
        outState.putString(STATE_TORCH_MODE_IN_USE, torchModeInUse?.name)
    }

    /**
     * Re-read the permission rather than trusting what [onCreate] found. The user can
     * leave this screen, grant the camera from system Settings and come back; Android
     * usually restarts the process on such a change, but relying on that would leave a
     * blind user facing a silent screen with no tone, no vibration and nothing said,
     * and no way to see that the camera simply never started.
     *
     * Only the positive transition is handled here. Announcing a denial from [onResume]
     * would fire while the system permission dialog is still on screen, since this
     * screen resumes before the user has answered it.
     */
    override fun onResume() {
        super.onResume()
        // The settings screen opens from here, so the language or theme may have changed while
        // this screen sat below it; its resources and voice were built for the old one.
        if (SenseScanLanguage.isStale(appliedLanguage, this) || SenseScanTheme.isStale(appliedTheme, this)) {
            recreate()
            return
        }
        detailsToggle.refresh()
        channels = channelSettingsStore.load()
        // The settings screen may have changed the sounds channels since this screen
        // was last visible; re-sync without re-entering onSoundsToggled (same technique
        // as revertSoundsSwitch below, since setting isChecked to a value that differs
        // from what is on screen right now would otherwise fire the listener).
        applySoundsSwitchChecked(channels.soundsOn)
        // A fresh TorchPolicy per resume, same reasoning as channels above -- the
        // user may have just changed the torch mode on the settings screen and come
        // back. reset() happens in startScanning, not here, since a scan may already be
        // running (this resume did not necessarily follow a restart of it).
        val torchMode = torchSettingsStore.load()
        if (torchModeInUse != null && torchModeInUse != torchMode) userTorchChoice = null
        torchModeInUse = torchMode
        torchPolicy = TorchPolicy(torchMode, lowBattery = ::isBatteryLow)
        speechRenderer.apply(speechSettingsStore.load())
        // The audio channel may have been changed in Configuración too; the tones take it at
        // their next start, the voice at once.
        val audioChannel = audioChannelSettingsStore.load()
        speechRenderer.setChannel(audioChannel)
        toneRenderer.channel = audioChannel
        // Configuración may have changed the search sound; read before the search starts below.
        loadSearchSound()
        cameraPermissionGranted = hasCameraPermission()
        // A decoded result stays on screen until "Scan again"; resuming must not restart
        // the camera underneath it and announce the same code a second time.
        if (cameraPermissionGranted && !decodeHandled) {
            permissionRationaleText.visibility = View.GONE
            // Granted from system settings after a denial: that denial is stale now.
            cameraPermissionDenied = false
            resetResultToCancelled()
            startScanning()
        }
        // M2: the person may have turned product lookup on through "Turn on in Settings" and come
        // back to a result that still says it is off: drop the hint and look the product up now,
        // as a fresh scan would. With lookup still off nothing changes, and nothing is said.
        if (decodeHandled && lookupOffHintShown && lookupSettingsStore.isEnabled()) {
            maybeStartProductLookup(lastDecodedContent ?: ScannedContent.PlainText(lastDecodedValue.orEmpty()))
        }
        // The user may have just come back from the system vibration settings; say so
        // once per resume rather than continuously, and let the voice guide know so it
        // does not speak a direction right on top of this.
        // Not behind the low-battery dialog: nothing speaks over it.
        if (lowBatteryDialog == null && channels.isEnabled(Channel.HAPTICS) &&
            vibrationSettingsProbe.notificationVibration() == SystemVibrationState.OFF
        ) {
            speechRenderer.speakVibrationOffWarning()
            voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        }
        // The volume line follows the volume on every resume; the warning runs once per entry.
        volumeNotice.check()
        // After the announcements above, so it queues behind them; a no-op until the
        // engine is ready (its status callback covers that case) and after the first time.
        speakFirstTimeHintOnce()
        // H9: TalkBack would otherwise start on the camera preview; the title comes first.
        // First entry only: later returns must not make TalkBack lose its place.
        // Posted twice: once the toolbar sat above the content, a focus taken at attach time
        // was dropped by the first window pass (seen in the Robolectric tests, not measured
        // on a device), so the request waits one more turn. Harmless where it was not needed.
        if (!titleFocusHandled && isTouchExplorationOn()) {
            titleFocusHandled = true
            scanTitle.post {
                scanTitle.post { scanTitle.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
            }
        }
    }

    /**
     * Says the low-volume warning. TalkBack gets it as an announcement; otherwise the app voice
     * queues it, or holds it until the engine is ready. Behind the low-battery dialog nothing speaks
     * (the line is on screen and the dialog is read); a TalkBack announcement the dialog dropped is
     * made once it is closed, after the hint.
     */
    private fun speakVolumeNotice(text: String) {
        if (lowBatteryDialog != null) return
        if (isTouchExplorationOn()) {
            // Posted: at the first resume the window is not attached yet, and the title and the hint go first.
            // A hint still held for the low-battery dialog keeps it waiting, so it never comes first.
            lateinit var announce: Runnable
            announce = Runnable {
                pendingVolumeAnnouncement = null
                if (isFinishing || isDestroyed) return@Runnable
                if (pendingTalkBackHint != null) {
                    pendingVolumeAnnouncement = announce
                    volumeNotice.line.postDelayed(announce, LOW_BATTERY_HINT_RECHECK_MILLIS)
                    return@Runnable
                }
                volumeNotice.line.announceForAccessibility(text)
            }
            pendingVolumeAnnouncement = announce
            volumeAnnouncementText = text
            volumeNotice.line.postDelayed(announce, TALKBACK_HINT_DELAY_MILLIS + TALKBACK_VOLUME_EXTRA_DELAY_MILLIS)
        } else if (speechRenderer.isReady) {
            speechRenderer.speakTextQueued(text)
        } else {
            pendingVolumeText = text
        }
    }

    /** The toolbar's up arrow: the same exit as the system back, with the same result. */
    override fun onSupportNavigateUp(): Boolean = navigateUpLikeBack()

    private fun isTouchExplorationOn(): Boolean {
        val manager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.isEnabled && manager.isTouchExplorationEnabled
    }

    /**
     * H4: says how to use the screen through the same queued channel as the screen's other
     * announcements. It was once ever; now it is every time the camera screen opens (testers did not know what moves). The stored flag is
     * still set when the hint was really handed over, but no longer silences it, and
     * [firstTimeHintHandled] stops the resume path and the status callback from both
     * speaking it in one session.
     */
    private fun speakFirstTimeHintOnce() {
        if (!::speechRenderer.isInitialized || !::firstTimeHintStore.isInitialized) return
        if (firstTimeHintHandled || pendingTalkBackHint != null) return
        // Behind the low-battery dialog nothing speaks; the dismissal asks again.
        if (lowBatteryDialog != null) return
        // H9: with TalkBack on the app voice would be talked over by TalkBack announcing the
        // title and preview, so the hint goes through the accessibility system instead, a
        // moment after the title, and is marked seen only once it was handed over.
        if (isTouchExplorationOn()) {
            // Pending, not handled: it counts only once it fires with the screen resumed, and
            // onPause cancels it so the next resume schedules it again.
            val holdUntil = SystemClock.elapsedRealtime() + TALKBACK_HINT_DELAY_MILLIS + LOW_BATTERY_HINT_HOLD_MILLIS
            var hintHeld = false
            lateinit var announce: Runnable
            announce = Runnable {
                pendingTalkBackHint = null
                if (isFinishing || isDestroyed) return@Runnable
                // Once handed over, TalkBack reads the hint even after a dialog's heading, so it is
                // held while the low-battery dialog may still open.
                val mayCome = lowBatteryDialogMayCome()
                if (mayCome && SystemClock.elapsedRealtime() < holdUntil) {
                    hintHeld = true
                    pendingTalkBackHint = announce
                    scanTitle.postDelayed(announce, LOW_BATTERY_HINT_RECHECK_MILLIS)
                    return@Runnable
                }
                if (hintHeld) {
                    Log.i(DIAG_TAG, if (mayCome) "scan hint: held until the cap" else "scan hint: held until the low-battery dialog could no longer open")
                }
                firstTimeHintHandled = true
                scanTitle.announceForAccessibility(resources.wordingText(NoticeKeys.firstTime))
                firstTimeHintStore.markSeen()
            }
            pendingTalkBackHint = announce
            scanTitle.postDelayed(announce, TALKBACK_HINT_DELAY_MILLIS)
            return
        }
        if (!speechRenderer.isReady) return
        firstTimeHintHandled = true
        firstTimeHintStore.markSeen()
        speechRenderer.speakTextQueued(resources.wordingText(NoticeKeys.firstTime))
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * The darkness rule in Automatic may still open the low-battery dialog: the battery is low, the
     * person was not told yet, and no frame came yet or dark frames are counting.
     */
    private fun lowBatteryDialogMayCome(): Boolean =
        !lowBatteryNoticeShown && lowBatteryDialog == null &&
            torchModeInUse == TorchMode.AUTOMATIC && isBatteryLow() &&
            (!torchVisibilityKnown || torchPolicy.darknessPending)

    /** Leaving the screen must not leave the phone buzzing, playing a tone or talking in the user's pocket. */
    override fun onPause() {
        volumeNotice.stopWatching()
        cancelPendingAnnouncements()
        stopLiveFeedback()
        super.onPause()
    }

    /**
     * Drops the TalkBack announcements still waiting for their turn. The hint is not marked as
     * said, so the next resume, or closing the low-battery dialog, schedules it again.
     */
    private fun cancelPendingAnnouncements() {
        pendingTalkBackHint?.let { scanTitle.removeCallbacks(it) }
        pendingVolumeAnnouncement?.let { volumeNotice.line.removeCallbacks(it) }
        pendingVolumeAnnouncement = null
        pendingTalkBackHint = null
    }

    override fun onDestroy() {
        liveFeedbackStopped = true
        // A window left open would leak; the dismissal must not resume anything on a dead screen.
        lowBatteryDialog?.let { dialog ->
            lowBatteryDialog = null
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
        codeScanner.close()
        toneRenderer.stop()
        hapticRenderer.stop()
        speechRenderer.shutdown()
        // A lookup still in flight must never touch a view after this activity is gone.
        activeLookupToken = NO_ACTIVE_LOOKUP
        cancelHeldAnnouncement()
        lookupClient.shutdown()
        personalLabels.dismiss()
        pdfLinkFlow.destroy()
        super.onDestroy()
    }

    /** Stops the camera, tone, haptics and speech, exactly what [onPause] needs to leave the phone silent. */
    private fun stopLiveFeedback() {
        liveFeedbackStopped = true
        codeScanner.stop()
        toneRenderer.stop()
        hapticRenderer.stop()
        hapticDriver.invalidate()
        hapticsWasActive = false
        speechRenderer.stop()
        // codeScanner.stop() already turned the torch off; mirror that here so the
        // button's label is not left saying "Turn torch off" for a torch that is not lit.
        torchOn = false
        Log.d(TORCH_LOG_TAG, "requested=false reason=camera_stopped")
        updateTorchSwitch()
    }

    private fun showPermissionRationale() {
        permissionRationaleText.visibility = View.VISIBLE
        permissionRationaleText.text = resources.wordingText(NoticeKeys.cameraPermissionRationale)
        permissionRationaleText.announceForAccessibility(resources.wordingText(NoticeKeys.cameraPermissionRationale))
        requestCameraPermission.launch(Manifest.permission.CAMERA)
    }

    /** A plain cancellation with no extras. Two-argument form so the cleared data is explicit. */
    private fun resetResultToCancelled() {
        setResult(RESULT_CANCELED, null)
    }

    /** The caller can tell a denied permission from a plain cancellation. */
    private fun markPermissionDeniedResult() {
        val error = scanErrorFor(resources, ScanErrorReason.CAMERA_PERMISSION_DENIED)
        setResult(RESULT_CANCELED, ScanContract.errorIntent(error.reason, error.message))
    }

    private fun showPermissionDenied() {
        permissionRationaleText.visibility = View.VISIBLE
        val text = resources.wordingText(NoticeKeys.cameraPermissionDenied)
        permissionRationaleText.text = text
        permissionRationaleText.announceForAccessibility(text)
    }

    private fun startScanning() {
        // Z1: every scan starts at 1x, silently.
        zoomHintPolicy.reset()
        codeScanner.resetZoom()
        if (!cameraPermissionGranted) return
        liveFeedbackStopped = false
        decodeHandled = false
        voiceGuide.reset()
        torchPolicy.reset()
        noCodeHint.reset()
        noCodeHintText.visibility = View.GONE
        torchVisibilityKnown = false
        // What the person chose by hand wins, in every mode; without a choice, only "Always on"
        // lights a new scan by itself.
        val torchChoice = userTorchChoice
        if (torchChoice != null) torchPolicy.onUserToggle()
        torchOn = torchChoice ?: torchPolicy.startsLit()
        requestTorch(torchOn, "scan_start")
        updateTorchSwitch()
        // A hand-lit torch restored for this scan: the line follows the real torch and battery.
        if (torchOn) updateTorchBatteryLine()
        codeScanner.start(this, previewView)
        toneRenderer.start()
        // The state machine starts in SEARCHING (see GuidanceStateMachine), and no
        // frame has arrived yet, so this is the same "no box" case handleFrame handles
        // below, including its respect for the search ping switch. Pushing the ping
        // unconditionally here made it sound once on entry even when switched off.
        if (channels.isEnabled(Channel.SEARCH_PING)) pushSearchTone() else pushSilentTone()
        // Last, so the dialog pauses everything started above before it can be heard. A dialog
        // that survived a pause is still open: the restart above must be silenced again.
        if (lowBatteryDialog != null) silenceBehindLowBatteryDialog() else queueTorchWithheldNotice()
    }

    private fun handleFrame(frame: DetectionFrame, luma: Int) {
        // A frame the camera had already posted to the main thread can land after the screen was
        // paused or destroyed (a rotation). Its guidance would vibrate or sound with nobody to stop
        // it, and the low-battery dialog's own pause is gone with the old instance.
        if (liveFeedbackStopped) return
        // M5: the camera is off and the list is on screen; a frame still in flight must not restart any guidance.
        if (severalCodes.isNotEmpty()) return
        if (!torchVisibilityKnown) {
            torchVisibilityKnown = true
            // Only known once the camera has actually bound (see CodeScanner.hasTorch);
            // by the time the first frame arrives, binding has completed.
            // A late first frame after a result must not bring the switch back: the camera is off.
            if (resultStateShown) torchSwitchShownBeforeResult = codeScanner.hasTorch
            else torchSwitch.visibility = if (codeScanner.hasTorch) View.VISIBLE else View.GONE
        }

        val nowForTorch = SystemClock.elapsedRealtime()
        if (torchPolicy.onFrame(luma, nowForTorch)) {
            torchOn = true
            requestTorch(true, "auto_dark")
            updateTorchSwitch()
            speechRenderer.speakTorchOn()
            voiceGuide.onSpeech(nowForTorch)
        } else {
            queueTorchWithheldNotice()
        }

        refreshTorchBatteryLine(nowForTorch)

        // Behind the low-battery dialog the search is paused: no guidance, no hints.
        if (lowBatteryDialog != null) return

        val state = stateMachine.onFrame(frame)
        if (noCodeHint.onState(state, SystemClock.elapsedRealtime())) announceNoCodeYet()
        // The code is gone: a later sighting is a new one, so VoiceGuide may ask CLOSER
        // again even if the too-close hint suppressed it for the one just lost.
        if (state == GuidanceState.SEARCHING) voiceGuide.onCodeLost()
        val box = frame.box

        val proximity: Float
        if (state != GuidanceState.DECODED && box != null) {
            // The cue is always computed, channel or no channel: quantizeProximity
            // below needs it for haptics even when the guidance tone itself is muted.
            val cue = cueSmoother.smooth(computeCue(box))
            if (channels.isEnabled(Channel.GUIDANCE_TONES)) {
                toneRenderer.update(planAudioCue(cue, audioOutputDetector.currentMode(), audioTuning))
            } else {
                pushSilentTone()
            }
            if (channels.voiceGuidance && state == GuidanceState.SIGHTED) {
                voiceGuide.onCue(state, cue, SystemClock.elapsedRealtime())?.let { instruction ->
                    speechRenderer.speakDirection(instruction.direction, instruction.namesPhone)
                }
            }
            proximity = cue.proximity
        } else if (state == GuidanceState.SEARCHING) {
            // Nothing in view and no lock held: tell the user the scan is running with
            // the soft, above-guidance-range search ping rather than silence, which the
            // tester could not distinguish from the app doing nothing -- unless the
            // search ping channel is off, in which case silence is exactly what was asked for.
            if (channels.isEnabled(Channel.SEARCH_PING)) {
                pushSearchTone()
            } else {
                pushSilentTone()
            }
            proximity = 0f
        } else {
            // Silence is genuinely intended here: either DECODED (the result is on
            // screen; finishDecoding stops the tone outright a moment later), or a
            // transient box-less frame during the detection-loss grace period while
            // SIGHTED/ALIGNED is still held -- there is no cue to compute yet, and the
            // state is not "searching" either, so the search ping would be misleading.
            if (state != GuidanceState.DECODED) pushSilentTone()
            proximity = 0f
        }

        updateHaptics(state, proximity)

        // speak(CODE_DECODED) below must run before finishDecoding(), so "Scanned" is
        // already queued (QUEUE_FLUSH) before speakDecodedText's QUEUE_ADD call inside
        // finishDecoding appends the description after it. Both calls happen in this
        // same invocation of handleFrame, in this order, so that ordering is guaranteed.
        val now = SystemClock.elapsedRealtime()
        val event = speechAnnouncer.onState(state, proximity, now)
        // With a screen reader on, the result it reads from
        // the focus already starts with "Scanned", so the app voice leaves it out. With the
        // default engine the screen reader used to cut it short; on another engine both
        // were heard. Only the speaking is skipped: VoiceGuide still hears about the event.
        val screenReaderReadsScanned = event == SpeechEvent.CODE_DECODED && isTouchExplorationOn()
        if (event != null) {
            if (!screenReaderReadsScanned) speechRenderer.speak(event)
            voiceGuide.onSpeech(now)
            // CODE_TOO_CLOSE is spoken regardless of the voice-guidance channel, like
            // CODE_UNREADABLE; VoiceGuide must still hear about it so it stops asking
            // CLOSER for this same sighting, or the two instructions would bounce the
            // user back and forth.
            if (event == SpeechEvent.CODE_TOO_CLOSE) voiceGuide.suppressCloser()
        }

        if (state == GuidanceState.DECODED && !decodeHandled) {
            decodeHandled = true
            finishDecoding()
        }
    }

    /**
     * M3: about 15 seconds of searching with no code detected (see [NoCodeHint] for the exact
     * rule). Delivered like the first-time hint: through TalkBack when it is on, so the app voice
     * does not talk over it, and through the app voice otherwise. Never logged.
     */
    private fun announceNoCodeYet() {
        val message = resources.wordingText(NoticeKeys.noCodeYet)
        // Also on screen, for a braille display and for anyone not listening; a plain TextView,
        // so showing it announces nothing by itself.
        noCodeHintText.text = message
        noCodeHintText.visibility = View.VISIBLE
        if (isTouchExplorationOn()) {
            scanTitle.announceForAccessibility(message)
        } else {
            speechRenderer.speakTextQueued(message)
        }
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
    }

    /**
     * Z1: ML Kit zoomed the camera by itself. Shown in the same status line as the no-code hint
     * and delivered the same way, but always queued (never flushing an instruction being spoken).
     * Nothing during a result, the list, or the low-battery dialog.
     */
    private fun announceZoom(change: ZoomChange) {
        if (decodeHandled || severalCodes.isNotEmpty() || lowBatteryDialog != null) return
        val shown = zoomHintPolicy.onChange(change) ?: return
        val message = resources.wordingText(
            when (shown) {
                ZoomChange.ZOOM_IN -> NoticeKeys.zoomIn
                ZoomChange.ZOOM_OUT -> NoticeKeys.zoomOut
                ZoomChange.BACK_TO_NORMAL -> NoticeKeys.zoomNormal
            },
        )
        noCodeHintText.text = message
        noCodeHintText.visibility = View.VISIBLE
        if (isTouchExplorationOn()) {
            scanTitle.announceForAccessibility(message)
        } else {
            speechRenderer.speakTextQueued(message)
        }
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
    }

    /** Test seam: the same path a zoom change from the camera takes. */
    internal fun simulateZoomChangeForTest(change: ZoomChange) = announceZoom(change)

    /** Test seam: the scanner, to observe the zoom reset and feed it zoom suggestions. */
    internal val codeScannerForTest: CodeScanner get() = codeScanner

    /** Reads the battery for [torchPolicy]; remembers the level so the notice can name it. Never logged. */
    private fun isBatteryLow(): Boolean {
        val reading = batteryStatus.read()
        lastBatteryLevel = reading?.levelPercent
        return reading?.isLow == true
    }

    /**
     * The policy withheld a light for a low battery: tell the person once per scan session, in a
     * dialog they can read on screen and on a braille display (see [showLowBatteryDialog]).
     */
    private fun queueTorchWithheldNotice() {
        if (!torchPolicy.takeWithheldNotice() || lowBatteryNoticeShown || lowBatteryDialog != null) return
        showLowBatteryDialog()
    }

    /**
     * A modal dialog with a heading title and one button. TalkBack reads a dialog by itself, so
     * nothing is announced or spoken on top of it. The search is paused behind it: the tone, the
     * haptics and the voice stop, [handleFrame] skips guidance, and the first-time hint waits.
     * Closing it, by the button or by back, resumes all of that. Never logged.
     */
    private fun showLowBatteryDialog() {
        if (isFinishing || isDestroyed) return
        silenceBehindLowBatteryDialog()
        lowBatteryDialog =AlertDialog.Builder(this)
            .setTitle(R.string.sensescan_low_battery_dialog_title)
            .setMessage(
                getString(
                    // In the dark the notice says so: poor light may be why a code is not read.
                    if (torchPolicy.withheldInDark) R.string.sensescan_torch_withheld_low_battery_dark
                    else R.string.sensescan_torch_withheld_low_battery,
                    lastBatteryLevel ?: 0,
                ),
            )
            .setPositiveButton(R.string.sensescan_low_battery_dialog_ok, null)
            .setOnDismissListener { resumeAfterLowBatteryDialog() }
            .showWithHeadingTitle()
    }

    /** Tone, haptics, voice and pending announcements stop; applied when the dialog opens and whenever a scan restarts under it. */
    private fun silenceBehindLowBatteryDialog() {
        pushSilentTone()
        hapticRenderer.stop()
        hapticDriver.invalidate()
        hapticsWasActive = false
        speechRenderer.stop()
        // An announcement posted before the dialog opened would be read over it.
        // The volume warning is said once the dialog is closed, after the hint.
        if (pendingVolumeAnnouncement != null) volumeTextHeldByDialog = volumeAnnouncementText
        cancelPendingAnnouncements()
    }

    private fun resumeAfterLowBatteryDialog() {
        lowBatteryDialog = null
        // Seen only once the person closed it: a rotation with it open shows it again.
        lowBatteryNoticeShown = true
        if (isFinishing || isDestroyed) return
        // A result or the list is on screen: the scan is over, so nothing restarts.
        if (decodeHandled || severalCodes.isNotEmpty()) return
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        noCodeHint.reset()
        if (channels.isEnabled(Channel.SEARCH_PING)) pushSearchTone()
        // After «Entendido» TalkBack landed on the back button. The title takes
        // focus, as when the screen opens; posted twice, so the closing dialog's window is gone.
        if (isTouchExplorationOn()) {
            scanTitle.post {
                scanTitle.post { scanTitle.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
            }
        }
        speakFirstTimeHintOnce()
        volumeTextHeldByDialog?.let { text ->
            volumeTextHeldByDialog = null
            speakVolumeNotice(text)
        }
    }

    /** The user flipped [torchSwitch]: applies it and stops automatic control for the
     * rest of this session (see [TorchPolicy.onUserToggle]). */
    private fun toggleTorch() {
        torchPolicy.onUserToggle()
        torchOn = !torchOn
        userTorchChoice = torchOn
        requestTorch(torchOn, "user")
        updateTorchSwitch()
        if (torchOn) updateTorchBatteryLine()
    }

    /**
     * The torch is on by the person's own choice: while the battery is low, a plain line below
     * the switch says so. It is announced once, when it appears (it is not a live region, so
     * nothing reads it twice), and hidden as soon as a read finds the battery fine. Never logged.
     */
    private fun updateTorchBatteryLine() {
        torchBatteryLineReadAt = SystemClock.elapsedRealtime()
        val reading = batteryStatus.read()
        if (!torchOn || reading?.isLow != true) {
            torchBatteryLine.visibility = View.GONE
            return
        }
        val wasShown = torchBatteryLine.visibility == View.VISIBLE
        torchBatteryLine.text = resources.wordingText(NoticeKeys.torchBattery, reading.levelPercent)
        torchBatteryLine.visibility = View.VISIBLE
        if (!wasShown) torchBatteryLine.announceForAccessibility(torchBatteryLine.text)
    }

    /** The next battery read for the line, at most every few seconds; only while the line is on screen. */
    private fun refreshTorchBatteryLine(now: Long) {
        if (torchBatteryLine.visibility != View.VISIBLE) return
        if (now - torchBatteryLineReadAt < BATTERY_LINE_REFRESH_MILLIS) return
        updateTorchBatteryLine()
    }

    /**
     * The single place the camera is asked for a torch state, logged under `SenseScanTorch`
     * so it can be compared with `adb shell dumpsys media.camera` on a device. It carries
     * the requested state and a fixed reason only, never anything that was scanned.
     */
    private fun requestTorch(on: Boolean, reason: String) {
        Log.d(TORCH_LOG_TAG, "requested=$on reason=$reason")
        codeScanner.setTorch(on)
    }

    /**
     * Mirrors [torchOn] on [torchSwitch]. The switch's listener only acts when the
     * checked state differs from [torchOn], so setting it here, after [torchOn] has
     * already been updated, cannot loop back into [toggleTorch].
     */
    private fun updateTorchSwitch() {
        torchSwitch.isChecked = torchOn
        // Torch off (by hand, or the scan ended): the battery line has nothing left to say.
        if (!torchOn) torchBatteryLine.visibility = View.GONE
    }

    /**
     * The user flipped [soundsSwitch]: applies [GuidanceChannels.withSounds] through
     * [ChannelSettingsStore.applySounds], which persists it and remembers what it silenced, so
     * turning it on brings back only those sounds. Refused when it
     * would leave no guidance at all (guidance tones, search ping, vibration and voice
     * guidance all off) -- the switch reverts without re-entering this listener, and the
     * refusal is spoken through [speechRenderer] rather than announced directly, per
     * this class's KDoc.
     *
     * Turning the sounds off silences [toneRenderer] immediately, rather than waiting
     * for the next analysed frame, so nothing keeps playing under a switch the user has
     * just watched (heard) turn off. Turning it back on needs no equivalent push: the
     * next [handleFrame] call reads [channels] fresh and picks the right tone or ping
     * for whatever state the scan is in, exactly how the search-ping channel already
     * behaves when toggled from the settings screen.
     */
    private fun onSoundsToggled(checked: Boolean) {
        val updated = channelSettingsStore.applySounds(channels, checked)
        if (updated == null) {
            applySoundsSwitchChecked(!checked)
            speechRenderer.speakTextQueued(resources.wordingText(NoticeKeys.channelRefusal))
            voiceGuide.onSpeech(SystemClock.elapsedRealtime())
            return
        }
        channels = updated
        if (!checked) pushSilentTone()
    }

    /**
     * Sets [soundsSwitch]'s checked state without re-entering [onSoundsToggled], used
     * both to revert a refused toggle and to re-sync the switch in [onResume] after the
     * settings screen may have changed it elsewhere -- same technique as
     * [ChannelSettingsActivity.revertWithoutLoop].
     */
    private fun applySoundsSwitchChecked(checked: Boolean) {
        val listener = soundsSwitch.tag as CompoundButton.OnCheckedChangeListener
        soundsSwitch.setOnCheckedChangeListener(null)
        soundsSwitch.isChecked = checked
        soundsSwitch.setOnCheckedChangeListener(listener)
    }

    private fun onDecoded(decoded: DecodedBarcode) {
        // Behind the low-battery dialog nothing is accepted; the code is read again after it closes.
        if (lowBatteryDialog != null || severalCodes.isNotEmpty()) return
        lastDecodedValue = decoded.rawValue
        lastDecodedFormatName = barcodeFormatNameFor(decoded.format)
        lastDecodedContent = decoded.content
    }

    /**
     * Restarts the vibration only when [HapticDriver] says the state or the plan changed.
     *
     * [proximity] is quantised first (see [quantizeProximity]) so a `SIGHTED` pulse
     * period that would otherwise drift by a millisecond every frame settles into a
     * small number of genuinely distinct plans, each of which restarts the pattern
     * exactly once instead of every frame.
     */
    private fun updateHaptics(state: GuidanceState, proximity: Float) {
        if (!channels.isEnabled(Channel.HAPTICS)) {
            // Act only on the on-to-off transition, not on every frame while haptics
            // stays off: stopping the vibrator and invalidating the driver are both
            // binder calls, and handleFrame runs at camera analysis rate (about 13
            // times a second), so doing this unconditionally was ~13 idle binder calls
            // per second for as long as the channel stayed off. Once done, the driver
            // stays invalidated on its own -- nothing here re-validates it -- so the
            // first frame after haptics is switched back on is still treated as a
            // genuine state change and plays from a clean state.
            if (hapticsWasActive) {
                hapticRenderer.stop()
                hapticDriver.invalidate()
                hapticsWasActive = false
            }
            return
        }
        hapticsWasActive = true
        val plan = planHaptics(state, quantizeProximity(proximity))
        hapticDriver.next(state, plan)?.let { hapticRenderer.play(it) }
    }

    private fun pushSilentTone() {
        toneRenderer.update(
            AudioCuePlan(
                frequencyHz = SILENT_FREQUENCY_HZ,
                leftGain = 0f,
                rightGain = 0f,
                pulseHz = 0f,
                glide = GlideDirection.NONE,
            ),
        )
    }

    /** The soft ping that tells the user the scan is running while nothing is in view. */
    private fun pushSearchTone() {
        val sample = searchSample
        if (sample != null) toneRenderer.loopSample(sample) else toneRenderer.update(planSearchTone(audioTuning))
    }

    /** The «Sonido grave» search sound's samples, or null for the synthesized «Sonido agudo» ping; read on resume. */
    private var searchSample: ShortArray? = null
    private var searchSampleSound: SearchSound? = null

    private fun loadSearchSound() {
        val sound = SearchSoundSettingsStore(applicationContext).load()
        if (sound == searchSampleSound) return
        searchSampleSound = sound
        searchSample = sound.sampleRes()?.let { loadSearchSample(applicationContext, it) }
    }

    private fun finishDecoding() {
        if (lowBatteryDialog != null) {
            decodeHandled = false
            return
        }
        val frozenFrame = stopCameraForResult()
        val value = lastDecodedValue.orEmpty()
        val content = lastDecodedContent ?: ScannedContent.PlainText(value)
        // The one sentence this screen shows and speaks for what was decoded -- never
        // the raw value for typed content, and never a Wi-Fi password (see
        // ScannedContentWording's KDoc).
        val linkApp = ContentActions.resolveLinkApp(packageManager, content)
        lastLinkApp = linkApp
        val opensIn = linkApp?.name
        val description = contentDescriptionFor(resources, content, lastDecodedFormatName, opensIn = opensIn)
        lastDecodedDescription = description
        // The on-screen half of that decision: speech stays the bare sentence
        // above, but every field content carries is shown here, one per line.
        val details = resultDetailLinesFor(resources, content, lastDecodedFormatName, opensIn)
        lastDecodedDetails = details
        detailsToggle.show(!(details.all.isEmpty()))
        updateReadDetailsButton()
        resultDetailViews.show(details)
        personalLabels.startCode(content)
        rebuildResultActions(content, value)
        val text = endSentence(resources.wordingText(OutcomeKeys.decodedValue, withPaymentNotice(resources, description, content)))
        // Deliberately no announceForAccessibility and no accessibilityLiveRegion on
        // this TextView (see activity_live_guidance.xml): the app's own TTS is the
        // single voice for this event, via speakDecodedText below, which is queued
        // (QUEUE_ADD) to follow the "Scanned" SpeechEvent already spoken from
        // handleFrame. Previously TalkBack announced this text at the same moment the
        // app said "Scanned", and the tester reported hearing only "Scanned" -- the
        // decoded value was lost. The text remains a normal TextView, so TalkBack still
        // reads it on request when the user explores the screen afterwards.
        decodedValueText.text = text
        decodedValueText.setTextIsSelectable(true)
        // Speak the bare description, not `text`: "Scanned" was already spoken by the
        // CODE_DECODED event, and speaking the prefixed text would say it twice.
        // With TalkBack on, accessibility focus moves to the result below and TalkBack reads
        // it from there, so the app's own voice stays quiet for it: two voices would say it twice.
        // With TalkBack on the app does not say "Scanned" either. TalkBack off: the app speaks it.
        cancelHeldAnnouncement()
        val spokenDescription = withPaymentNotice(resources, description, content)
        // Product lookup: started right here, but its request never delays the announcement by more
        // than LOOKUP_ANNOUNCE_WAIT_MILLIS -- see maybeStartProductLookup's own KDoc.
        val answerExpected = maybeStartProductLookup(content)
        useThisCodeButton.visibility = View.VISIBLE
        enterResultState(frozenFrame)
        // G6: while a lookup answer is expected the number is held, so a product that arrives in time
        // is announced instead of it. The text above is on screen already; only speech and focus wait.
        if (answerExpected) holdAnnouncement(spokenDescription) else announceDecoded(spokenDescription)
        // From this point the result is on screen; leaving by the system back
        // button now tells the caller a code was read, without ever handing over its
        // value -- see ScanContract.EXTRA_READ_NOT_USED's KDoc for why. "Accept and go back"
        // below overwrites this with RESULT_OK; "Scan again" resets it in scanAgain().
        markResultReadNotUsed()
    }

    /**
     * Ends the scan for a result: M4 grabs the current frame (null when there is none) to freeze it
     * in the preview's place, then the tone, the camera and the torch stop. Returns the frame to
     * show. When a result is already on screen (choosing from the several-codes list) the camera
     * is off and the preview hidden, so the frame frozen then is kept rather than captured again.
     */
    private fun stopCameraForResult(): Bitmap? {
        val frozenFrame = if (resultStateShown) heldFrozenFrame else runCatching { capturePreviewFrame() }.getOrNull()
        toneRenderer.stop()
        codeScanner.stop()
        // The result takes the hint's place.
        noCodeHintText.visibility = View.GONE
        // codeScanner.stop() already turned the torch off; mirror that here so the
        // button's label matches once the result screen (with the button still visible)
        // is shown.
        torchOn = false
        Log.d(TORCH_LOG_TAG, "requested=false reason=camera_stopped")
        updateTorchSwitch()
        return frozenFrame
    }

    /** One code of the several-codes list: its text for the button, and what picking it shows. */
    private class SeveralCode(
        val value: String,
        val formatName: BarcodeFormatName?,
        val description: String,
        val content: ScannedContent,
    )

    /**
     * M5: the camera read [codes] together (two or more different ones, see [CodeScanner]). The scan
     * stops like it does for a result, the count is announced (TalkBack reads the outcome text it
     * is focused on; without it the app voice says it, the same single voice as a result), and
     * one button per code lists its type and content. Picking one runs [pickSeveral]. Ignored when
     * a result is already showing. A list is not a read: leaving now is a plain cancellation.
     */
    private fun showSeveral(codes: List<DecodedBarcode>) {
        if (decodeHandled || codes.size < 2 || lowBatteryDialog != null) return
        decodeHandled = true
        val frozenFrame = stopCameraForResult()
        severalCodes = codes.map { decoded ->
            val formatName = barcodeFormatNameFor(decoded.format)
            SeveralCode(decoded.rawValue, formatName, contentDescriptionFor(resources, decoded.content, formatName), decoded.content)
        }
        lastDecodedValue = null
        lastDecodedDescription = null
        lastLinkApp = null
        lastDecodedDetails = ResultDetailLines()
        val message = severalCodesMessage(resources, severalCodes.size)
        renderSeveralList(message, frozenFrame)
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        if (isTouchExplorationOn()) focusDecodedValue() else speechRenderer.speakText(message)
    }

    /** The list's screen: the count as the outcome text, one button per code, nothing else of a result. */
    private fun renderSeveralList(message: String, frozenFrame: Bitmap?) {
        decodedValueText.text = message
        decodedValueText.setTextIsSelectable(false)
        detailsToggle.show(false)
        updateReadDetailsButton()
        resultDetailViews.show(ResultDetailLines())
        setLookupOffHint(false)
        useThisCodeButton.visibility = View.GONE
        parkActionViews(ActionLevel.SECONDARY)
        personalLabels.startCode(null)
        severalCodes.forEach { code -> addResultActionButton(code.description) { pickSeveral(code) } }
        enterResultState(frozenFrame)
    }

    /** Picking a code from the list shows its normal single result, exactly as if it had been the only one read. */
    private fun pickSeveral(code: SeveralCode) {
        severalCodes = emptyList()
        lastDecodedValue = code.value
        lastDecodedFormatName = code.formatName
        lastDecodedContent = code.content
        if (channels.isEnabled(Channel.HAPTICS)) hapticRenderer.play(planHaptics(GuidanceState.DECODED, 1f))
        finishDecoding()
    }

    /**
     * Hiding the switches and the preview makes TalkBack fall back to the first element, the
     * toolbar's "Navigate up". Focus goes to the result instead, requested after layout has
     * settled (posted twice, like the title's first focus). The preview stays hidden from TalkBack.
     */
    private fun focusDecodedValue() {
        decodedValueText.post {
            decodedValueText.post {
                decodedValueText.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
            }
        }
    }

    /**
     * The scan has finished and the camera is off, so "Torch" and "Sounds" mean nothing
     * any more and are hidden, and the frozen preview must not be announced as the
     * "Live camera preview". It is marked not important for accessibility rather than
     * relabelled: the decoded value, its details and its actions follow right after it, so
     * a label would only add a stop that tells a screen reader user nothing they can use.
     * [leaveResultState] undoes all of it on "Scan again". Neither touches the torch logic.
     */
    private fun enterResultState(frozenFrame: Bitmap? = null) {
        if (!resultStateShown) {
            torchSwitchShownBeforeResult = torchSwitch.visibility == View.VISIBLE
            previewImportanceBeforeResult = previewView.importantForAccessibility
            resultStateShown = true
        }
        torchSwitch.visibility = View.GONE
        soundsSwitch.visibility = View.GONE
        previewView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        showFrozenFrame(frozenFrame)
    }

    /**
     * M4: the preview's SurfaceView keeps a stale frame that redraws stretched when the screen scrolls, so
     * on a result it is hidden and [frame] stands in for it in [frozenPreview] (fixed scale, not for
     * accessibility). With no frame (none captured, or a result restored after a rotation: the bitmap is
     * never saved) both stay hidden, a judgement call: a blank gap is better than a distorted picture.
     */
    private fun showFrozenFrame(frame: Bitmap?) {
        heldFrozenFrame = frame
        previewView.visibility = View.GONE
        if (frame != null) frozenPreview.setImageBitmap(frame) else frozenPreview.setImageDrawable(null)
        frozenPreview.visibility = if (frame != null) View.VISIBLE else View.GONE
    }

    /** Scanning again: the switches return with their real state, and the preview is live (and described) again. */
    private fun leaveResultState() {
        resultStateShown = false
        soundsSwitch.visibility = View.VISIBLE
        torchSwitch.visibility = if (torchSwitchShownBeforeResult) View.VISIBLE else View.GONE
        previewView.importantForAccessibility = previewImportanceBeforeResult
        heldFrozenFrame = null
        frozenPreview.setImageDrawable(null)
        frozenPreview.visibility = View.GONE
        previewView.visibility = View.VISIBLE
    }

    /** See [finishDecoding]'s and [onCreate]'s calls for when this applies. */
    private fun markResultReadNotUsed() {
        setResult(RESULT_CANCELED, readNotUsedIntent())
    }

    /**
     * Starts a product lookup for [content] when [content] is a kind this feature looks
     * up ([CachingProductLookup.lookupFor]); called only from
     * [finishDecoding], strictly after the offline announcement it already spoke, so a
     * lookup -- which needs the network -- never delays or blocks it.
     *
     * The switch does not stop the call: [CachingProductLookup] answers from the on-device
     * cache whatever the switch says, and with the switch off it never makes a request
     * and says nothing when nothing is saved.
     *
     * Always resets [activeLookupToken] to [NO_ACTIVE_LOOKUP] first: a decode replacing
     * whatever was on screen before must drop any lookup still in flight for the
     * *previous* one, exactly like "Scan again" does in [scanAgain].
     */
    private fun maybeStartProductLookup(content: ScannedContent): Boolean {
        activeLookupToken = NO_ACTIVE_LOOKUP
        setLookupOffHint(false)
        var nothingToShow = false
        val preferLocalizedName = resources.configuration.locales[0].language.equals(SPANISH_LANGUAGE_TAG, ignoreCase = true)
        // lookupFor sends a Spanish medicine to CIMA and a product to Open Food Facts; it returns
        // null for every other kind (and for a medicine of any other country), so nothing is asked.
        // A name the user saved for this code is answered first, with no request (see CachingProductLookup).
        val lookup = CachingProductLookup(
            lookupClient,
            ProductCache(productCacheFile(applicationContext)),
            labels = PersonalLabelStore(personalLabelsFile(applicationContext)),
        )
        activeLookupToken = lookup.lookupFor(
            content,
            preferLocalizedName,
            lookupSettingsStore.isEnabled(),
            onNothingToShow = {
                nothingToShow = true
                setLookupOffHint(true)
                personalLabels.offerSave()
            },
        ) { token, result ->
            if (token != activeLookupToken) return@lookupFor
            onLookupAnswer(result)
        } ?: run {
            // Never looked up (a medicine outside CIMA's reach): nothing will name it, so offer a name.
            personalLabels.offerSave()
            return false
        }
        // True when an answer (a request's, the cache's or the user's own label) is on its way.
        return !nothingToShow
    }

    /** What a lookup answer does: with an announcement held, a named product replaces the number in it. */
    private fun onLookupAnswer(result: ProductLookupResult) {
        if (heldAnnouncement == null) {
            handleLookupResult(result)
        } else if (productNameFor(resources, result) == null) {
            // Nothing that names it: the number goes out first, as it always did, then the result follows.
            releaseHeldAnnouncement()
            handleLookupResult(result)
        } else {
            cancelHeldAnnouncement()
            val talkBackReadsResult = isTouchExplorationOn()
            // TalkBack reads the text that now carries the product from the focus; the app voice
            // speaks the product sentence itself only when TalkBack is off.
            handleLookupResult(result, speakResult = !talkBackReadsResult)
            afterAnnouncement(talkBackReadsResult)
        }
    }

    /** The decoded sentence speech, or the focus move that makes TalkBack read it, then the details if the setting asks. */
    private fun announceDecoded(spokenDescription: String) {
        // Speak the bare description, not the prefixed text: "Scanned" was already spoken by the
        // CODE_DECODED event, and speaking the prefixed text would say it twice.
        // With TalkBack on, accessibility focus moves to the result and TalkBack reads it from
        // there, so the app's own voice stays quiet for it: two voices would say it twice.
        val talkBackReadsResult = isTouchExplorationOn()
        if (!talkBackReadsResult) speechRenderer.speakDecodedText(spokenDescription)
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        afterAnnouncement(talkBackReadsResult)
    }

    private fun afterAnnouncement(talkBackReadsResult: Boolean) {
        if (talkBackReadsResult) focusDecodedValue()
        // The Settings switch: the details follow the sentence (after the focus move with TalkBack).
        if (detailsReadingStore.isEnabled()) {
            if (talkBackReadsResult) decodedValueText.post { decodedValueText.post { readDetails() } } else readDetails(automatic = true)
        }
    }

    /** G6: [announceDecoded] after [LOOKUP_ANNOUNCE_WAIT_MILLIS], unless a lookup answer settles it first. */
    private fun holdAnnouncement(spokenDescription: String) {
        val release = Runnable {
            heldAnnouncement = null
            announceDecoded(spokenDescription)
        }
        heldAnnouncement = release
        announceHandler.postDelayed(release, LOOKUP_ANNOUNCE_WAIT_MILLIS)
    }

    /** Drops a held announcement without saying it: the scan it belonged to is gone. */
    private fun cancelHeldAnnouncement() {
        heldAnnouncement?.let(announceHandler::removeCallbacks)
        heldAnnouncement = null
    }

    /** Says a held announcement now. */
    private fun releaseHeldAnnouncement() {
        val release = heldAnnouncement ?: return
        announceHandler.removeCallbacks(release)
        release.run()
    }

    /**
     * The user saved, changed or deleted the name of the code on screen. A name replaces the
     * lookup's lines and buttons with their own; a delete (null) runs the lookup again so the
     * result goes back to what the databases say. [PersonalLabelController] already showed and
     * said the confirmation.
     */
    private fun onPersonalLabelChanged(name: String?) {
        val content = lastDecodedContent ?: return
        // Naming the code settles a held announcement: it is said now, then the confirmation follows.
        releaseHeldAnnouncement()
        replaceLookupLines(emptyList())
        showProductName(null)
        if (name == null) {
            maybeStartProductLookup(content)
            return
        }
        activeLookupToken = NO_ACTIVE_LOOKUP
        setLookupOffHint(false)
        rebuildResultActions(content, lastDecodedValue.orEmpty())
        handleLookupResult(ProductLookupResult.PersonalLabel(name), speakResult = false)
    }

    /**
     * Puts the product's [name] in the top sentence in place of the generic product word or the
     * digits (null puts the generic sentence back). Silent: the lookup sentence is already spoken,
     * and the view has no live region. The same sentence is what "Accept and go back" and Copy return.
     */
    private fun showProductName(name: String?) {
        val content = lastDecodedContent ?: return
        val description = contentDescriptionFor(resources, content, lastDecodedFormatName, name, lastLinkApp?.name)
        lastDecodedDescription = description
        decodedValueText.text = endSentence(resources.wordingText(OutcomeKeys.decodedValue, description))
    }

    /** Shows [lines] as the lookup's part of the details, in place of the previous lookup lines. */
    private fun replaceLookupLines(lines: List<String>) {
        lastDecodedDetails = lastDecodedDetails.withLookup(lines)
        detailsToggle.show(!(lastDecodedDetails.all.isEmpty()))
        updateReadDetailsButton()
        resultDetailViews.show(lastDecodedDetails)
    }

    /**
     * With the lookup switch off and nothing saved for a product code, the details say so
     * and offer "Turn on in Settings". Shown only -- never spoken, so repeated scans stay quiet.
     * Cleared on "Scan again" and by every new decode.
     */
    private fun setLookupOffHint(show: Boolean) {
        lookupOffHintShown = show
        val visibility = if (show) View.VISIBLE else View.GONE
        lookupOffHint.visibility = visibility
        lookupOffSettingsButton.visibility = visibility
        if (show) detailsToggle.show(true)
    }

    /**
     * Adds [result]'s detail lines to whatever is already on screen and speaks its
     * sentence, queued so it follows the offline announcement rather than cutting it
     * off -- the same [SpeechRenderer.speakTextQueued] mechanism [onSoundsToggled]'s
     * refusal message already uses.
     */
    private fun handleLookupResult(result: ProductLookupResult, speakResult: Boolean = true) {
        replaceLookupLines(productLookupDetailLines(resources, result))
        showProductName(productNameFor(resources, result))
        detailsToggle.show(true)
        // A CIMA answer with a patient leaflet adds it as a link (it opens a web page), through
        // the same confirmation dialog as "Open link".
        (result as? ProductLookupResult.MedicineFound)?.let(::medicineLeafletLink)?.let { leaflet ->
            // After the other content actions, before the name buttons: the place the order gives it.
            val leafletButton = newLinkButton(getString(R.string.sensescan_lookup_leaflet_link)) { showOpenLinkDialog(leaflet) }
            val at = resultActionsContainer.indexOfChild(personalLabelButtonsView)
            if (at >= 0) resultActionsContainer.addView(leafletButton, at) else resultActionsContainer.addView(leafletButton)
        }
        personalLabels.onLookupResult(result)
        // After a save the confirmation is the one thing said; the label itself is on screen.
        if (speakResult) speechRenderer.speakTextQueued(productLookupSpokenTextFor(resources, result))
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
    }

    /**
     * Test seam: drives the same path [handleFrame] takes once a code decodes
     * ([onDecoded] then [finishDecoding]), without a real camera frame or
     * [CodeScanner]. Internal only so a Robolectric test can simulate a decode
     * directly -- see `ScanActivityProductLookupTest`, and [connectToWifi]'s own KDoc
     * for the same pattern.
     */
    internal fun simulateDecodedForTest(content: ScannedContent, rawValue: String, formatName: BarcodeFormatName?) {
        lastDecodedValue = rawValue
        lastDecodedFormatName = formatName
        lastDecodedContent = content
        // handleFrame marks the decode handled before it reaches finishDecoding.
        decodeHandled = true
        finishDecoding()
    }

    /** Test seam: the camera reported several codes at once; see [showSeveral]. */
    internal fun simulateSeveralDecodedForTest(codes: List<DecodedBarcode>) = showSeveral(codes)

    /** Test seam: whether the tone is silent right now. */
    internal fun toneIsSilentForTest(): Boolean = toneRenderer.isSilent

    /** Test seam: feeds [frame] to the same path a camera frame takes (see [simulateDecodedForTest]). */
    internal fun simulateFrameForTest(frame: DetectionFrame, luma: Int = 128) = handleFrame(frame, luma)

    /**
     * "Accept and go back": confirms the decoded value back to the caller. [formatNameFor]
     * is recomputed here rather than cached from [finishDecoding], since it is a pure
     * function of [lastDecodedFormatName] and the current locale -- cheap enough to not
     * need its own field, and always in sync with what was actually spoken.
     */
    private fun useThisCode() {
        val value = lastDecodedValue ?: return
        val formatName = formatNameFor(resources, lastDecodedFormatName)
        val content = lastDecodedContent ?: ScannedContent.PlainText(value)
        val result = ScanResult(
            value,
            formatName,
            description = lastDecodedDescription,
            warnings = scanWarningsFor(resources, content),
            dni = scanDniOf(content),
        )
        setResult(RESULT_OK, ScanContract.resultIntent(result))
        finish()
    }

    /**
     * M1: "Copy" puts the decoded content and every detail line the result shows right now
     * (so the product lookup lines too, once they arrived) on the clipboard, one per line
     * (see [copyableResultText]), and announces it: through TalkBack when it is on, so the
     * app voice does not talk over it, and through the app voice otherwise. Nothing logs the text.
     */
    private fun copyResult() {
        val description = lastDecodedDescription ?: lastDecodedValue ?: return
        copyResultToClipboard(copyableResult(resources, description, lastDecodedDetails.all, lastDecodedContent, lastDecodedValue))
        announceCopied()
    }

    /** "Read details" shows whenever the result has details to read. */
    private fun updateReadDetailsButton() {
        readDetailsButton.visibility = if (lastDecodedDetails.all.isEmpty()) View.GONE else View.VISIBLE
    }

    /**
     * Speaks the Details section, the same way [announceCopied] says its confirmation: through
     * TalkBack when it is on, otherwise in the app voice. A press interrupts what is being said;
     * [automatic] (the Settings switch) queues behind the result sentence instead.
     */
    private fun readDetails(automatic: Boolean = false) {
        val text = lastDecodedDetails.spokenText()
        if (text.isEmpty()) return
        if (isTouchExplorationOn()) {
            decodedValueText.announceForAccessibility(text)
        } else if (detailsSpeaking && !automatic) {
            // The button reads "Stop reading" while the app voice reads the details.
            speechRenderer.stop()
            setDetailsSpeaking(false)
        } else {
            setDetailsSpeaking(speechRenderer.speakDetails(text, queued = automatic) { setDetailsSpeaking(false) })
            voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        }
    }

    /** True from when the app voice gets the details until they finish or are dropped. */
    private var detailsSpeaking = false

    private fun setDetailsSpeaking(speaking: Boolean) {
        detailsSpeaking = speaking
        readDetailsButton.setText(if (speaking) R.string.sensescan_stop_reading_button else R.string.sensescan_read_details_button)
    }

    /** The confirmation both Copy actions share. */
    private fun announceCopied() {
        val message = resources.wordingText(OutcomeKeys.copiedToClipboard)
        if (isTouchExplorationOn()) {
            decodedValueText.announceForAccessibility(message)
        } else {
            speechRenderer.speakTextQueued(message)
            voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        }
    }

    /** Resets every stage of the pipeline and resumes scanning from a clean slate. */
    private fun scanAgain() {
        // The result markResultReadNotUsed set for the code just left behind no
        // longer applies once scanning restarts -- back out of the new scan must not
        // report the old one as read-but-unused.
        resetResultToCancelled()
        // A product lookup still in flight for the scan just left behind must never
        // land on the fresh one -- see maybeStartProductLookup's own KDoc.
        activeLookupToken = NO_ACTIVE_LOOKUP
        cancelHeldAnnouncement()
        stateMachine.reset()
        cueSmoother.reset()
        hapticDriver.invalidate()
        hapticsWasActive = false
        speechAnnouncer.reset()
        voiceGuide.reset()
        noCodeHint.reset()
        noCodeHintText.visibility = View.GONE
        // A new scan session: the low-battery dialog may show again.
        lowBatteryNoticeShown = false
        codeScanner.resetTarget()
        lastDecodedValue = null
        lastLinkApp = null
        severalCodes = emptyList()
        decodeHandled = false

        decodedValueText.text = ""
        decodedValueText.setTextIsSelectable(false)
        lastDecodedDetails = ResultDetailLines()
        detailsToggle.show(false)
        updateReadDetailsButton()
        resultDetailViews.show(ResultDetailLines())
        parkActionViews(ActionLevel.SECONDARY)
        personalLabels.startCode(null)
        setLookupOffHint(false)
        useThisCodeButton.visibility = View.GONE
        leaveResultState()
        startScanning()
        // After "Scan again" TalkBack stayed on the button and nothing was said,
        // so a blind user could not tell the search had restarted. Do what opening the screen
        // does: the title takes focus and the camera hint is given again.
        firstTimeHintHandled = false
        speakFirstTimeHintOnce()
        if (isTouchExplorationOn()) {
            scanTitle.post { scanTitle.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
        }
    }

    /**
     * One button per tester-approved action for [content]'s kind, right after
     * "Accept and go back" and before the details section -- see [ContentActions] for what
     * each kind gets and why payment and the other untyped kinds get nothing at all.
     * [rawValue] is passed through only so a "Connect" tap can read a Wi-Fi password
     * out of it at the moment it is needed; it is never read here.
     */
    private fun rebuildResultActions(content: ScannedContent, rawValue: String) {
        val specs = contentActionSpecs(
            content,
            rawValue,
            opensIn = { link -> lastLinkApp?.nameFor(link.url) },
            handlers = ContentActionHandlers(
                openLink = ::showOpenLinkDialog,
                connectWifi = { wifi -> connectToWifi(wifi, rawValue) },
                // The password is read only when this is tapped.
                showWifiPassword = { wifi, password -> showWifiPasswordDialog(wifi, password) { announceCopied() } },
                showTwoFactorSecret = { setup, secret -> showTwoFactorSecretDialog(setup, secret) { announceCopied() } },
                perform = { intent -> performContentAction(intent) },
            ),
        )
        // The primary action is the first content action, or scanning again when there is none.
        val scanAgainIsPrimary = specs.isEmpty() || primaryActionFor(content) == PrimaryResultAction.SCAN_AGAIN
        val contentButtons = buildContentButtons(specs, firstIsPrimary = !scanAgainIsPrimary)
        parkActionViews(if (scanAgainIsPrimary) ActionLevel.PRIMARY else ActionLevel.SECONDARY)
        // M1: "Copy" after "Accept and go back".
        val copy = newActionButton(getString(R.string.sensescan_image_scan_copy_button), icon = R.drawable.sensescan_ic_copy_22) { copyResult() }
        // The visual order is the reading and the focus order: the primary action, Read details, the other
        // content actions (the leaflet link joins them when it arrives), the name buttons and their
        // confirmation, Accept and go back, Copy and, unless it is the primary action, Scan again.
        resultActionsContainer.placeInOrder(
            buildList {
                if (scanAgainIsPrimary) add(scanAgainButton) else add(contentButtons.first())
                add(readDetailsButton)
                addAll(if (scanAgainIsPrimary) contentButtons else contentButtons.drop(1))
                add(personalLabelButtonsView)
                add(personalLabelStatusView)
                add(useThisCodeButton)
                add(copy)
                if (!scanAgainIsPrimary) add(scanAgainButton)
            },
        )
    }

    /**
     * Empties the ordered actions and sends the views that take part in them back to their places:
     * Read details, Accept and the name views to the hidden stash, and Scan again, rebuilt at [scanAgainLevel]
     * when that is not its current one, to where it sits while scanning, after the details.
     */
    private fun parkActionViews(scanAgainLevel: ActionLevel) {
        resultActionsContainer.removeAllViews()
        listOf(readDetailsButton, useThisCodeButton, personalLabelButtonsView, personalLabelStatusView).forEach { view ->
            if (view.parent !== resultActionsStash) {
                (view.parent as? ViewGroup)?.removeView(view)
                resultActionsStash.addView(view)
            }
        }
        setScanAgainLevel(scanAgainLevel)
        val detailsCard = findViewById<View>(R.id.resultDetailsCard)
        val column = detailsCard.parent as ViewGroup
        if (scanAgainButton.parent !== column) {
            (scanAgainButton.parent as? ViewGroup)?.removeView(scanAgainButton)
            column.addView(scanAgainButton, column.indexOfChild(detailsCard) + 1)
        }
    }

    /** The Primary and Secondary look come from the theme's style, which cannot change on a built view, so a change of level builds a new button. */
    private fun setScanAgainLevel(level: ActionLevel) {
        if (level == scanAgainLevel) return
        val icon = if (level == ActionLevel.PRIMARY) R.drawable.sensescan_ic_camera_28 else R.drawable.sensescan_ic_camera_22
        val fresh = newActionButton(getString(R.string.sensescan_scan_again_button), level, icon) { scanAgain() }
        fresh.id = R.id.scanAgainButton
        val parent = scanAgainButton.parent as? ViewGroup
        if (parent != null) {
            val index = parent.indexOfChild(scanAgainButton)
            parent.removeView(scanAgainButton)
            parent.addView(fresh, index)
        }
        scanAgainButton = fresh
        scanAgainLevel = level
    }

    private fun addResultActionButton(label: String, onClick: () -> Unit) = resultActionsContainer.addActionButton(label, onClick = onClick)

    /**
     * "Open link"'s confirmation: names the real host and every warning
     * [ContentActions.openLinkDialogMessage] found before anything opens, per the
     * feature's "announce first, act never" rule. Only tapping "Open" does
     * anything: it starts [pdfLinkFlow], which asks the link's server what it leads to, opens
     * a PDF in the PDF reader and sends everything else to the browser. "Cancel" (or leaving
     * the dialog) does nothing, and nothing is requested before "Open".
     */
    internal fun showOpenLinkDialog(link: ScannedContent.WebLink) {
        AlertDialog.Builder(this)
            .setMessage(ContentActions.openLinkDialogMessage(resources, link, lastLinkApp?.nameFor(link.url)))
            .setPositiveButton(R.string.sensescan_open_link_dialog_open) { _, _ -> pdfLinkFlow.open(link.url) }
            .setNegativeButton(R.string.sensescan_open_link_dialog_cancel, null)
            .show()
    }

    /**
     * The browser, exactly as "Open" did before the PDF flow existed; [pdfLinkFlow] falls
     * back to it for anything that is not a PDF. Internal only so a test can wire it in.
     */
    internal fun openLinkInBrowser(url: String) {
        performContentAction(lastLinkApp?.openIntentFor(url) ?: ContentActions.openLinkIntent(url, null))
    }

    /**
     * "Connect": Android's own add-network confirmation from API 30 (see
     * [ContentActions.canSuggestWifiNetwork]); below that, or for a security type
     * suggestions cannot express (WEP, unknown), this only opens plain Wi-Fi settings
     * and tells the user which network to choose there -- the password is never
     * touched in that fallback at all.
     *
     * Internal (rather than private) only so a Robolectric test can call it directly
     * without first driving a whole decode through the camera pipeline -- see
     * `WifiConnectLaunchTest`.
     */
    internal fun connectToWifi(wifi: ScannedContent.Wifi, rawValue: String) {
        val addNetworkIntent = if (ContentActions.canSuggestWifiNetwork(wifi.security)) {
            ContentActions.wifiAddNetworkIntent(wifi, rawValue)
        } else {
            null
        }
        if (addNetworkIntent != null) {
            performWifiAddNetworkAction(addNetworkIntent)
        } else if (performContentAction(ContentActions.wifiSettingsIntent())) {
            speechRenderer.speakTextQueued(resources.wordingText(OutcomeKeys.wifiChooseNetwork, wifi.ssid))
            voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        }
    }

    /**
     * [addNetworkIntent] must be started *for a result*, not with plain
     * [android.app.Activity.startActivity] -- on Android 11, `Settings`' own
     * `AddAppNetworksActivity` reads the calling package to decide who is asking, which
     * a plain `startActivity` never supplies, so the system dialog finished itself in
     * about 40 ms with nothing shown (found by the tester on a Moto G9 Plus). Routing
     * through [wifiAddNetworkLauncher] -- registered at construction, same as
     * [requestCameraPermission] -- supplies that calling package the way `Settings`
     * expects on every API level this intent can be built on. The result must be read:
     * for a network already saved on the phone Android shows nothing and returns
     * "already exists" at once, so [handleWifiAddNetworkResult] is the only thing that
     * tells the user (see [ContentActions.wifiAddResultMessage]).
     */
    private fun performWifiAddNetworkAction(addNetworkIntent: Intent) {
        try {
            wifiAddNetworkLauncher.launch(addNetworkIntent)
        } catch (error: ActivityNotFoundException) {
            speechRenderer.speakTextQueued(resources.wordingText(OutcomeKeys.noApp))
            voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        }
    }

    /**
     * Reopened: when the scanned network is already saved on the phone, Android's
     * own add-network dialog shows nothing at all and finishes at once -- found by the
     * tester with an invented network still working while a real, already-saved one did
     * not. [wifiAddOutcomeOf] reads [result] to tell that apart from an actual add or
     * failure; only [WifiAddOutcome.ALREADY_SAVED] and [WifiAddOutcome.FAILED] are
     * spoken here, since those are the two outcomes with no dialog UI of their own to
     * have told the user already -- see [WifiAddOutcome]'s own KDoc.
     */
    private fun handleWifiAddNetworkResult(result: ActivityResult) {
        val message = ContentActions.wifiAddResultMessage(resources, result.resultCode, result.data) ?: return
        speechRenderer.speakTextQueued(message)
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
    }

    /**
     * Starts [intent], the one place any T11 action actually acts. Every action is
     * reached only through an explicit tap the user made with TalkBack (a button or a
     * dialog's "Open"), never automatically. Returns whether it started, so a caller
     * that has more to say only when it actually launched (see [connectToWifi]) can
     * check that first. A missing handler announces the same "no app" message
     * [speechRenderer] already uses for every other queued announcement on this screen.
     */
    private fun performContentAction(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (error: ActivityNotFoundException) {
        speechRenderer.speakTextQueued(resources.wordingText(OutcomeKeys.noApp))
        voiceGuide.onSpeech(SystemClock.elapsedRealtime())
        false
    }

    private companion object {
        /** How long after the title takes focus TalkBack gets before the first-time hint. */
        const val TALKBACK_HINT_DELAY_MILLIS = 1500L

        /** How often a held hint asks again whether the low-battery dialog may still open. */
        const val LOW_BATTERY_HINT_RECHECK_MILLIS = 250L

        /** The longest a hint is held for the low-battery dialog, after its usual delay. */
        const val LOW_BATTERY_HINT_HOLD_MILLIS = 6000L

        /** The low-volume announcement follows the first-time hint. */
        const val TALKBACK_VOLUME_EXTRA_DELAY_MILLIS = 2500L
        const val SILENT_FREQUENCY_HZ = 440f
        /** How often the battery is read again while the battery line is shown. */
        const val BATTERY_LINE_REFRESH_MILLIS = 5_000L
        /** No lookup in flight, or its scan has since moved on; never a token [ProductLookupClient.lookup] actually returns (starts at 1). */
        const val NO_ACTIVE_LOOKUP = 0
        const val SPANISH_LANGUAGE_TAG = "es"
        const val STATE_DECODE_HANDLED = "decodeHandled"
        const val STATE_LOOKUP_OFF_HINT = "lookupOffHint"
        const val STATE_LOOKUP_LINE_COUNT = "lookupLineCount"
        const val STATE_IDENTITY_LINE_COUNT = "identityLineCount"
        const val STATE_LABEL_OFFERED = "labelOffered"
        const val STATE_LABEL_STATUS = "labelStatus"
        const val STATE_LABEL_DIALOG = "labelDialog"
        const val STATE_LOW_BATTERY_NOTICE_SHOWN = "lowBatteryNoticeShown"
        const val STATE_VOLUME_WARNED = "volumeWarned"
        const val STATE_TORCH_CHOSEN = "torchChosen"
        const val STATE_TORCH_CHOICE = "torchChoice"
        const val STATE_TORCH_MODE_IN_USE = "torchModeInUse"
        const val TORCH_LOG_TAG = "SenseScanTorch"

        /** Diagnostic log tag the device checks read with `adb logcat -s SenseScanDiag`. */
        const val DIAG_TAG = "SenseScanDiag"
        const val STATE_PERMISSION_DENIED = "permissionDenied"
        const val STATE_DECODED_VALUE = "decodedValue"
        const val STATE_DECODED_FORMAT_NAME = "decodedFormatName"
        const val STATE_DECODED_DESCRIPTION = "decodedDescription"
        const val STATE_LINK_APP = "linkApp"
        const val STATE_LINK_APP_PACKAGE = "linkAppPackage"
        const val STATE_DECODED_DETAIL_LINES = "decodedDetailLines"
        const val STATE_SEVERAL_VALUES = "severalValues"
        const val STATE_SEVERAL_FORMAT_NAMES = "severalFormatNames"
        const val STATE_SEVERAL_DESCRIPTIONS = "severalDescriptions"
    }
}
