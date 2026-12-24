package com.sensescan.ui

import com.sensescan.guidance.result.PrimaryResultAction
import com.sensescan.guidance.result.primaryActionFor
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.ActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import com.sensescan.feedback.haptics.HapticRenderer
import com.sensescan.feedback.speech.SpeechRenderer
import com.sensescan.feedback.speech.SpeechStatus
import com.sensescan.guidance.channels.Channel
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.WifiAddOutcome
import com.sensescan.guidance.content.midSentence
import com.sensescan.guidance.content.wifiAddOutcomeOf
import com.sensescan.guidance.haptics.planHaptics
import com.sensescan.guidance.state.GuidanceState
import com.sensescan.guidance.wording.DocumentKeys
import com.sensescan.guidance.wording.ImageOutcomeKeys
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.ResultKeys
import com.sensescan.scanner.BarcodeFormatName
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.ImageCodeReader
import com.sensescan.scanner.barcodeFormatNameFor
import com.sensescan.scanner.document.DocumentFailure
import com.sensescan.scanner.document.DocumentScanOutcome
import com.sensescan.scanner.document.DocumentSource
import com.sensescan.scanner.document.LocatedCode
import com.sensescan.scanner.scannedContentForRestored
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
 * Reads a code from a still image, with no camera, tone, search ping or
 * guidance of any kind -- the WCAG 2.5.4 alternative to [ScanActivity]'s "move the
 * phone" input.
 *
 * **Why this screen exists rather than a button on [ScanActivity].** T12a first tried
 * a "Read code from an image" button that opened the picker from the live screen and
 * handled the outcome there. On the device, after the picker returned, the camera
 * restarted with its search ping while TalkBack was still announcing the screen, and
 * the "no code found" message was lost underneath both; the tester also found mixing
 * live camera and gallery reading on one screen confusing. This screen is a completely
 * separate flow: it opens the picker (or, per [EXTRA_IMAGE_URI] below, reads an image
 * it was already handed) and shows the outcome on its own screen, with nothing else
 * competing for the user's attention.
 *
 * **T12a-3: shared images.** [EXTRA_IMAGE_URI], if present on the launching intent, is
 * read directly on first creation instead of opening the picker. [intentForSharedImage]
 * additionally marks the intent as shared mode: a host's `ACTION_SEND` handler forwards
 * an image here this way (see that function's KDoc for why the intent filter itself
 * stays out of this library). Shared mode changes two things, because no caller is
 * waiting for a result: the one-code outcome offers "Copy" instead of "Accept and go back"
 * (M1: "Copy" is offered in every mode whenever a code was read, and copies the decoded
 * content with every detail line, see [copyableResultText]); and if more than one
 * image was shared, the first outcome is prefixed with how many were shared and that
 * only the first was read. Everything else -- the picker fallback, "Choose another
 * image", rotation, the announce path -- behaves the same in both modes.
 *
 * **Outcomes**, shown as a heading, an outcome [TextView] and a vertical container of
 * action buttons ([actionsContainer]):
 * - none found, or the image could not be opened: the message stays on screen with a
 *   single "Choose another image" action.
 * - one code: the decode haptic pattern plays if the haptics channel is on, and the
 *   outcome offers "Accept and go back" (returning [ScanContract]'s result shape through
 *   [ScanContract.resultIntent]) and "Copy",
 *   alongside "Choose another image".
 * - several codes: the outcome announces the count, then offers one button per code
 *   (not a dialog, so the choice survives rotation) plus "Choose another image";
 *   choosing one leads to the one-code outcome above, including its haptic feedback.
 *
 * Unlike [ScanActivity]'s live reads, a still image is read once and there is no
 * repeated-read confirmation ([com.sensescan.scanner.usableReads] already discards
 * unread and duplicate results from the same image) -- the user's own "Accept and go back"
 * tap is the safeguard instead.
 *
 * **One voice at a time.** [ScanActivity] found that TalkBack and this app's own TTS
 * competing for the same announcement means the user hears neither reliably. Rather
 * than adding another special-cased announcement, this screen picks exactly one voice
 * per outcome: with touch exploration on (TalkBack or an equivalent screen reader),
 * [outcomeText] becomes a polite live region when an outcome is announced, so the
 * screen reader reads it in the user's own voice and settings without moving their
 * focus (see [announceOutcome]); with it off, [SpeechRenderer.speakText] speaks the
 * same text this screen shows.
 *
 * **Rotation.** The outcome kind, every read (value, format, its spoken/shown
 * description -- see [contentDescriptionFor] -- and its on-screen detail lines, see
 * [detailLinesFor]), which one was chosen, the shared-mode flags and the image being
 * read survive [onSaveInstanceState], so a rotation neither reopens the picker nor
 * re-announces the outcome. A rotation that lands mid-read reads the same image again,
 * because the in-flight result belonged to the destroyed instance and would otherwise
 * leave "Reading the image…" on screen.
 */
class ImageScanActivity : AppCompatActivity() {

    private lateinit var outcomeText: TextView

    /** The chosen image's small preview; see [renderThumbnail]. */
    private lateinit var thumbnailView: ImageView

    /** Decodes the thumbnail small and off the main thread. Internal for tests to inject a fake. */
    internal lateinit var thumbnailLoader: ImageThumbnailLoader

    /** The decoded thumbnail, in memory only. Null until an image has loaded, and again when it is dropped. */
    private var thumbnail: Bitmap? = null
    private var shownThumbnail: Bitmap? = null
    private lateinit var detailsHeading: TextView
    private lateinit var detailsToggle: DetailsToggle
    private lateinit var readDetailsButton: Button
    private lateinit var detailsReadingStore: DetailsReadingStore
    private lateinit var detailViews: ResultDetailViews
    private lateinit var lookupOffHint: TextView
    private lateinit var lookupOffSettingsButton: Button

    /** A product code was read with the lookup switch off and nothing saved; see [rebuildDetails]. */
    private var lookupOffHintShown = false
    private lateinit var actionsContainer: LinearLayout
    private lateinit var actionsStash: LinearLayout
    private lateinit var personalLabelButtonsView: LinearLayout
    private lateinit var personalLabelStatusView: TextView

    private lateinit var imageCodeReader: ImageCodeReader
    private lateinit var channelSettingsStore: ChannelSettingsStore
    private lateinit var speechSettingsStore: SpeechSettingsStore
    private lateinit var audioChannelSettingsStore: AudioChannelSettingsStore
    private lateinit var speechRenderer: SpeechRenderer
    private lateinit var hapticRenderer: HapticRenderer
    private lateinit var accessibilityManager: AccessibilityManager
    private lateinit var lookupSettingsStore: LookupSettingsStore

    /** The line and one-time warning for a volume too low to hear the guidance. */
    private lateinit var volumeNotice: VolumeNotice
    private var pendingVolumeText: String? = null

    /** Internal, not private, purely for parity with [ScanActivity.lookupClient];
     * this screen itself cannot be instantiated under Robolectric (ML Kit -- see
     * `WifiConnectLaunchTest`'s KDoc), so its wiring is covered through the shared
     * `com.sensescan.ui.lookup` pure helpers instead of a substituted fake client here. */
    internal lateinit var lookupClient: ProductLookupClient

    /** See [ScanActivity.pdfLinkFlow]. */
    internal lateinit var pdfLinkFlow: PdfLinkFlow

    /** See [ScanActivity.activeLookupToken]'s own KDoc; reset in [readImage] and [onDestroy]. */
    private var activeLookupToken: Int = NO_ACTIVE_LOOKUP

    /** G6: see [ScanActivity.heldAnnouncement]; cancelled with the read it belongs to. */
    private var heldAnnouncement: Runnable? = null

    /** True only while [selectRead] renders its outcome without announcing it yet. */
    private var outcomeAnnouncementHeld = false
    private val announceHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Save, change and delete of the user's own name for the chosen code; see [PersonalLabelController]. */
    private lateinit var personalLabels: PersonalLabelController

    private var outcome: Outcome = Outcome.READING

    /**
     * D6: where the code on screen came from when the person picked it themselves (gallery or file), so
     * "Choose another ..." reopens that same picker directly. Null for a shared item, the clipboard, or
     * before any pick: those keep the button that returns to the two choices.
     */
    private var chosenSource: PickedSource? = null

    /** D7: set by [intentForGallery] / [intentForFile]; null for the two-choices entry. Read from the intent, so rotation keeps it. */
    private var directSource: PickedSource? = null
    private var reads: List<ImageScanRead> = emptyList()
    private var chosenValue: String? = null
    private var chosenFormatName: BarcodeFormatName? = null

    /** The sentence [chosenValue] *is*, built once by [imageScanReadOf]; shown and spoken instead of the raw value. */
    private var chosenDescription: String? = null

    /** Every field [chosenValue]'s content carries, built once by [imageScanReadOf] and
     * shown on [detailViews] for the one-code outcome, in three parts (identity, lookup, rest); see
     * [resultDetailLinesFor]. */
    private var chosenDetails = ResultDetailLines()

    /** The patient leaflet of a medicine CIMA named, offered as a link; null until (and unless) one arrives. */
    private var chosenLeafletLink: ScannedContent.WebLink? = null

    /**
     * What [chosenValue] *is*, used only to decide T11's action buttons ([rebuildActions]).
     * Not itself persisted across rotation -- [ScannedContent] is not
     * [android.os.Parcelable] -- [restoreState] rebuilds it from [chosenValue] with the
     * same classifier a ZXing read uses; see that function's KDoc for what that loses.
     */
    private var chosenContent: ScannedContent? = null

    /**
     * 1.5.2: the app that opens [chosenContent]'s link, resolved once when the read was made
     * ([imageScanReadOf]) and reused by the sentence, details, button, confirmation and launch.
     * Only its name survives a rotation (see [restoredLinkApp]).
     */
    private var chosenLinkApp: LinkApp? = null

    /** True when launched through [intentForSharedImage]: no caller is waiting for a result. */
    private var sharedMode: Boolean = false

    /** How many images the host's share sheet handed over; only the first is ever read. */
    private var sharedImageCount: Int = 1

    /**
     * True only until the *first* shared outcome is shown: [sharedImageCount] describes
     * what the host originally shared, so a later "Choose another image" read (which
     * goes through the ordinary picker) must not repeat that prefix on its own outcome.
     */
    private var pendingSharedCountPrefix: Boolean = false

    /** The image or document currently or last being read, kept so a rotation mid-read can read it again. */
    private var readingUri: Uri? = null

    /** True while [readingUri] is a document (read through [documentFlow]) rather than an image. */
    private var readingDocument = false

    /**
     * D2: the sentence a document read settled on when the image-screen defaults do not fit:
     * the "no code in the document" message (with why nothing could be read) or a failure's
     * message. Null for an image; kept across rotation.
     */
    private var documentMessage: String? = null

    /** D2: "The first 50 pages were read." after a document read that stopped at a limit; appended to the outcome text. */
    private var documentNote: String? = null

    private lateinit var headingText: TextView

    /** D2: reads documents; see [DocumentScanFlow]. */
    internal lateinit var documentFlow: DocumentScanFlow

    /**
     * Armed only by [intentForClipboardImage] (and kept across rotation): the clipboard
     * is read on the first window focus after that, never in [onCreate], because Android
     * 10+ hands the clipboard only to the focused app.
     */
    private var clipboardGate = ClipboardReadGate(armed = false)

    /**
     * A document outcome has just closed the progress dialog: the outcome's focus waits for this
     * window to get input focus back. Asked for while the dialog's window is still going away, it
     * is overridden when that window disappears and TalkBack falls back to "Navigate up".
     */
    private var outcomeFocusWaitsForWindow = false

    /**
     * Uptime until which the outcome takes TalkBack's focus back. After a picker or the progress
     * dialog, TalkBack restores its own last focus 150-550 ms after the window returns (seen on a
     * Moto G9 Plus), even though the outcome already has it. 0 when nothing is guarded.
     */
    private var outcomeFocusGuardUntil = 0L

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> onImagePicked(uri) }

    /** D2: the system file picker, for a document or an image saved as a file (the gallery picker shows neither). */
    private val pickFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> onFilePicked(uri) }

    /**
     * See [ScanActivity.performWifiAddNetworkAction]'s KDoc for why "Connect"
     * needs this rather than plain `startActivity`. Reopened the same day: see
     * [handleWifiAddNetworkResult] for the second half.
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

    private var appliedLanguage: SenseScanLanguage = SenseScanLanguage.SYSTEM

    /** The [SenseScanTheme] choice [onCreate] applied to this instance; see [SenseScanTheme.isStale]. */
    private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedTheme = SenseScanTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_image_scan)
        guardOutcomeFocus()
        applySystemBarInsets()
        installUpToolbar(withActions = true)

        headingText = findViewById(R.id.imageScanHeading)
        ViewCompat.setAccessibilityHeading(headingText, true)
        directSource = intent.getStringExtra(EXTRA_DIRECT_SOURCE)
            ?.let { name -> runCatching { PickedSource.valueOf(name) }.getOrNull() }
        updateScreenTitle()
        outcomeText = findViewById(R.id.imageScanOutcomeText)
        thumbnailView = findViewById(R.id.imageScanThumbnail)
        thumbnailLoader = ImageThumbnailLoader.create(this)
        detailsHeading = findViewById(R.id.imageScanDetailsHeading)
        readDetailsButton = findViewById(R.id.readDetailsButton)
        readDetailsButton.setOnClickListener { readDetails() }
        readDetailsButton.setActionIcon(R.drawable.sensescan_ic_practice_22)
        detailsReadingStore = DetailsReadingStore(applicationContext)
        detailsToggle = DetailsToggle(detailsHeading, findViewById(R.id.imageScanDetailsRegion), findViewById(R.id.imageScanDetailsCard), DetailsExpandedStore(applicationContext)).also { it.bind() }
        detailViews = ResultDetailViews(
            identity = findViewById(R.id.imageScanIdentity),
            lookup = findViewById(R.id.imageScanLookup),
            rest = findViewById(R.id.imageScanMoreDetails),
        )
        lookupOffHint = findViewById(R.id.lookupOffHint)
        lookupOffSettingsButton = findViewById(R.id.lookupOffSettingsButton)
        lookupOffSettingsButton.setOnClickListener { startActivity(lookupSettingsIntent(this)) }
        actionsContainer = findViewById(R.id.imageScanActionsContainer)
        bindResultCard(findViewById(R.id.imageScanResultCard), outcomeText, actionsContainer)
        actionsStash = findViewById(R.id.imageScanActionsStash)
        personalLabelButtonsView = findViewById(R.id.personalLabelButtons)
        personalLabelStatusView = findViewById(R.id.personalLabelStatus)

        imageCodeReader = ImageCodeReader(applicationContext)
        channelSettingsStore = ChannelSettingsStore(applicationContext)
        speechSettingsStore = SpeechSettingsStore(applicationContext)
        audioChannelSettingsStore = AudioChannelSettingsStore(applicationContext)
        // resources.configuration.locales[0] is already SenseScan's chosen locale here,
        // not the host app's own: attachBaseContext (above) wraps this activity through
        // SenseScanLanguage.wrap before onCreate runs. SpeechRenderer needs it passed in
        // explicitly since its own appContext, unlike this activity, is never wrapped.
        speechRenderer = SpeechRenderer(applicationContext, SpeechLanguage.localeFor(this)) { status ->
            if (status == SpeechStatus.READY) {
                pendingVolumeText?.let { text ->
                    pendingVolumeText = null
                    speechRenderer.speakTextQueued(text)
                }
            }
        }
        hapticRenderer = HapticRenderer(applicationContext)
        accessibilityManager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        volumeNotice = VolumeNotice(
            line = findViewById(R.id.volumeNoticeLine),
            status = AndroidVolumeStatus(
                applicationContext,
                channel = { audioChannelSettingsStore.load() },
                talkBack = { accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled },
            ),
            vibrate = {
                if (channelSettingsStore.load().isEnabled(Channel.HAPTICS)) {
                    hapticRenderer.play(planHaptics(GuidanceState.DECODED, DECODED_PROXIMITY))
                }
            },
            speak = ::speakVolumeNotice,
        )
        volumeNotice.warned = savedInstanceState?.getBoolean(STATE_VOLUME_WARNED) ?: false
        lookupSettingsStore = LookupSettingsStore(applicationContext)
        personalLabels = PersonalLabelController(
            activity = this,
            store = PersonalLabelStore(personalLabelsFile(applicationContext)),
            buttons = personalLabelButtonsView,
            status = personalLabelStatusView,
            speak = ::announceTransient,
            onNameChanged = ::onPersonalLabelChanged,
            focusTarget = { outcomeText },
            onReadPackageText = { key ->
                val uri = readingUri
                if (uri != null) packageTextLauncher.launch(readPackageTextIntent(this, key, chosenDescription, uri))
            },
            // A document's page image is not kept, so only an image can be read again.
            canReadPackageText = { readingUri != null && !readingDocument },
        )
        val gs1Proxy = Gs1ProxySettings.fromBuildConfig()
        val lookupTransport = HttpUrlConnectionTransport(productLookupUserAgent(applicationContext), gs1Proxy.host)
        lookupClient = ProductLookupClient(
            transport = lookupTransport,
            isOnline = { isDeviceOnline(applicationContext) },
            gs1 = gs1Source(lookupTransport, Gs1Credentials.fromBuildConfig(), gs1Proxy),
        )
        pdfLinkFlow = PdfLinkFlow(activity = this, openInBrowser = ::openLinkInBrowser)
        documentFlow = DocumentScanFlow(
            activity = this,
            engine = documentScanEngineFactory(applicationContext, imageCodeReader.blockingScanner()),
            onFinished = ::onDocumentFinished,
            onCancelled = ::onDocumentCancelled,
        )

        if (savedInstanceState == null) {
            val sharedUri = IntentCompat.getParcelableExtra(intent, EXTRA_IMAGE_URI, Uri::class.java)
            if (sharedUri != null) {
                sharedMode = intent.getBooleanExtra(EXTRA_SHARED_MODE, false)
                sharedImageCount = intent.getIntExtra(EXTRA_SHARED_IMAGE_COUNT, 1)
                pendingSharedCountPrefix = sharedMode && sharedImageCount > 1
                readSharedItem(sharedUri)
            } else if (intent.getBooleanExtra(EXTRA_CLIPBOARD_MODE, false)) {
                // Nothing is read here: onWindowFocusChanged does it once focus arrives.
                clipboardGate = ClipboardReadGate(armed = true)
                render(announce = false)
            } else {
                // D2: nothing is opened yet; the person picks how (gallery or file) from two buttons.
                outcome = Outcome.CHOOSING
                chosenSource = directSource
                render(announce = false)
                // D7: a direct entry has no choices to show; its picker opens at once.
                when (directSource) {
                    PickedSource.GALLERY -> launchGalleryPicker()
                    PickedSource.FILE -> pickFile.launch(FILE_PICKER_MIME_TYPES)
                    // Two choices: the heading comes first. A direct entry's picker is up front and
                    // the outcome (or the progress dialog) that follows takes the focus.
                    null -> focusHeading()
                }
            }
        } else {
            restoreState(savedInstanceState)
            val interruptedRead = readingUri
            if (outcome == Outcome.READING && interruptedRead != null) {
                // Rotated while an image or document was being read: that read belonged to the
                // destroyed instance and its result will never arrive here, so read it again
                // (a document shows its progress dialog again) rather than leave "Reading…" on
                // screen for good.
                if (readingDocument) readDocument(interruptedRead, documentFlow.sourceFor(interruptedRead)) else readImage(interruptedRead)
            } else {
                // SetResult does not survive this recreation on its own -- only the
                // instance that eventually calls finish() decides what is returned, so a
                // rotation while a chosen result is on screen must reapply it here.
                markOutcomeResult()
                render(announce = false)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_VOLUME_WARNED, volumeNotice.warned)
        outState.putBoolean(STATE_CLIPBOARD_ARMED, clipboardGate.isArmed)
        outState.putBoolean(STATE_READING_DOCUMENT, readingDocument)
        outState.putString(STATE_DOCUMENT_MESSAGE, documentMessage)
        outState.putString(STATE_DOCUMENT_NOTE, documentNote)
        outState.putStringArrayList(STATE_READ_FOUND_TEXTS, ArrayList(reads.map { it.foundText.orEmpty() }))
        outState.putStringArrayList(STATE_READ_LIST_LABELS, ArrayList(reads.map { it.listLabel.orEmpty() }))
        outState.putStringArrayList(STATE_READ_LINK_APPS, ArrayList(reads.map { it.linkApp?.name.orEmpty() }))
        outState.putStringArrayList(STATE_READ_LINK_APP_PACKAGES, ArrayList(reads.map { it.linkApp?.packageName.orEmpty() }))
        outState.putParcelable(STATE_READING_URI, readingUri)
        outState.putString(STATE_OUTCOME, outcome.name)
        outState.putString(STATE_CHOSEN_SOURCE, chosenSource?.name)
        outState.putString(STATE_CHOSEN_VALUE, chosenValue)
        outState.putString(STATE_CHOSEN_FORMAT_NAME, chosenFormatName?.name)
        outState.putString(STATE_CHOSEN_DESCRIPTION, chosenDescription)
        outState.putString(STATE_CHOSEN_LINK_APP, chosenLinkApp?.name)
        outState.putString(STATE_CHOSEN_LINK_APP_PACKAGE, chosenLinkApp?.packageName)
        outState.putStringArrayList(STATE_CHOSEN_DETAIL_LINES, ArrayList(chosenDetails.all))
        outState.putInt(STATE_LOOKUP_LINE_COUNT, chosenDetails.lookup.size)
        outState.putInt(STATE_IDENTITY_LINE_COUNT, chosenDetails.identity.size)
        outState.putBoolean(STATE_LABEL_OFFERED, personalLabels.saveOffered)
        outState.putString(STATE_LABEL_STATUS, personalLabels.statusText)
        outState.putBundle(STATE_LABEL_DIALOG, personalLabels.dialogState())
        outState.putStringArrayList(STATE_READ_VALUES, ArrayList(reads.map { it.value }))
        outState.putStringArrayList(STATE_READ_FORMAT_NAMES, ArrayList(reads.map { it.formatName.name }))
        outState.putStringArrayList(STATE_READ_DESCRIPTIONS, ArrayList(reads.map { it.description }))
        // Each read's detail lines are a variable-length list, so they cannot sit in a
        // parallel array the way value/formatName/description do: every read's lines are
        // concatenated into one flat list, alongside how many belong to each read, and
        // restoreState below regroups them by that count.
        outState.putStringArrayList(STATE_READ_DETAIL_LINES, ArrayList(reads.flatMap { it.detailLines }))
        outState.putIntArray(STATE_READ_DETAIL_LINE_COUNTS, reads.map { it.detailLines.size }.toIntArray())
        outState.putBoolean(STATE_SHARED_MODE, sharedMode)
        outState.putInt(STATE_SHARED_IMAGE_COUNT, sharedImageCount)
        outState.putBoolean(STATE_PENDING_SHARED_COUNT_PREFIX, pendingSharedCountPrefix)
    }

    private fun restoreState(savedInstanceState: Bundle) {
        clipboardGate = ClipboardReadGate(armed = savedInstanceState.getBoolean(STATE_CLIPBOARD_ARMED, false))
        readingDocument = savedInstanceState.getBoolean(STATE_READING_DOCUMENT, false)
        documentMessage = savedInstanceState.getString(STATE_DOCUMENT_MESSAGE)
        documentNote = savedInstanceState.getString(STATE_DOCUMENT_NOTE)
        readingUri = BundleCompat.getParcelable(savedInstanceState, STATE_READING_URI, Uri::class.java)
        chosenSource = savedInstanceState.getString(STATE_CHOSEN_SOURCE)
            ?.let { name -> runCatching { PickedSource.valueOf(name) }.getOrNull() }
        outcome = savedInstanceState.getString(STATE_OUTCOME)
            ?.let { name -> runCatching { Outcome.valueOf(name) }.getOrNull() }
            ?: Outcome.READING
        chosenValue = savedInstanceState.getString(STATE_CHOSEN_VALUE)
        chosenFormatName = savedInstanceState.getString(STATE_CHOSEN_FORMAT_NAME)
            ?.let { name -> runCatching { BarcodeFormatName.valueOf(name) }.getOrNull() }
        chosenDescription = savedInstanceState.getString(STATE_CHOSEN_DESCRIPTION)
        // Rebuilt from the raw value, not persisted itself -- see this field's own KDoc.
        chosenContent = chosenValue?.let { value -> scannedContentForRestored(value, chosenFormatName) }
        chosenLinkApp = restoredLinkApp(
            chosenContent,
            savedInstanceState.getString(STATE_CHOSEN_LINK_APP),
            savedInstanceState.getString(STATE_CHOSEN_LINK_APP_PACKAGE),
        )
        // After the content: how many saved lines identify the code depends on its kind.
        chosenDetails = ResultDetailLines.restore(
            savedInstanceState.getStringArrayList(STATE_CHOSEN_DETAIL_LINES).orEmpty(),
            identityCount = savedInstanceState.getInt(STATE_IDENTITY_LINE_COUNT, chosenContent?.let(::identityLineCountFor) ?: 0),
            lookupCount = savedInstanceState.getInt(STATE_LOOKUP_LINE_COUNT),
        )
        if (outcome == Outcome.ONE) {
            personalLabels.restore(
                chosenContent,
                savedInstanceState.getBoolean(STATE_LABEL_OFFERED),
                savedInstanceState.getString(STATE_LABEL_STATUS),
                savedInstanceState.getBundle(STATE_LABEL_DIALOG),
            )
        }
        val values = savedInstanceState.getStringArrayList(STATE_READ_VALUES).orEmpty()
        val formatNames = savedInstanceState.getStringArrayList(STATE_READ_FORMAT_NAMES).orEmpty()
        val descriptions = savedInstanceState.getStringArrayList(STATE_READ_DESCRIPTIONS).orEmpty()
        val detailLinesFlat = savedInstanceState.getStringArrayList(STATE_READ_DETAIL_LINES).orEmpty()
        val detailLineCounts = savedInstanceState.getIntArray(STATE_READ_DETAIL_LINE_COUNTS) ?: IntArray(0)
        val foundTexts = savedInstanceState.getStringArrayList(STATE_READ_FOUND_TEXTS).orEmpty()
        val listLabels = savedInstanceState.getStringArrayList(STATE_READ_LIST_LABELS).orEmpty()
        val linkApps = savedInstanceState.getStringArrayList(STATE_READ_LINK_APPS).orEmpty()
        val linkAppPackages = savedInstanceState.getStringArrayList(STATE_READ_LINK_APP_PACKAGES).orEmpty()
        var detailLineOffset = 0
        reads = values.indices.map { index ->
            val formatName = formatNames.getOrNull(index)
                ?.let { name -> runCatching { BarcodeFormatName.valueOf(name) }.getOrNull() }
                ?: BarcodeFormatName.UNKNOWN
            // Falls back to "<value>, <format>" only if this rotated in from a version of
            // this screen that predates the description; a fresh read always sets it.
            val description = descriptions.getOrNull(index)
                ?: resources.wordingText(
                    ResultKeys.withFormat,
                    values[index],
                    midSentence(formatNameFor(resources, formatName)),
                )
            // Guards against a corrupted or mismatched count array (defensive only; a
            // genuine rotation always saved exactly one count per read) by clamping
            // instead of ever throwing on attacker-adjacent bundle contents.
            val from = detailLineOffset.coerceIn(0, detailLinesFlat.size)
            val to = (from + detailLineCounts.getOrElse(index) { 0 }).coerceIn(from, detailLinesFlat.size)
            val detailLines = detailLinesFlat.subList(from, to)
            detailLineOffset = to
            // Rebuilt from the raw value, same reason and same caveat as chosenContent above.
            val content = scannedContentForRestored(values[index], formatName)
            ImageScanRead(
                values[index],
                formatName,
                description,
                detailLines,
                content,
                linkApp = restoredLinkApp(
                    content,
                    linkApps.getOrNull(index)?.ifEmpty { null },
                    linkAppPackages.getOrNull(index)?.ifEmpty { null },
                ),
                foundText = foundTexts.getOrNull(index)?.ifEmpty { null },
                listLabel = listLabels.getOrNull(index)?.ifEmpty { null },
            )
        }
        sharedMode = savedInstanceState.getBoolean(STATE_SHARED_MODE, false)
        sharedImageCount = savedInstanceState.getInt(STATE_SHARED_IMAGE_COUNT, 1)
        pendingSharedCountPrefix = savedInstanceState.getBoolean(STATE_PENDING_SHARED_COUNT_PREFIX, false)
    }

    /** The toolbar's up arrow: the same exit as the system back, with the same result. */
    override fun onSupportNavigateUp(): Boolean = navigateUpLikeBack()

    /**
     * Says the low-volume warning: TalkBack announces it; otherwise the app voice queues it, or
     * holds it until the engine is ready.
     */
    private fun speakVolumeNotice(text: String) {
        if (accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled) {
            // Posted: at the first resume the window is not attached yet.
            volumeNotice.line.postDelayed(
                { if (!isFinishing && !isDestroyed) volumeNotice.line.announceForAccessibility(text) },
                VOLUME_ANNOUNCE_DELAY_MILLIS,
            )
        } else if (speechRenderer.isReady) {
            speechRenderer.apply(speechSettingsStore.load())
            speechRenderer.speakTextQueued(text)
        } else {
            pendingVolumeText = text
        }
    }

    /**
     * M2: coming back to a code read with lookup off (the hint is showing), with lookup now
     * turned on in Settings, drops the hint and looks the product up like a fresh read.
     * Still off: nothing changes and nothing is said.
     */
    override fun onResume() {
        super.onResume()
        speechRenderer.setChannel(audioChannelSettingsStore.load())
        // The Settings icon opens from here, so the language or theme may have changed while this
        // screen sat below it; its resources were built for the old one. The speech settings need
        // nothing: every spoken text reloads them first.
        if (SenseScanLanguage.isStale(appliedLanguage, this) || SenseScanTheme.isStale(appliedTheme, this)) {
            recreate()
            return
        }
        detailsToggle.refresh()
        volumeNotice.check()
        val content = chosenContent
        if (lookupOffHintShown && outcome == Outcome.ONE && content != null && lookupSettingsStore.isEnabled()) {
            maybeStartProductLookup(content)
            rebuildDetails()
        }
    }

    /** Leaving the screen must not leave the phone buzzing or talking. */
    override fun onPause() {
        volumeNotice.stopWatching()
        speechRenderer.stop()
        hapticRenderer.stop()
        super.onPause()
    }

    override fun onDestroy() {
        // The document read is not retained across a rotation (the new instance reads it again),
        // so its worker and progress dialog always go with this instance. First, so nothing waits
        // on the reader that closes next.
        documentFlow.destroy()
        // The thumbnail lives in memory only and goes with the screen.
        thumbnailLoader.close()
        dropThumbnail()
        imageCodeReader.close()
        speechRenderer.shutdown()
        // A lookup still in flight must never touch a view after this activity is gone.
        activeLookupToken = NO_ACTIVE_LOOKUP
        cancelHeldAnnouncement()
        lookupClient.shutdown()
        personalLabels.dismiss()
        pdfLinkFlow.destroy()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) outcomeFocusGuardUntil = 0L
        if (clipboardGate.shouldReadOnFocus(hasFocus)) readFromClipboard()
        // While an image is still being read there is nothing to focus yet: announceOutcome does it
        // when the result arrives, now with the window back.
        if (hasFocus && outcomeFocusWaitsForWindow && outcome != Outcome.READING) {
            outcomeFocusWaitsForWindow = false
            focusOutcome(guard = true)
        }
    }

    /**
     * Reads the first image on the clipboard like a picked one, or says there is none.
     * Only ever reached with window focus: from the gate above, or from the "Paste from
     * clipboard" button the user has just tapped. Nothing here logs the clip or its Uris.
     */
    private fun readFromClipboard() {
        val clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = runCatching { clipboardManager.primaryClip }.getOrNull()
        val uri = clipboardImageUriOf(clip) { candidate -> runCatching { contentResolver.getType(candidate) }.getOrNull() }
        if (uri == null) {
            // An earlier outcome (or result) stays as it was; only the message is announced.
            val next = outcomeAfterEmptyPaste(outcome)
            if (next != null) setOutcome(next) else announceTransient(resources.wordingText(ImageOutcomeKeys.noClipboardImage))
        } else {
            pendingSharedCountPrefix = false
            // The code now comes from the clipboard, not from the gallery or file picked before; a direct
            // entry keeps its own picker, as before.
            chosenSource = directSource
            readImage(uri)
        }
    }

    /** [uri] is null when the user backed out of the picker without choosing anything. */
    internal fun onImagePicked(uri: Uri?) {
        // D2: a picker is only ever opened from the two choices, and backing out of it leaves
        // the screen exactly there; it never closes the screen (the toolbar's arrow does).
        if (uri == null) {
            returnToChoicesAfterDirectPicker()
            return
        }
        chosenSource = PickedSource.GALLERY
        // A manually picked image is never the "shared count" outcome, even if the
        // screen started in shared mode: only the original shared image(s) counted.
        pendingSharedCountPrefix = false
        readImage(uri, afterPicker = true)
    }

    /**
     * D2: [uri] is null when the user backed out of the file picker (the choices stay as they
     * were). An image saved as a file follows the image path; a supported document goes to
     * [documentFlow]; anything else says it cannot be read.
     */
    internal fun onFilePicked(uri: Uri?) {
        if (uri == null) {
            returnToChoicesAfterDirectPicker()
            return
        }
        chosenSource = PickedSource.FILE
        pendingSharedCountPrefix = false
        val source = documentFlow.sourceFor(uri)
        when (classifyPickedFile(source.mimeType, source.name)) {
            PickedFile.IMAGE -> readImage(uri, afterPicker = true)
            PickedFile.DOCUMENT -> readDocument(uri, source)
            PickedFile.UNSUPPORTED -> {
                beginRead(uri, document = false)
                outcomeFocusWaitsForWindow = true
                documentMessage = documentFailureMessage(resources, DocumentFailure.Unsupported)
                setOutcome(Outcome.FAILURE)
            }
        }
    }

    /**
     * D6: a picker reopened straight from a result ("Choose another image/file") that the person backed out
     * of lands on the two choices; from the two choices themselves, backing out changes nothing.
     */
    private fun returnToChoicesAfterDirectPicker() {
        if (directSource != null) {
            // D7: no choices exist. Backing out of the first picker is a cancellation; from a
            // result (or a cancelled read) the screen simply stays as it was.
            if (outcome == Outcome.CHOOSING) {
                setResult(RESULT_CANCELED)
                finish()
            }
            return
        }
        if (outcome != Outcome.CHOOSING && outcome != Outcome.CANCELLED && outcome != Outcome.READING) showChoices()
    }

    /** D3: a shared item is a document when its type or name says so; anything else follows the image path as before. */
    private fun readSharedItem(uri: Uri) {
        val source = documentFlow.sourceFor(uri)
        if (classifyPickedFile(source.mimeType, source.name) == PickedFile.DOCUMENT) readDocument(uri, source) else readImage(uri)
    }

    private fun readDocument(uri: Uri, source: DocumentSource) {
        beginRead(uri, document = true)
        render(announce = false)
        documentFlow.start(source)
    }

    /** The document read finished with codes, none, or a failure ([DocumentScanOutcome.Cancelled] never arrives here). */
    private fun onDocumentFinished(result: DocumentScanOutcome) {
        outcomeFocusWaitsForWindow = true
        when (result) {
            is DocumentScanOutcome.Failed -> {
                documentMessage = documentFailureMessage(resources, result.failure)
                setOutcome(Outcome.FAILURE)
            }
            is DocumentScanOutcome.Done -> {
                documentNote = listOfNotNull(
                    documentLimitNote(resources, result.limit, result.itemsScanned + result.skippedImages),
                    documentSkippedNote(resources, result.skippedImages, result.kind, withLimit = result.limit != null),
                ).joinToString(" ").ifEmpty { null }
                when (result.codes.size) {
                    0 -> {
                        documentMessage = documentNoCodeMessage(resources, result.itemsScanned, result.hasFormFields)
                        setOutcome(Outcome.NONE)
                    }
                    1 -> selectRead(imageScanReadOf(result.codes[0]))
                    else -> {
                        reads = result.codes.map { imageScanReadOf(it) }
                        setOutcome(Outcome.SEVERAL)
                    }
                }
            }
            DocumentScanOutcome.Cancelled -> onDocumentCancelled()
        }
    }

    /** Cancel on the progress dialog: back to the two choices, with "Reading cancelled." visible and said. */
    private fun onDocumentCancelled() {
        outcomeFocusWaitsForWindow = true
        setOutcome(Outcome.CANCELLED)
    }

    /** Back to the two choices ("Choose another image or file"): the previous result is dropped, focus goes to the heading. */
    private fun showChoices() {
        chosenSource = null
        beginRead(null, document = false)
        outcome = Outcome.CHOOSING
        render(announce = false)
        focusHeading()
    }

    /** What every new read, image or document, resets before it starts. */
    private fun beginRead(uri: Uri?, document: Boolean) {
        outcomeFocusWaitsForWindow = false
        readingUri = uri
        readingDocument = document
        documentMessage = null
        documentNote = null
        outcome = Outcome.READING
        // The previous image's thumbnail never stays while a new read starts.
        thumbnailLoader.cancel()
        dropThumbnail()
        // A new read starting must not leave a previous read's "not used" result
        // (or "Accept and go back" confirmation) attached to whatever this new read decides.
        setResult(RESULT_CANCELED)
        // A product lookup still in flight for whatever was on screen before must never land here.
        activeLookupToken = NO_ACTIVE_LOOKUP
        cancelHeldAnnouncement()
        personalLabels.startCode(null)
    }

    /**
     * [afterPicker]: the gallery or file picker is still closing, and TalkBack places its own
     * focus when this screen's window comes back. The outcome's focus waits for that window
     * (onWindowFocusChanged), as after a document's progress dialog, or TalkBack moves it anywhere.
     */
    private fun readImage(uri: Uri, afterPicker: Boolean = false) {
        beginRead(uri, document = false)
        outcomeFocusWaitsForWindow = afterPicker
        render(announce = false)
        thumbnailLoader.load(uri, thumbnailMaxSidePx()) { bitmap ->
            thumbnail = bitmap
            renderThumbnail()
        }
        imageCodeReader.read(
            uri = uri,
            onResult = { decoded -> handleReads(decoded) },
            onError = { handleFailure() },
        )
    }

    private fun handleFailure() {
        setOutcome(Outcome.FAILURE)
    }

    private fun handleReads(decoded: List<DecodedBarcode>) {
        when {
            decoded.isEmpty() -> setOutcome(Outcome.NONE)
            decoded.size == 1 -> selectRead(imageScanReadOf(decoded[0]))
            else -> {
                reads = decoded.map { imageScanReadOf(it) }
                setOutcome(Outcome.SEVERAL)
            }
        }
    }

    /**
     * Test seam: settles on one decoded code exactly as a real single-code read does
     * once ML Kit has decoded it, so a JVM test can drive the product lookup wiring
     * without a real image or ML Kit decode.
     */
    internal fun simulateReadingForTest(uri: Uri?, document: Boolean) {
        readingUri = uri
        readingDocument = document
    }

    /** Test seam: an image was read and held no code. */
    internal fun simulateNoCodeForTest() = setOutcome(Outcome.NONE)

    /** Test seam: the image could not be opened. */
    internal fun simulateFailureForTest() = handleFailure()

    /** Test seam: back to the two choices. */
    internal fun simulateChoicesForTest() = showChoices()

    /** Test seam: a document read has started (without its engine). */
    internal fun simulateDocumentReadingForTest(uri: Uri) {
        beginRead(uri, document = true)
        render(announce = false)
    }

    internal fun simulateDecodedForTest(content: ScannedContent, rawValue: String, formatName: BarcodeFormatName) {
        selectRead(imageScanReadOf(content, rawValue, formatName))
    }

    private fun imageScanReadOf(decoded: DecodedBarcode): ImageScanRead =
        imageScanReadOf(decoded.content, decoded.rawValue, barcodeFormatNameFor(decoded.format))

    /** The read of [content], asking Android once which app opens its link; the sentence and details are built from that answer. */
    private fun imageScanReadOf(content: ScannedContent, rawValue: String, formatName: BarcodeFormatName): ImageScanRead {
        val linkApp = ContentActions.resolveLinkApp(packageManager, content)
        val description = contentDescriptionFor(resources, content, formatName, opensIn = linkApp?.name)
        val detailLines = detailLinesFor(resources, content, formatName, linkApp?.name)
        return ImageScanRead(rawValue, formatName, description, detailLines, content, linkApp)
    }

    /**
     * A code found in a document: the same read as an image's, plus where it was. The place is
     * a detail line of the one-code result (see [selectRead]) and the start of its button in
     * the several-codes list, never part of [ImageScanRead.description], which "Accept and go back"
     * hands back to the caller.
     */
    private fun imageScanReadOf(located: LocatedCode): ImageScanRead {
        val read = imageScanReadOf(located.code)
        return read.copy(
            foundText = documentFoundText(resources, located.location),
            listLabel = documentEntryLabel(resources, located.location, read.description),
        )
    }

    /**
     * Settles on [read] as the confirmed one-code outcome, whether it was the only code
     * found or one the user picked from [Outcome.SEVERAL]'s list -- both paths feel the
     * same, matching T12a's own finding that a still-image read needs the same "Scanned"
     * feedback a live read gets from the state machine.
     */
    private fun selectRead(read: ImageScanRead) {
        // The previous code's hint must not flash while this one renders; maybeStartProductLookup decides afresh.
        lookupOffHintShown = false
        chosenValue = read.value
        chosenFormatName = read.formatName
        chosenDescription = read.description
        // A code found in a document says where, as the last identity line: format and code stay together first.
        val identityCount = identityLineCountFor(read.content)
        val foundText = read.foundText
        chosenDetails = if (foundText == null) {
            ResultDetailLines.split(read.detailLines, identityCount)
        } else {
            val at = identityCount.coerceAtMost(read.detailLines.size)
            ResultDetailLines.split(read.detailLines.take(at) + foundText + read.detailLines.drop(at), at + 1)
        }
        chosenContent = read.content
        chosenLinkApp = read.linkApp
        personalLabels.startCode(read.content)
        reads = emptyList()
        if (channelSettingsStore.load().isEnabled(Channel.HAPTICS)) {
            hapticRenderer.play(planHaptics(GuidanceState.DECODED, DECODED_PROXIMITY))
        }
        cancelHeldAnnouncement()
        // The text is on screen at once; its announcement is held below while a lookup answer is expected.
        outcomeAnnouncementHeld = true
        try {
            setOutcome(Outcome.ONE)
        } finally {
            outcomeAnnouncementHeld = false
        }
        // Product lookup: started right here; its request never delays the announcement by more
        // than LOOKUP_ANNOUNCE_WAIT_MILLIS -- see maybeStartProductLookup's own KDoc.
        if (maybeStartProductLookup(read.content)) holdAnnouncement() else announceChosen()
    }

    /** The outcome sentence (speech, or the focus move that makes TalkBack read it), then the details if the setting asks. */
    private fun announceChosen() {
        announceOutcome(outcomeTextFor())
        // The Settings switch: the details follow the result sentence.
        if (detailsReadingStore.isEnabled()) readDetails(automatic = true)
    }

    /** G6: [announceChosen] after [LOOKUP_ANNOUNCE_WAIT_MILLIS], unless a lookup answer settles it first. */
    private fun holdAnnouncement() {
        val release = Runnable {
            heldAnnouncement = null
            announceChosen()
        }
        heldAnnouncement = release
        announceHandler.postDelayed(release, LOOKUP_ANNOUNCE_WAIT_MILLIS)
    }

    /** Drops a held announcement without saying it: the read it belonged to is gone. */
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
            val talkBackReadsResult = accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled
            // TalkBack reads the text that now carries the product from the focus; the app voice
            // says the product sentence only when TalkBack is off.
            handleLookupResult(result, announceResult = !talkBackReadsResult)
            if (talkBackReadsResult) announceOutcome(outcomeTextFor())
            if (detailsReadingStore.isEnabled()) readDetails(automatic = true)
        }
    }

    /**
     * Starts a product lookup for [content] when [content] is a kind this feature looks
     * up ([CachingProductLookup.lookupFor]), answered from the on-device cache even with the
     * switch off (see [CachingProductLookup]) -- same rule as
     * [ScanActivity.maybeStartProductLookup]. Always resets [activeLookupToken] first,
     * for the same reason as there.
     *
     * **P4 review finding (S): this screen's own stale-drop paths ("Choose another
     * image", destroy) are not covered by an activity-level test the way
     * `ScanActivityProductLookupTest` now covers `ScanActivity`'s.** This screen cannot
     * be instantiated under Robolectric at all (ML Kit -- see `WifiConnectLaunchTest`'s
     * KDoc, and `ScanActivityProductLookupTest`'s own class KDoc), so there is no seam
     * to drive a real decode-then-late-result sequence through it in a JVM test. Rather
     * than force an extraction whose only reason to exist would be to dodge that
     * limitation, the decision here is to document the guard instead: the callback
     * below (`token != activeLookupToken || outcome != Outcome.ONE`) is structurally
     * the same token-freshness check `ScanActivity`'s does, plus one extra condition
     * specific to this screen (a result must still belong to the *chosen* single-code
     * outcome, not a since-changed [Outcome.SEVERAL] list or a fresh read). Every path
     * that can make a previous lookup stale resets [activeLookupToken] to
     * [NO_ACTIVE_LOOKUP] the same way [ScanActivity] does: [readImage] (covers both
     * "Choose another image" and a rotation that re-reads mid-flight) and [onDestroy].
     * [NO_ACTIVE_LOOKUP] is never a token [ProductLookupClient.lookup] actually returns
     * (it starts at 1), so a result delivered after either reset is always dropped
     * before it can reach [handleLookupResult], which is the only place that touches a
     * view.
     */
    private fun maybeStartProductLookup(content: ScannedContent): Boolean {
        activeLookupToken = NO_ACTIVE_LOOKUP
        lookupOffHintShown = false
        chosenLeafletLink = null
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
                lookupOffHintShown = true
                rebuildDetails()
                personalLabels.offerSave()
            },
        ) { token, result ->
            if (token != activeLookupToken || outcome != Outcome.ONE) return@lookupFor
            onLookupAnswer(result)
        } ?: run {
            // Never looked up (a medicine outside CIMA's reach): nothing will name it, so offer a name.
            personalLabels.offerSave()
            return false
        }
        // True when an answer (a request's, the cache's or the user's own label) is on its way.
        return !nothingToShow
    }

    /**
     * The user saved, changed or deleted the name of the chosen code. A name replaces the
     * lookup's lines and link with its own; a delete (null) runs the lookup again so the
     * result goes back to what the databases say. [PersonalLabelController] already showed and
     * said the confirmation.
     */
    private fun onPersonalLabelChanged(name: String?) {
        val content = chosenContent ?: return
        // Naming the code settles a held announcement: it is said now, then the confirmation follows.
        releaseHeldAnnouncement()
        replaceLookupLines(emptyList())
        showProductName(null)
        if (name == null) {
            maybeStartProductLookup(content)
            rebuildActions()
            rebuildDetails()
            return
        }
        activeLookupToken = NO_ACTIVE_LOOKUP
        lookupOffHintShown = false
        handleLookupResult(ProductLookupResult.PersonalLabel(name), announceResult = false)
    }

    /**
     * Puts the product's [name] in the top sentence in place of the generic product word or the
     * digits (null puts the generic sentence back). Silent: the lookup sentence is already
     * announced and the view has no live region. The same sentence is what "Accept and go back" and
     * Copy return.
     */
    private fun showProductName(name: String?) {
        val content = chosenContent ?: return
        chosenDescription = contentDescriptionFor(resources, content, chosenFormatName, name, chosenLinkApp?.name)
        outcomeText.text = outcomeTextFor()
    }

    /** Puts [lines] in place of the previous lookup lines in [chosenDetails]. */
    private fun replaceLookupLines(lines: List<String>) {
        chosenDetails = chosenDetails.withLookup(lines)
    }

    /**
     * Puts [result]'s detail lines in the lookup part of [chosenDetails] and
     * announces its sentence through [announceTransient] -- this screen's existing
     * one-voice-at-a-time channel for a message that is not the outcome text itself.
     */
    private fun handleLookupResult(result: ProductLookupResult, announceResult: Boolean = true) {
        replaceLookupLines(productLookupDetailLines(resources, result))
        showProductName(productNameFor(resources, result))
        // A CIMA answer with a patient leaflet adds it as a link under the other actions.
        chosenLeafletLink = (result as? ProductLookupResult.MedicineFound)?.let(::medicineLeafletLink)
        // The label buttons follow the result, in their own container after the lookup lines.
        personalLabels.onLookupResult(result)
        if (chosenLeafletLink != null || result is ProductLookupResult.PersonalLabel) rebuildActions()
        rebuildDetails()
        // After a save the confirmation is the one thing said; the label itself is on screen.
        if (announceResult) announceTransient(productLookupSpokenTextFor(resources, result))
    }

    private fun setOutcome(kind: Outcome) {
        val announce = !outcomeAnnouncementHeld
        outcome = kind
        // Outcome.ONE is the only outcome with a chosen value on screen; leaving by
        // the system back button from here now tells the caller a code was read, without
        // ever handing over its value -- see ScanContract.EXTRA_READ_NOT_USED's KDoc for
        // why. "Accept and go back" overwrites this with RESULT_OK; a later readImage() call
        // (from "Choose another image", for instance) resets it.
        markOutcomeResult()
        render(announce = announce)
    }

    /**
     * The result matching [outcome] if the user backs out now: read-but-unused for
     * [Outcome.ONE], and a structured error for the two failures the caller can act on
     * ([Outcome.FAILURE] is an unreadable image, [Outcome.NONE] an image with no code).
     * Every other outcome leaves the plain cancellation [readImage] set.
     */
    private fun markOutcomeResult() {
        val extras = imageScanBackOutIntentFor(resources, outcome) ?: return
        setResult(RESULT_CANCELED, extras)
    }

    /**
     * D7: the title says what the screen is reading from. Clipboard mode has its own. The two choices
     * (and a cancelled document read, which returns to them) are "image or file"; once the source is
     * known it is "image" (gallery pick, or a shared image) or "file" (file pick, or a shared
     * document). A direct entry knows its source from the start and has no choices to go back to.
     * The heading and the window title always read the same words; only the text changes, so
     * accessibility focus is not moved by it.
     */
    private fun updateScreenTitle() {
        val onChoices = directSource == null && (outcome == Outcome.CHOOSING || outcome == Outcome.CANCELLED)
        val res = when {
            intent.getBooleanExtra(EXTRA_CLIPBOARD_MODE, false) -> R.string.sensescan_read_from_clipboard_button
            onChoices -> R.string.sensescan_image_scan_or_file_title
            chosenSource == PickedSource.GALLERY -> R.string.sensescan_image_scan_title
            chosenSource == PickedSource.FILE -> R.string.sensescan_image_scan_file_title
            readingUri != null && readingDocument -> R.string.sensescan_image_scan_file_title
            readingUri != null -> R.string.sensescan_image_scan_title
            else -> R.string.sensescan_image_scan_or_file_title
        }
        val screenTitle = getString(res)
        if (headingText.text.toString() != screenTitle) headingText.text = screenTitle
        if (title.toString() != screenTitle) title = screenTitle
    }

    /**
     * The thumbnail shows only for an image that was (or is being) read and has loaded: not
     * for a document, an error, the choices, a cancelled read or "no image on the clipboard". When
     * it does not show, its bitmap is released rather than kept hidden.
     */
    private fun renderThumbnail() {
        val showable = !readingDocument && (outcome == Outcome.READING || outcome == Outcome.NONE || outcome == Outcome.ONE || outcome == Outcome.SEVERAL)
        val bitmap = thumbnail
        if (bitmap == null || !showable) {
            if (!showable) dropThumbnail()
            return
        }
        if (shownThumbnail !== bitmap) {
            thumbnailView.setImageBitmap(bitmap)
            shownThumbnail = bitmap
        }
        thumbnailView.visibility = View.VISIBLE
    }

    /** Hides the thumbnail and lets go of its bitmap. */
    private fun dropThumbnail() {
        thumbnail = null
        shownThumbnail = null
        thumbnailView.setImageDrawable(null)
        thumbnailView.visibility = View.GONE
    }

    /** The larger side, in pixels, the thumbnail needs: the screen width covers a full-width, 160dp-tall box at any aspect ratio. */
    private fun thumbnailMaxSidePx(): Int {
        val metrics = resources.displayMetrics
        return maxOf(metrics.widthPixels, (THUMBNAIL_HEIGHT_DP * metrics.density).toInt())
    }

    private fun render(announce: Boolean) {
        updateScreenTitle()
        renderThumbnail()
        val text = outcomeTextFor()
        outcomeText.text = text
        // M1: only a read code is worth selecting; the other messages stay plain text.
        if (outcomeText.isTextSelectable != (outcome == Outcome.ONE)) outcomeText.setTextIsSelectable(outcome == Outcome.ONE)
        rebuildDetails()
        rebuildActions()
        if (announce) announceOutcome(text)
        // The Settings switch: the details follow the result sentence.
        if (announce && outcome == Outcome.ONE && detailsReadingStore.isEnabled()) readDetails(automatic = true)
    }

    /**
     * The on-screen half of the "every field on its own line" decision: only for [Outcome.ONE], since that is the only outcome with a chosen
     * code's content to show. Every other outcome (reading, none, failure, or the
     * several-codes list before one is picked) clears and hides this section --
     * [chosenDetails] is left as-is rather than cleared, exactly like
     * [chosenDescription], since visibility is always derived from [outcome], never from
     * whether a stale value happens to still be set.
     */
    private fun rebuildDetails() {
        val details = if (outcome == Outcome.ONE) chosenDetails else ResultDetailLines()
        // Shown only, never announced, and only for the chosen single code.
        val showLookupHint = lookupOffHintShown && outcome == Outcome.ONE
        val hintVisibility = if (showLookupHint) View.VISIBLE else View.GONE
        lookupOffHint.visibility = hintVisibility
        lookupOffSettingsButton.visibility = hintVisibility
        detailsToggle.show(!(details.all.isEmpty() && !showLookupHint))
        detailViews.show(details)
        readDetailsButton.visibility = if (details.all.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun outcomeTextFor(): String {
        val message = when (outcome) {
            Outcome.CHOOSING -> ""
            Outcome.CANCELLED -> resources.wordingText(ImageOutcomeKeys.cancelled)
            Outcome.READING ->
                if (readingDocument) resources.wordingText(DocumentKeys.reading) else resources.wordingText(ImageOutcomeKeys.reading)
            Outcome.NONE -> documentMessage ?: resources.wordingText(ImageOutcomeKeys.noCode)
            Outcome.FAILURE -> documentMessage ?: resources.wordingText(ImageOutcomeKeys.openFailed)
            Outcome.NO_CLIPBOARD_IMAGE -> resources.wordingText(ImageOutcomeKeys.noClipboardImage)
            Outcome.ONE -> endSentence(resources.wordingText(OutcomeKeys.imageScan, withPaymentNotice(resources, chosenDescription.orEmpty(), chosenContent)))
            Outcome.SEVERAL -> severalCodesMessage(resources, reads.size)
        }
        // "The first 50 pages were read." follows a document's outcome when the read stopped at a limit.
        val note = documentNote.takeIf { outcome == Outcome.ONE || outcome == Outcome.SEVERAL || outcome == Outcome.NONE }
        val body = if (note == null) message else "$message $note"
        // The prefix belongs to the first settled outcome of a multi-image share only;
        // Outcome.READING is transient and never worth prefixing.
        if (outcome == Outcome.READING || outcome == Outcome.CHOOSING || outcome == Outcome.CANCELLED || !pendingSharedCountPrefix) return body
        val prefix = resources.wordingQuantityText(ImageOutcomeKeys.sharedCount, sharedImageCount, sharedImageCount)
        return resources.wordingText(ImageOutcomeKeys.sharedJoin, prefix, body)
    }

    private fun rebuildActions() {
        parkActionViews()
        when (outcome) {
            Outcome.ONE -> placeSingleResultActions()
            Outcome.SEVERAL -> {
                reads.forEach { read -> addActionButton(read.listLabel ?: read.description) { selectRead(read) } }
                addChooseAnotherButtons(ActionLevel.SECONDARY)
            }
            // D2: the two ways to pick; also what a cancelled document read goes back to.
            Outcome.CHOOSING, Outcome.CANCELLED -> {
                // D7: a direct entry offers only its own picker (reachable again if the first was dismissed
                // by the system or a document read was cancelled).
                if (directSource != PickedSource.FILE) addActionButton(getString(R.string.sensescan_image_scan_choose_gallery_button)) { launchGalleryPicker() }
                if (directSource != PickedSource.GALLERY) addActionButton(getString(R.string.sensescan_image_scan_choose_file_button)) { pickFile.launch(FILE_PICKER_MIME_TYPES) }
            }
            // With nothing read, choosing another is the way forward, so it is the primary action.
            Outcome.NONE, Outcome.FAILURE -> addChooseAnotherButtons(ActionLevel.PRIMARY)
            // In clipboard mode there is nothing to choose or paste when the clipboard held
            // no image: the message and the toolbar's up arrow are the whole screen. In
            // gallery mode a failed paste must not strand the person without the picker.
            Outcome.NO_CLIPBOARD_IMAGE ->
                if (!intent.getBooleanExtra(EXTRA_CLIPBOARD_MODE, false)) addChooseAnotherButtons(ActionLevel.SECONDARY)
            Outcome.READING -> Unit
        }
    }

    /**
     * A single result's actions in reading order, which is also the visual and the focus order: the
     * primary action (the first content action, or Choose another when the content has none), Read details,
     * the other content actions, the leaflet link, the name button and its confirmation, Accept and go back
     * (not in shared mode), Copy, Choose another unless it is the primary action, and Paste from clipboard.
     * See [chosenContent] for why the content may be reconstructed rather than the original decode.
     */
    private fun placeSingleResultActions() {
        val rawValue = chosenValue.orEmpty()
        val specs = chosenContent?.let { content ->
            contentActionSpecs(
                content,
                rawValue,
                opensIn = { link -> chosenLinkApp?.nameFor(link.url) },
                handlers = ContentActionHandlers(
                    openLink = ::showOpenLinkDialog,
                    connectWifi = { wifi -> connectToWifi(wifi, rawValue) },
                    // The password is read only when this is tapped.
                    showWifiPassword = { wifi, password ->
                        showWifiPasswordDialog(wifi, password) { announceTransient(resources.wordingText(OutcomeKeys.copiedToClipboard)) }
                    },
                    showTwoFactorSecret = { setup, secret ->
                        showTwoFactorSecretDialog(setup, secret) { announceTransient(resources.wordingText(OutcomeKeys.copiedToClipboard)) }
                    },
                    perform = { intent -> performContentAction(intent) },
                ),
            )
        }.orEmpty()
        val chooseAnotherIsPrimary = specs.isEmpty() || chosenContent?.let(::primaryActionFor) == PrimaryResultAction.SCAN_AGAIN
        val contentButtons = buildContentButtons(specs, firstIsPrimary = !chooseAnotherIsPrimary)
        val (chooseAnother, paste) = newChooseAnotherButtons(if (chooseAnotherIsPrimary) ActionLevel.PRIMARY else ActionLevel.SECONDARY)
        val accept = if (sharedMode) null else newActionButton(getString(R.string.sensescan_use_this_code_button), icon = R.drawable.sensescan_ic_check_22) { useThisCode() }
        val copy = newActionButton(getString(R.string.sensescan_image_scan_copy_button), icon = R.drawable.sensescan_ic_copy_22) { copyToClipboard() }
        val leaflet = chosenLeafletLink?.let { link -> newLinkButton(getString(R.string.sensescan_lookup_leaflet_link)) { showOpenLinkDialog(link) } }
        actionsContainer.placeInOrder(
            buildList {
                if (chooseAnotherIsPrimary) add(chooseAnother) else add(contentButtons.first())
                add(readDetailsButton)
                addAll(if (chooseAnotherIsPrimary) contentButtons else contentButtons.drop(1))
                leaflet?.let(::add)
                add(personalLabelButtonsView)
                add(personalLabelStatusView)
                accept?.let(::add)
                add(copy)
                if (!chooseAnotherIsPrimary) add(chooseAnother)
                add(paste)
            },
        )
    }

    /** Empties the actions and sends the views that take part in the ordered ones back to the hidden stash. */
    private fun parkActionViews() {
        actionsContainer.removeAllViews()
        listOf(readDetailsButton, personalLabelButtonsView, personalLabelStatusView).forEach { view ->
            if (view.parent !== actionsStash) {
                (view.parent as? ViewGroup)?.removeView(view)
                actionsStash.addView(view)
            }
        }
    }

    /**
     * One button, not a gallery/file pair: every result screen is walked through by swiping, so
     * each extra button there costs a step on every read, while changing the file costs one
     * extra tap only when the person actually wants another. Built, not attached, with Paste beside it.
     */
    private fun newChooseAnotherButtons(level: ActionLevel): Pair<Button, Button> {
        val imageIcon = if (level == ActionLevel.PRIMARY) R.drawable.sensescan_ic_image_28 else R.drawable.sensescan_ic_image_22
        val chooseAnother = when (chosenSource) {
            PickedSource.GALLERY -> newActionButton(getString(R.string.sensescan_image_scan_choose_another_image_button), level, imageIcon) { launchGalleryPicker() }
            PickedSource.FILE -> newActionButton(getString(R.string.sensescan_image_scan_choose_another_file_button), level, imageIcon) { pickFile.launch(FILE_PICKER_MIME_TYPES) }
            null -> newActionButton(getString(R.string.sensescan_image_scan_choose_another_button), level, imageIcon) { showChoices() }
        }
        val paste = newActionButton(getString(R.string.sensescan_image_scan_paste_button), icon = R.drawable.sensescan_ic_clipboard_22) { readFromClipboard() }
        return chooseAnother to paste
    }

    private fun addChooseAnotherButtons(level: ActionLevel) {
        val (chooseAnother, paste) = newChooseAnotherButtons(level)
        actionsContainer.addView(chooseAnother)
        actionsContainer.addView(paste)
    }

    private fun launchGalleryPicker() {
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    /** TalkBack's focus goes to the screen heading, the first thing on the two-choice screen; sighted users need no move. */
    private fun focusHeading() {
        if (!(accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled)) return
        headingText.post {
            headingText.post { headingText.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
        }
    }

    private fun addActionButton(label: String, onClick: () -> Unit) = actionsContainer.addActionButton(label, onClick = onClick)

    /**
     * "Open link"'s confirmation, same rule and wording as [ScanActivity]'s own: "Open"
     * starts [pdfLinkFlow] (link check, then PDF reader or browser).
     */
    internal fun showOpenLinkDialog(link: ScannedContent.WebLink) {
        AlertDialog.Builder(this)
            .setMessage(ContentActions.openLinkDialogMessage(resources, link, chosenLinkApp?.nameFor(link.url)))
            .setPositiveButton(R.string.sensescan_open_link_dialog_open) { _, _ -> pdfLinkFlow.open(link.url) }
            .setNegativeButton(R.string.sensescan_open_link_dialog_cancel, null)
            .show()
    }

    /** See [ScanActivity.openLinkInBrowser]. */
    internal fun openLinkInBrowser(url: String) {
        performContentAction(chosenLinkApp?.openIntentFor(url) ?: ContentActions.openLinkIntent(url, null))
    }

    /**
     * "Connect", same rule as [ScanActivity.connectToWifi]: the system dialog from API
     * 30, else plain Wi-Fi settings.
     *
     * Internal (rather than private) only so a Robolectric test can call it directly --
     * see `WifiConnectLaunchTest`.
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
            announceTransient(resources.wordingText(OutcomeKeys.wifiChooseNetwork, wifi.ssid))
        }
    }

    /**
     * Same fix as [ScanActivity.performWifiAddNetworkAction] -- see its KDoc for
     * why [addNetworkIntent] must be started for a result rather than with plain
     * `startActivity`.
     */
    private fun performWifiAddNetworkAction(addNetworkIntent: Intent) {
        try {
            wifiAddNetworkLauncher.launch(addNetworkIntent)
        } catch (error: ActivityNotFoundException) {
            announceTransient(resources.wordingText(OutcomeKeys.noApp))
        }
    }

    /**
     * Reopened: same fix as [ScanActivity.handleWifiAddNetworkResult] -- see its
     * KDoc for why [result] must be read at all, and [WifiAddOutcome]'s KDoc for why
     * only [WifiAddOutcome.ALREADY_SAVED] and [WifiAddOutcome.FAILED] are announced.
     * Uses [announceTransient], the same mechanism "no app" already uses on this
     * screen, so this message never overwrites [outcomeText]'s own outcome (see
     * [announceTransient]'s KDoc).
     */
    private fun handleWifiAddNetworkResult(result: ActivityResult) {
        ContentActions.wifiAddResultMessage(resources, result.resultCode, result.data)?.let { announceTransient(it) }
    }

    /**
     * Starts [intent], the one place any T11 action actually acts, reached only
     * through an explicit tap. Returns whether it started, so [connectToWifi] only
     * follows up when it actually launched. A missing handler is announced through
     * [announceTransient].
     */
    private fun performContentAction(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (error: ActivityNotFoundException) {
        announceTransient(resources.wordingText(OutcomeKeys.noApp))
        false
    }

    /**
     * Announces a one-off T11 action message (a missing handler, or which network to
     * choose in the Wi-Fi settings fallback) through this screen's same one-voice-at-a-
     * time rule as [announceOutcome], but without touching [outcomeText]'s own
     * content: unlike an outcome, this message is not what the screen is currently
     * showing, and [announceOutcome] would otherwise permanently overwrite the result
     * still on screen with this transient text.
     */
    private fun announceTransient(text: String) {
        if (accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled) {
            outcomeText.announceForAccessibility(text)
        } else {
            speechRenderer.apply(speechSettingsStore.load())
            speechRenderer.speakText(text)
        }
    }

    /**
     * Picks the single voice for [text], per this class's "one voice at a time" rule.
     *
     * With touch exploration on, this app's own TTS stays silent and accessibility focus
     * moves to [outcomeText], so the screen reader reads it once, from there. (A polite
     * live region was used before; once the toolbar's up arrow sat above the content,
     * TalkBack's focus landed on it after a read, so focus is now set deliberately and
     * the live region is off to avoid a double read.) Focus is requested only here, so a
     * view recreated after rotation does not grab it again.
     *
     * With touch exploration off, nothing else would ever say this text, so
     * [SpeechRenderer.speakText] speaks it directly, in the stored voice, rate and volume.
     */
    private fun announceOutcome(text: String) {
        if (accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled) {
            // Focus, not a live region. The toolbar's up arrow otherwise takes TalkBack's
            // focus after a read; focusing the outcome makes TalkBack read it, so the live
            // region stays off to avoid reading it twice.
            ViewCompat.setAccessibilityLiveRegion(outcomeText, ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE)
            outcomeText.text = text
            // Focus that is already on this text does not move, so TalkBack would stay silent
            // for a repeated outcome (another image, again with no code): announce it instead.
            if (outcomeText.isAccessibilityFocused) {
                // Already said: a later window focus (back from another app) must not pull focus here.
                outcomeFocusWaitsForWindow = false
                outcomeText.announceForAccessibility(text)
                return
            }
            // After a document the progress dialog's window is still closing: onWindowFocusChanged asks.
            if (outcomeFocusWaitsForWindow && !hasWindowFocus()) return
            // Back from a picker or the progress dialog: TalkBack may still restore its own focus.
            val guard = outcomeFocusWaitsForWindow
            outcomeFocusWaitsForWindow = false
            focusOutcome(guard)
        } else {
            outcomeFocusWaitsForWindow = false
            speechRenderer.apply(speechSettingsStore.load())
            speechRenderer.speakText(text)
        }
    }

    /**
     * Speaks the Details section through [announceTransient]'s one-voice rule (TalkBack when
     * it is on, otherwise the app voice). A press interrupts; [automatic] (the Settings switch)
     * queues behind the result sentence just spoken, and waits for the focus move with TalkBack.
     */
    private fun readDetails(automatic: Boolean = false) {
        val text = if (outcome == Outcome.ONE) chosenDetails.spokenText() else ""
        if (text.isEmpty()) return
        if (accessibilityManager.isEnabled && accessibilityManager.isTouchExplorationEnabled) {
            if (automatic) outcomeText.post { outcomeText.post { outcomeText.announceForAccessibility(text) } }
            else outcomeText.announceForAccessibility(text)
        } else {
            if (detailsSpeaking && !automatic) {
                // The button reads "Stop reading" while the app voice reads the details.
                speechRenderer.stop()
                setDetailsSpeaking(false)
                return
            }
            speechRenderer.apply(speechSettingsStore.load())
            setDetailsSpeaking(speechRenderer.speakDetails(text, queued = automatic) { setDetailsSpeaking(false) })
        }
    }

    /** True from when the app voice gets the details until they finish or are dropped. */
    private var detailsSpeaking = false

    private fun setDetailsSpeaking(speaking: Boolean) {
        detailsSpeaking = speaking
        readDetailsButton.setText(if (speaking) R.string.sensescan_stop_reading_button else R.string.sensescan_read_details_button)
    }

    /** [guard]: for [OUTCOME_FOCUS_GUARD_MS] after the move, focus taken from the outcome goes back to it. */
    private fun focusOutcome(guard: Boolean = false) {
        outcomeText.post {
            outcomeText.post {
                outcomeText.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                if (guard) outcomeFocusGuardUntil = SystemClock.uptimeMillis() + OUTCOME_FOCUS_GUARD_MS
            }
        }
    }

    /**
     * Watches TalkBack's focus moves on this screen. While [outcomeFocusGuardUntil] holds, a move away
     * from the outcome (TalkBack restoring the button that was focused before the picker, or the up
     * arrow) is undone. The guard is short, so a person exploring the screen is interrupted at most
     * for that moment.
     */
    private fun guardOutcomeFocus() {
        val root = findViewById<ViewGroup>(android.R.id.content)
        root.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean {
                if (event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED &&
                    SystemClock.uptimeMillis() < outcomeFocusGuardUntil &&
                    !outcomeText.isAccessibilityFocused
                ) {
                    outcomeText.post {
                        if (SystemClock.uptimeMillis() < outcomeFocusGuardUntil && !outcomeText.isAccessibilityFocused) {
                            outcomeText.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                        }
                    }
                }
                return super.onRequestSendAccessibilityEvent(host, child, event)
            }
        }
    }

    /** "Accept and go back": confirms the chosen value back to the caller, exactly like [ScanActivity]'s. */
    private fun useThisCode() {
        val value = chosenValue ?: return
        val result = imageScanUsedResult(resources, value, chosenFormatName, chosenDescription, chosenContent)
        setResult(RESULT_OK, ScanContract.resultIntent(result))
        finish()
    }

    /**
     * "Copy" (M1: shown whenever a code was read, not only in shared mode): the decoded
     * content and every detail line shown right now, one per line, as plain text (see
     * [copyableResultText]); the lookup lines are in it once they arrived. Android 12 shows
     * no system "copied" toast of its own, so this screen announces it, through
     * [announceTransient] so the result text on screen is not replaced by the message.
     * The content itself is never opened and nothing logs the text.
     */
    private fun copyToClipboard() {
        val description = chosenDescription ?: chosenValue ?: return
        copyResultToClipboard(copyableResult(resources, description, chosenDetails.all, chosenContent, chosenValue))
        announceTransient(resources.wordingText(OutcomeKeys.copiedToClipboard))
    }

    private data class ImageScanRead(
        val value: String,
        val formatName: BarcodeFormatName,
        val description: String,
        val detailLines: List<String>,
        val content: ScannedContent,
        /** 1.5.2: the app that opens [content]'s link, resolved once with the read; null for none. */
        val linkApp: LinkApp? = null,
        /** D2: "Found on page 3", the detail line of a code read from a document; null for an image. */
        val foundText: String? = null,
        /** D2: the several-codes button's text for a code read from a document ("Page 3: ..."); null for an image. */
        val listLabel: String? = null,
    )

    companion object {
        /**
         * Test seam: how the document engine is built. The shipped one reads through the real
         * [com.sensescan.scanner.document.DocumentScanRunner]; a test swaps in fakes and restores
         * [defaultDocumentScanEngine] afterwards.
         */
        internal var documentScanEngineFactory: (Context, com.sensescan.scanner.BitmapCodeScanner) -> DocumentScanEngine =
            ::defaultDocumentScanEngine

        /**
         * A `Uri` extra that, when present on the launching intent, is read directly on
         * first creation instead of opening the system photo picker. Set directly by a
         * host for an already-known image, or by [intentForSharedImage] for a shared one.
         */
        internal const val EXTRA_IMAGE_URI = "com.sensescan.ui.EXTRA_IMAGE_SCAN_URI"

        /** Set by [intentForSharedImage]; read back in [onCreate] to enter shared mode. */
        internal const val EXTRA_SHARED_MODE = "com.sensescan.ui.EXTRA_IMAGE_SCAN_SHARED_MODE"

        /** Set by [intentForSharedImage]; read back in [onCreate] as [sharedImageCount]. */
        internal const val EXTRA_SHARED_IMAGE_COUNT = "com.sensescan.ui.EXTRA_IMAGE_SCAN_SHARED_IMAGE_COUNT"

        /** Set by [intentForClipboardImage]; read back in [onCreate] to arm [clipboardGate]. */
        internal const val EXTRA_CLIPBOARD_MODE = "com.sensescan.ui.EXTRA_IMAGE_SCAN_CLIPBOARD_MODE"

        /** Set by [intentForGallery] / [intentForFile]: the name of the [PickedSource] to open at once. */
        internal const val EXTRA_DIRECT_SOURCE = "com.sensescan.ui.EXTRA_IMAGE_SCAN_DIRECT_SOURCE"

        private const val STATE_CLIPBOARD_ARMED = "clipboardArmed"
        private const val STATE_READING_DOCUMENT = "readingDocument"
        private const val STATE_DOCUMENT_MESSAGE = "documentMessage"
        private const val STATE_DOCUMENT_NOTE = "documentNote"
        private const val STATE_READ_FOUND_TEXTS = "readFoundTexts"
        private const val STATE_READ_LIST_LABELS = "readListLabels"
        private const val STATE_READING_URI = "readingUri"
        private const val STATE_OUTCOME = "outcome"
        private const val STATE_CHOSEN_SOURCE = "chosenSource"
        private const val STATE_CHOSEN_VALUE = "chosenValue"
        private const val STATE_CHOSEN_FORMAT_NAME = "chosenFormatName"
        private const val STATE_CHOSEN_DESCRIPTION = "chosenDescription"
        private const val STATE_CHOSEN_LINK_APP = "chosenLinkApp"
        private const val STATE_READ_LINK_APPS = "readLinkApps"
        private const val STATE_READ_LINK_APP_PACKAGES = "readLinkAppPackages"
        private const val STATE_CHOSEN_LINK_APP_PACKAGE = "chosenLinkAppPackage"
        private const val STATE_CHOSEN_DETAIL_LINES = "chosenDetailLines"
        private const val STATE_LOOKUP_LINE_COUNT = "lookupLineCount"
        private const val STATE_IDENTITY_LINE_COUNT = "identityLineCount"
        private const val STATE_LABEL_OFFERED = "labelOffered"
        private const val STATE_VOLUME_WARNED = "volumeWarned"
        private const val VOLUME_ANNOUNCE_DELAY_MILLIS = 600L
        private const val STATE_LABEL_STATUS = "labelStatus"
        private const val STATE_LABEL_DIALOG = "labelDialog"
        private const val STATE_READ_VALUES = "readValues"
        private const val STATE_READ_FORMAT_NAMES = "readFormatNames"
        private const val STATE_READ_DESCRIPTIONS = "readDescriptions"
        private const val STATE_READ_DETAIL_LINES = "readDetailLines"
        private const val STATE_READ_DETAIL_LINE_COUNTS = "readDetailLineCounts"
        private const val STATE_SHARED_MODE = "sharedMode"
        private const val STATE_SHARED_IMAGE_COUNT = "sharedImageCount"
        private const val STATE_PENDING_SHARED_COUNT_PREFIX = "pendingSharedCountPrefix"

        /** The decode pattern does not depend on proximity; any value plays the same. */
        private const val DECODED_PROXIMITY = 1f

        /** See [ScanActivity]'s own constant of the same name. */
        private const val NO_ACTIVE_LOOKUP = 0

        /** How long the outcome takes focus back after a picker or the progress dialog (TalkBack restored its own after up to ~550 ms). */
        private const val OUTCOME_FOCUS_GUARD_MS = 1500L

        /** The thumbnail's height in activity_image_scan.xml. */
        private const val THUMBNAIL_HEIGHT_DP = 160
        private const val SPANISH_LANGUAGE_TAG = "es"

        /**
         * Builds the intent a host uses to hand a shared image to [ImageScanActivity]. **The host owns the `ACTION_SEND` / `ACTION_SEND_MULTIPLE` intent
         * filter; this library never registers one**, so it never adds itself to other
         * apps' share menus without the host's own explicit say (see :app's
         * `ShareImageActivity` for a worked example).
         *
         * [imageUri] is expected to be a `content://` Uri handed over by the system share
         * sheet; the host is responsible for validating that before calling this, since
         * shared content is untrusted. [sharedImageCount] is how many images the share
         * sheet offered in total -- only the first is ever read -- purely so the outcome
         * screen can tell the user that.
         *
         * [Intent.FLAG_GRANT_READ_URI_PERMISSION] is set so this activity (running in the
         * host's own process, so no cross-app grant is actually needed here) can read
         * [imageUri] regardless of how the host itself received permission for it; the
         * same Uri is also placed in [Intent.setClipData] so the read grant survives
         * `startActivity` forwarding it onward, which plain extras do not guarantee.
         */
        /**
         * Builds the intent that opens [ImageScanActivity] straight into clipboard mode: no
         * picker is opened, and once the screen has window focus (which Android 10+ requires
         * for clipboard access) the first image on the clipboard is read exactly like a
         * picked one. With no image there, the screen shows only that message and
         * the toolbar's up arrow; backing out (or Up) is then a plain
         * [ScanOutcome.Cancelled], not an error. A host needs no clipboard code of its own:
         * launch this with `StartActivityForResult`, or use [ClipboardImageScanContract].
         */
        fun intentForClipboardImage(context: Context): Intent =
            Intent(context, ImageScanActivity::class.java).putExtra(EXTRA_CLIPBOARD_MODE, true)

        /** D7: opens the screen straight into the photo picker; see [GalleryImageScanContract]. */
        fun intentForGallery(context: Context): Intent =
            Intent(context, ImageScanActivity::class.java).putExtra(EXTRA_DIRECT_SOURCE, PickedSource.GALLERY.name)

        /** D7: opens the screen straight into the document picker; see [FileImageScanContract]. */
        fun intentForFile(context: Context): Intent =
            Intent(context, ImageScanActivity::class.java).putExtra(EXTRA_DIRECT_SOURCE, PickedSource.FILE.name)

        fun intentForSharedImage(context: Context, imageUri: Uri, sharedImageCount: Int = 1): Intent =
            Intent(context, ImageScanActivity::class.java).apply {
                putExtra(EXTRA_IMAGE_URI, imageUri)
                putExtra(EXTRA_SHARED_MODE, true)
                putExtra(EXTRA_SHARED_IMAGE_COUNT, sharedImageCount)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri(null, imageUri)
            }
    }
}

private typealias Outcome = ImageScanOutcome

/** D6: which picker the person used for the code on screen. */
private enum class PickedSource { GALLERY, FILE }
