@preconcurrency import AVFoundation
import os
import QuartzCore
import SenseScanCore
import UIKit

/// Live camera scan with spoken guidance.
///
/// iOS decides how: the camera, the clock and the voice. The shared core decides what: which code
/// to follow (`TargetSelector`), how far the user got (`GuidanceStateMachine`) and what to say
/// (`SpeechAnnouncer` and the wording catalog). The per-frame order mirrors Android's
/// `CodeScanner.handleResult` and `ScanActivity.handleFrame`, with the spoken direction cues and
/// the no-code hint, and the read with its result sentence. The torch comes
/// later.
@MainActor
final class CameraScanner: NSObject, ObservableObject {
    enum Availability: Equatable {
        /// `failed`: the camera stopped with an error mid-scan and could not be restarted.
        case unknown, requesting, scanning, read, denied, noCamera, failed
    }

    /// What a detector copies off each code before the main-actor hop: AVFoundation's metadata,
    /// or ML Kit's frames. `bounds` are normalized in the sensor's orientation;
    /// `value` is nil for a code seen but not read, which guides but never ends the scan.
    struct DetectedCode {
        let bounds: CGRect
        let type: String
        let value: String?
        /// Set when the detector already reports the core format (ML Kit); otherwise it comes
        /// from the AVFoundation `type`.
        var format: BarcodeFormat? = nil
    }

    @Published private(set) var availability: Availability = .unknown
    /// The last phrase the guidance spoke, also shown on screen.
    @Published private(set) var lastPhrase: String = ""
    /// The «no code yet» hint. Like Android's hint line, it stays on screen until the scan
    /// restarts, while the guidance phrase above it keeps changing.
    @Published private(set) var hint: String = ""
    /// The result sentence of the code just read; empty while scanning.
    @Published private(set) var result: String = ""
    /// The result as announced: set when the sentence is released, once the product lookup
    /// answers or after 2 s; VoiceOver focus follows it.
    @Published private(set) var announcedResult = "" {
        // A new scan cancels a focus move still waiting for the old result, even
        // when the same code is read again and its sentence compares equal.
        didSet { if announcedResult.isEmpty { focusWait += 1 } }
    }
    /// «La búsqueda de productos está desactivada.» with «Activar en Configuración».
    @Published private(set) var offersLookupSettings = false
    /// The name buttons the result offers.
    @Published private(set) var labelState: LabelState = .none
    /// «Prospecto»: the leaflet of a medicine found in CIMA, nil otherwise.
    @Published private(set) var leaflet: ScannedContentWebLink?
    /// The «Detalles» lines of that code, from the core; empty while scanning.
    @Published private(set) var details: [String] = []
    /// True while the app voice reads the details, so «Leer detalles» offers to stop.
    @Published private(set) var detailsSpeaking = false
    /// The guidance channels chosen in «Configuración», read when the scan screen opens,
    /// as Android reloads them on resume.
    @Published private(set) var channels = ChannelSettingsStore().load()

    /// Reads the stored settings again, after «Configuración» was open over the scan:
    /// the channels, and the torch mode, whose change drops this visit's hand choice.
    func reloadSettings() {
        channels = ChannelSettingsStore().load()
        loadSearchSound()
        let mode = TorchSettingsStore().load()
        guard mode != torchMode else { return }
        userTorchChoice = CameraScanner.handChoiceAfter(previous: torchMode, now: mode, choice: userTorchChoice)
        torchMode = mode
        torchPolicy = CameraScanner.torchPolicy(mode, battery: battery)
    }

    private static func torchPolicy(_ mode: TorchMode, battery: BatteryBox) -> TorchPolicy {
        TorchPolicy(mode: mode, darkLuma: 50, darkForMillis: 1000, lowBattery: { KotlinBoolean(value: battery.isLow) })
    }

    /// Closes the low-battery dialog and resumes the search behind it, unless a result is shown.
    func closeLowBatteryDialog() {
        lowBatteryMessage = nil
        lowBatteryNoticeShown = true
        guard availability == .scanning else { return }
        voiceGuide.onSpeech(nowMillis: CameraScanner.nowMillis())
        noCodeHint.reset()
        // Held behind the notice: said now, as Android's resumeAfterLowBatteryDialog.
        if openingHintOwed { sayOpeningHint() }
    }

    /// Android's lowBatteryDialogMayCome with its cap: in Automatic with a low battery, the notice
    /// may still open until a frame proved the light good, so the opening hint waits for it.
    nonisolated static func holdsOpeningHint(mode: TorchMode, batteryLow: Bool, noticeShown: Bool, frameSeen: Bool,
                                             darknessPending: Bool, nowMillis: Int64, holdUntilMillis: Int64) -> Bool {
        guard mode == .automatic, batteryLow, !noticeShown, nowMillis < holdUntilMillis else { return false }
        return !frameSeen || darknessPending
    }

    private func holdsOpeningHint(now: Int64) -> Bool {
        hasTorch && CameraScanner.holdsOpeningHint(mode: torchMode, batteryLow: battery.isLow,
                                                   noticeShown: lowBatteryNoticeShown, frameSeen: lumaSeen,
                                                   darknessPending: torchPolicy.darknessPending,
                                                   nowMillis: now, holdUntilMillis: openingHintHoldUntil)
    }

    /// Shown and said, as every hint (VoiceOver gets it once it has read the title); a volume
    /// warning to speak comes after it.
    private func sayOpeningHint() {
        openingHintOwed = false
        let sayVolume = heldVolumeWarning
        heldVolumeWarning = nil
        let text = CameraScanner.openingHint(language: language)
        hint = text
        speaker.noticeUntilSaid(text, language: language) { [weak self] in
            self?.giveVolumeWarning(sayVolume)
        }
        logSpeech(text, box: nil, type: "opening")
    }

    /// Android's onResume: a new torch mode drops the hand choice, so the mode decides the next
    /// scan; the same mode keeps it.
    nonisolated static func handChoiceAfter(previous: TorchMode, now: TorchMode, choice: Bool?) -> Bool? {
        previous == now ? choice : nil
    }

    /// «Sonidos»: the guidance tones and the search ping together (`GuidanceChannels.withSounds`).
    var soundsOn: Bool { channels.soundsOn }

    /// The «Sonidos» switch; turning it on brings back only the sounds it silenced. Turning it off is refused when vibration and voice guidance are both
    /// off, since nothing would guide; the refusal is shown and spoken, and the switch stays on.
    func setSounds(_ on: Bool) {
        guard let updated = ChannelSettingsStore().applySounds(channels, enabled: on) else {
            let text = CoreWording.text(NoticeKeys.shared.channelRefusal, language: language)
            hint = text
            speaker.speakAfterControl(text, language: language)
            objectWillChange.send()
            return
        }
        channels = updated
        if !on { tone.update(.silent) }
    }

    let session = AVCaptureSession()

    /// The one camera image of this scanner: every host on screen shows this view, so the
    /// session never gets a second preview layer.
    private(set) lazy var preview = CameraPreview.PreviewView(session: session)

    private let sessionQueue = DispatchQueue(label: "sensescan.camera.session")
    private let metadataOutput = AVCaptureMetadataOutput()
    #if canImport(MLKitBarcodeScanning)
    /// ML Kit reads every camera frame and reports codes it sees but cannot read yet,
    /// so guidance can start before the read, as on Android.
    private let videoOutput = AVCaptureVideoDataOutput()
    private let videoQueue = DispatchQueue(label: "sensescan.camera.frames")
    private lazy var frameReader = MLKitFrameReader(
        deliver: { [weak self] codes in Task { @MainActor in self?.handle(codes: codes) } },
        luma: { [weak self] mean in Task { @MainActor in self?.onLuma(mean) } }
    )
    /// A high-resolution still of a code the frames see but cannot read, such as an Ontario
    /// health card's dense PDF417. The system shutter
    /// sound is kept: it tells the person a still was taken.
    private let photoOutput = AVCapturePhotoOutput()
    private var hasStill = false
    /// The capture in flight, held until its still has been read; nil when none is.
    private var stillCapture: StillCapture?
    #endif
    private let stillPolicy = StillCapturePolicy(
        afterMillis: StillCapturePolicy.companion.DEFAULT_AFTER_MILLIS,
        everyMillis: StillCapturePolicy.companion.DEFAULT_EVERY_MILLIS,
        gapMillis: StillCapturePolicy.companion.DEFAULT_GAP_MILLIS
    )
    /// Bumped whenever a scan restarts or the camera stops, so a still that arrives later is dropped.
    private var stillGeneration = 0
    /// The guidance target last seen, for the frame a still's read is announced with.
    private var lastSelectedBox: NormalizedRect?
    /// When the last scan asked the session to start, until its first analysed frame.
    private var firstFrameAwaitedSince: CFTimeInterval?
    private var configured = false

    private let selector = TargetSelector(lockRadius: 0.15)
    private let stateMachine = GuidanceStateMachine(
        thresholds: GuidanceThresholds(
            centeringEnter: 0.08,
            centeringExit: 0.14,
            coverageEnter: 0.25,
            coverageExit: 0.18,
            detectionLossGraceMillis: 400
        )
    )
    private let announcer = SpeechAnnouncer(
        cooldownMillis: 1500,
        lostConfirmMillis: 1500,
        unreadableAfterMillis: SpeechAnnouncer.companion.DEFAULT_UNREADABLE_AFTER_MILLIS,
        tooCloseAfterMillis: 3000,
        closeEnoughProximity: GuidanceCueKt.CLOSE_ENOUGH_PROXIMITY
    )
    private let cueSmoother = CueSmoother(smoothingFactor: 0.35)
    private let voiceGuide = VoiceGuide(
        centerDeadZone: 0.15,
        closeEnough: GuidanceCueKt.CLOSE_ENOUGH_PROXIMITY,
        minGapMillis: 1200,
        repeatMillis: 2500
    )
    private let noCodeHint = NoCodeHint(afterMillis: NoCodeHint.companion.DEFAULT_AFTER_MILLIS)
    private let frameDecider = FrameDecider<GatheredCode>(
        codeOf: { $0 },
        gatherer: CodeGatherer(requiredFrames: 2, windowMillis: CodeGatherer.companion.DEFAULT_WINDOW_MILLIS),
        confirmer: ReadConfirmer(requiredMatches: 2, windowMillis: 1000)
    )
    private let speaker = GuidanceSpeaker()
    /// The wording language of every phrase and result; ScanView builds the result line with it.
    let language = CoreWording.currentLanguage
    /// The rear camera, kept for zoom once the session is configured.
    private var camera: AVCaptureDevice?
    /// iOS ML Kit suggests no zoom, unlike Android's, so the core policy decides it.
    /// Replaced in `configureIfNeeded` with the camera's real limit.
    private var zoomPolicy = CameraScanner.makeZoomPolicy(maxRatio: 1)

    // Torch, as Android's ScanActivity: automatic mode, lit once frames stay dark.
    /// Whether the rear camera has a torch; the switch is shown only then.
    @Published private(set) var hasTorch = false
    /// Mirrors the lit torch, for the switch.
    @Published private(set) var torchOn = false
    /// Whether the torch was lit when the camera last stopped, as a code read stops it at once:
    /// «Texto del producto» starts with the torch as it was.
    var torchLitAtStop: Bool { torchMemory.litAtStop }
    private var torchMemory = TorchMemory()
    /// The low battery is not wired yet: Android withholds an automatic light on a low battery
    /// and says so in a dialog; on iOS that comes with its own slice.
    /// The mode chosen in «Configuración»; read again when the scan screen comes back.
    private var torchMode = TorchSettingsStore().load()
    private lazy var torchPolicy = CameraScanner.torchPolicy(torchMode, battery: battery)
    /// The last battery reading, refreshed on the main actor and read by the core's TorchPolicy.
    private let battery = BatteryBox()
    /// Android's low-battery dialog: shown once per scan when the automatic light was
    /// withheld; the search pauses behind it.
    @Published private(set) var lowBatteryMessage: String?
    /// «Batería baja: N %» under the torch switch while the person keeps it lit on a low battery.
    @Published private(set) var torchBatteryLine: String?
    /// «El volumen está bajo.» while the system volume is too low to hear the guidance.
    @Published private(set) var volumeLine: String?
    /// Android's VolumeNotice: the line follows the volume while scanning; one warning per visit.
    private lazy var volumeNotice = VolumeNotice(language: language) { [weak self] line in
        self?.volumeLine = line
    }
    /// The state the person set by hand during this visit, kept for the next scan (Android N6).
    private var userTorchChoice: Bool?

    // Tones and vibration, with the core's default tunings.
    /// Also used by «Practicar», so a practice tone sounds like a scan.
    static let audioTuning = AudioTuning(minFrequencyHz: 220, maxFrequencyHz: 880, maxPulseHz: 8, glideDeadZone: 0.05)
    private let audioTuning = CameraScanner.audioTuning
    /// Also used by «Probar vibración» in «Configuración», so the test feels like a scan.
    static let hapticTuning = HapticTuning(minOnMillis: 45, minPeriodMillis: 120, maxPeriodMillis: 700)
    private let hapticTuning = CameraScanner.hapticTuning
    private let hapticDriver = HapticDriver(gapMillis: 150)
    private let tone = ToneRenderer()
    private let haptics = HapticRenderer()
    /// «Sonido agudo», also played by its preview in «Configuración».
    static let searchTone = ToneRenderer.Tone(SearchTonePlanKt.planSearchTone(
        guidance: audioTuning,
        haptics: hapticTuning,
        tuning: SearchToneTuning(pitchAboveGuidance: 4.0 / 3.0, gain: 0.15)
    ))

    /// AVFoundation only calls the delegate while it sees codes, so a timer feeds the empty
    /// frames that let the state machine notice a lost code, as Android's empty frames do.
    private var emptyFrameTimer: Timer?
    private var lastDetectionMillis: Int64 = 0
    private var lastState: GuidanceState = .searching
    private var searchStartedMillis: Int64 = 0

    private let log = Diagnostics.log

    /// True once the screen closed: late callbacks (camera access granted, queued frames, timer
    /// ticks) must not start or speak anything after that.
    private var isStopped = true
    /// True while the system holds the camera (a call, another app, Split View): guidance pauses
    /// instead of saying «searching» over a frozen image, and resumes when the camera comes back.
    private var interrupted = false
    /// Written once in init and read in deinit, which is not on the main actor.
    nonisolated(unsafe) private var observers: [NSObjectProtocol] = []
    /// One restart per scan after a media-services reset; a second failure ends the scan.
    private var restartedAfterReset = false
    /// The opening hint is owed once each time the camera screen opens, not after «Escanear de
    /// nuevo», as Android's speakFirstTimeHintOnce.
    private var openingHintOwed = false
    /// Until when the opening hint may wait for the low-battery notice (Android's
    /// TALKBACK_HINT_DELAY_MILLIS + LOW_BATTERY_HINT_HOLD_MILLIS), and the volume warning held with it.
    private var openingHintHoldUntil: Int64 = 0
    private var heldVolumeWarning: (action: VolumeWarning.Action, text: String)?
    /// A frame's brightness reached the torch policy in this scan.
    private var lumaSeen = false
    /// The person closed the low-battery notice on this screen.
    private var lowBatteryNoticeShown = false
    private static let openingHintHoldMillis: Int64 = 7_500

    override init() {
        super.init()
        let center = NotificationCenter.default
        observers = [
            center.addObserver(forName: AVCaptureSession.wasInterruptedNotification, object: session, queue: .main) { [weak self] _ in
                Task { @MainActor in self?.cameraInterrupted() }
            },
            center.addObserver(forName: AVCaptureSession.interruptionEndedNotification, object: session, queue: .main) { [weak self] _ in
                Task { @MainActor in self?.cameraResumed() }
            },
            center.addObserver(forName: AVCaptureSession.runtimeErrorNotification, object: session, queue: .main) { [weak self] note in
                let error = note.userInfo?[AVCaptureSessionErrorKey] as? AVError
                Task { @MainActor in self?.cameraFailed(error) }
            },
        ]
    }

    deinit {
        observers.forEach(NotificationCenter.default.removeObserver)
        // A scan screen closed while paused leaves its session running; it stops here.
        let session = self.session
        sessionQueue.async {
            guard session.isRunning else { return }
            session.stopRunning()
            Diagnostics.log.notice("session stopped as the scanner closed")
        }
    }

    // MARK: Lifecycle

    /// Android's first-time hint, said each time the camera screen opens.
    nonisolated static func openingHint(language: WordingLanguage) -> String {
        CoreWording.text(NoticeKeys.shared.firstTime, language: language)
    }

    nonisolated static let configuresAppAudioSession = false

    func start() {
        isStopped = false
        restartedAfterReset = false
        openingHintOwed = true
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            beginScanning()
        case .notDetermined:
            availability = .requesting
            AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
                Task { @MainActor in
                    // The user may have left the screen while the permission prompt was up.
                    guard let self, !self.isStopped else { return }
                    if granted { self.beginScanning() } else { self.showNotice(.denied) }
                }
            }
        default:
            showNotice(.denied)
        }
    }

    /// `keepingCamera` is true for a pause («Ayuda», «Configuración»): the same session, stopped
    /// there and started again on the return, took 9 s to start, so it keeps running
    /// with its frames unread and the torch off. Leaving the scan screen for good stops it.
    func stop(keepingCamera: Bool = false) {
        isStopped = true
        interrupted = false
        volumeNotice.stopWatching()
        speaker.stop()
        detailsSpeaking = false
        cancelWifiJoin()
        // An answer arriving under «Configuración» would be said there; it is asked again on return.
        cancelLookup()
        stopCamera(keepingSession: keepingCamera)
        haptics.stop()
        hapticDriver.invalidate()
        if availability == .scanning || availability == .requesting { availability = .unknown }
        // Gives other apps their full volume back; the session stays active only while scanning.
        AudioSessionSetup.deactivate()
    }

    private func cameraInterrupted() {
        guard availability == .scanning, !isStopped else { return }
        log.notice("camera interrupted")
        interrupted = true
        tone.update(.silent)
        haptics.stop()
        hapticDriver.invalidate()
    }

    private func cameraResumed() {
        guard interrupted, !isStopped else { return }
        log.notice("camera resumed")
        interrupted = false
        resetGuidance()
        tone.start()
        playSearchSound()
    }

    /// A media-services reset is recoverable, so the scan starts again, once. Any other runtime
    /// error, or a second one, ends the scan with SenseScan's own notice instead of guidance over
    /// a dead camera.
    private func cameraFailed(_ error: AVError?) {
        guard availability == .scanning, !isStopped else { return }
        log.notice("camera runtime error \(error?.code.rawValue ?? -1, privacy: .public)")
        if error?.code == .mediaServicesWereReset, !restartedAfterReset {
            restartedAfterReset = true
            interrupted = false
            beginScanning()
            return
        }
        stopCamera()
        haptics.stop()
        hapticDriver.invalidate()
        showNotice(.failed)
    }

    /// Every tone goes through here, so a channel turned off keeps the oscillator silent: the
    /// search ping and the guidance tones each follow their own switch.
    private func playTone(_ next: ToneRenderer.Tone, on: Bool = true) {
        tone.update(on ? next : .silent)
    }

    /// The search sound chosen in «Configuración» while no code is in view: the
    /// synthesized ping, the recorded low wood block, or nothing.
    private func playSearchSound() {
        guard channels.searchPing, let sample = searchSample else {
            return playTone(CameraScanner.searchTone, on: channels.searchPing)
        }
        tone.loop(sample)
    }

    /// The «Sonido grave» sample, or nil for the synthesized «Sonido agudo»; read with the
    /// settings, and loaded again only when the sound changes, as Android's loadSearchSound.
    private var searchSample: AVAudioPCMBuffer?
    private var searchSound: SearchSound?

    private func loadSearchSound() {
        let sound = SearchSoundSettingsStore().load()
        guard sound != searchSound else { return }
        let sample = SearchSoundSample.load(sound)
        // A sample that did not load falls back to the ping, said in the log, and is tried again
        // on the next scan: the nil below is not «no sound», it only makes the
        // guard above let the next load through.
        if sound == .low && sample == nil {
            log.error("search sound: low sample did not load, playing the ping")
            searchSound = nil
        } else {
            searchSound = sound
        }
        searchSample = sample
    }

    /// Stops the camera and the tone. Vibration is left alone, so the read pattern still plays.
    private func stopCamera(keepingSession: Bool = false) {
        // A hint still held for the low-battery notice belongs to this scan only:
        // «Escanear de nuevo» must not say it. So does the volume warning held with it; the next
        // start checks the volume again.
        openingHintOwed = false
        heldVolumeWarning = nil
        tone.stop()
        torchMemory.stopped(torchOn: torchOn)
        if keepingSession {
            // A running session keeps the torch lit, so it is turned off by hand.
            setTorch(false, reason: "pause")
        } else {
            // Stopping the session turns the torch off; the switch must not say otherwise.
            torchOn = false
        }
        torchBatteryLine = nil
        emptyFrameTimer?.invalidate()
        emptyFrameTimer = nil
        stillGeneration += 1
        #if canImport(MLKitBarcodeScanning)
        stillCapture = nil
        #endif
        CameraScanner.keepScreenOn(false)
        #if canImport(MLKitBarcodeScanning)
        if configured { frameReader.setReading(false) }
        #endif
        if keepingSession {
            log.notice("session kept running for a pause")
            return
        }
        let session = self.session
        let requested = CACurrentMediaTime()
        sessionQueue.async {
            // The return to the camera took 8 to 10 s; these lines say where it goes.
            let started = CACurrentMediaTime()
            if session.isRunning { session.stopRunning() }
            let done = CACurrentMediaTime()
            Diagnostics.log.notice("session stop waited \((started - requested) * 1000, format: .fixed(precision: 0), privacy: .public) ms, took \((done - started) * 1000, format: .fixed(precision: 0), privacy: .public) ms")
        }
    }

    private func beginScanning() {
        guard configureIfNeeded() else {
            showNotice(.noCamera)
            return
        }
        resetGuidance()
        // The policy reads the battery when the scan starts (Android's always-on rule).
        battery.update(BatteryReading.read())
        torchPolicy.reset()
        if userTorchChoice != nil { torchPolicy.onUserToggle() }
        setTorch(CameraScanner.torchAtScanStart(userChoice: userTorchChoice, policyStartsLit: torchPolicy.startsLit()),
                 reason: "scan_start")
        // A torch the person lit by hand comes back with this scan; so does its battery line.
        updateTorchBatteryLine(lit: userTorchChoice == true)
        hapticDriver.invalidate()
        // «Configuración» may have changed the search sound; read before the search starts below.
        loadSearchSound()
        tone.start()
        // Read once the audio session is active; once scanning, zero vibrates and low is
        // said, after the opening hint when there is one.
        var volumeWarning = volumeNotice.check()
        let sayVolume = volumeWarning?.action == .speak ? volumeWarning : nil
        if openingHintOwed {
            heldVolumeWarning = sayVolume
            if sayVolume != nil { volumeWarning = nil }
            lumaSeen = false
            let now = CameraScanner.nowMillis()
            openingHintHoldUntil = now + CameraScanner.openingHintHoldMillis
            // The low-battery notice may still open: the hint waits for it, or for a good frame.
            if holdsOpeningHint(now: now) {
                log.notice("scan hint: held for the low-battery notice")
            } else {
                sayOpeningHint()
            }
        }
        playSearchSound()
        availability = .scanning
        torchMemory.started()
        giveVolumeWarning(volumeWarning)
        // A blind user holds the phone still for a while; the screen must not lock mid-scan.
        CameraScanner.keepScreenOn(true)
        #if canImport(MLKitBarcodeScanning)
        frameReader.setReading(true)
        #endif
        let session = self.session
        let requested = CACurrentMediaTime()
        firstFrameAwaitedSince = requested
        sessionQueue.async {
            let started = CACurrentMediaTime()
            let wasRunning = session.isRunning
            if !wasRunning { session.startRunning() }
            let done = CACurrentMediaTime()
            Diagnostics.log.notice("session start waited \((started - requested) * 1000, format: .fixed(precision: 0), privacy: .public) ms, took \((done - started) * 1000, format: .fixed(precision: 0), privacy: .public) ms, running=\(wasRunning, privacy: .public)")
        }
        // A second start before stop must not leave an older timer feeding frames.
        emptyFrameTimer?.invalidate()
        emptyFrameTimer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.feedEmptyFrameIfIdle() }
        }
    }

    private func configureIfNeeded() -> Bool {
        if configured { return true }
        #if canImport(MLKitBarcodeScanning)
        let output: AVCaptureOutput = videoOutput
        #else
        let output: AVCaptureOutput = metadataOutput
        #endif
        guard let camera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: camera),
              session.canAddInput(input),
              session.canAddOutput(output)
        else { return false }

        session.beginConfiguration()
        // No microphone: the capture session must not reconfigure the audio session the voice and
        // the tones share, which it waited on for 9 s after a return.
        session.automaticallyConfiguresApplicationAudioSession = CameraScanner.configuresAppAudioSession
        session.sessionPreset = .high
        session.addInput(input)
        session.addOutput(output)
        #if canImport(MLKitBarcodeScanning)
        hasStill = session.canAddOutput(photoOutput)
        if hasStill { session.addOutput(photoOutput) }
        #endif
        useFourThreeFormat(camera)
        #if canImport(MLKitBarcodeScanning)
        useLargestStill(camera)
        videoOutput.alwaysDiscardsLateVideoFrames = true
        videoOutput.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
        videoOutput.setSampleBufferDelegate(frameReader, queue: videoQueue)
        log.notice("detector mlkit")
        #else
        metadataOutput.setMetadataObjectsDelegate(self, queue: .main)
        let wanted = CameraScanner.barcodeTypes
        metadataOutput.metadataObjectTypes = metadataOutput.availableMetadataObjectTypes.filter { wanted.contains($0) }
        log.notice("detector avfoundation")
        #endif
        session.commitConfiguration()
        self.camera = camera
        hasTorch = camera.hasTorch && camera.isTorchModeSupported(.on)
        zoomPolicy = CameraScanner.makeZoomPolicy(maxRatio: Float(camera.maxAvailableVideoZoomFactor))
        configured = true
        return true
    }

    /// The still's settings. The torch, when on, stays as it is: a flash would turn it off and on.
    /// The shutter is silenced where iOS 18 allows it; where the law keeps it,
    /// asking for silence would make capturePhoto throw, so it is asked only when supported.
    /// Outside the ML Kit block so the simulator tests, built without ML Kit, can reach it.
    nonisolated static func stillSettings(flashOff: Bool, shutterSuppressionSupported: Bool) -> AVCapturePhotoSettings {
        let settings = AVCapturePhotoSettings()
        if flashOff { settings.flashMode = .off }
        settings.photoQualityPrioritization = .speed
        if #available(iOS 18.0, *), shutterSuppressionSupported {
            settings.isShutterSoundSuppressionEnabled = true
        }
        return settings
    }

    #if canImport(MLKitBarcodeScanning)
    /// The largest still the chosen format allows, logged so the device check shows whether the
    /// 4:3 analysis format caps it. Called inside the session configuration.
    private func useLargestStill(_ camera: AVCaptureDevice) {
        guard hasStill else {
            log.notice("still unavailable")
            return
        }
        let largest = camera.activeFormat.supportedMaxPhotoDimensions.max {
            Int($0.width) * Int($0.height) < Int($1.width) * Int($1.height)
        }
        if let largest { photoOutput.maxPhotoDimensions = largest }
        log.notice("still max \(largest?.width ?? 0, privacy: .public)x\(largest?.height ?? 0, privacy: .public)")
    }

    /// Takes a still on the session queue; its read comes back through `stillTaken`.
    private func captureStill(source: String) {
        guard hasStill, stillCapture == nil else { return }
        let generation = stillGeneration
        let capture = StillCapture { [weak self] picture in
            Task { @MainActor in self?.stillTaken(picture, generation: generation) }
        }
        stillCapture = capture
        log.notice("still requested src=\(source, privacy: .public)")
        let output = photoOutput
        let session = self.session
        sessionQueue.async {
            guard session.isRunning, output.connection(with: .video) != nil else {
                capture.finish(nil)
                return
            }
            var suppressionSupported = false
            if #available(iOS 18.0, *) { suppressionSupported = output.isShutterSoundSuppressionSupported }
            let settings = CameraScanner.stillSettings(flashOff: output.supportedFlashModes.contains(.off),
                                                       shutterSuppressionSupported: suppressionSupported)
            if output.maxPhotoDimensions.width > 0 { settings.maxPhotoDimensions = output.maxPhotoDimensions }
            output.capturePhoto(with: settings, delegate: capture)
        }
    }

    /// Reads the still off the main actor, at full size (`StillImageReader.read` would halve it).
    private func stillTaken(_ picture: CGImage?, generation: Int) {
        guard let picture else {
            if generation == stillGeneration { stillCapture = nil }
            log.notice("still failed")
            return
        }
        Task.detached(priority: .userInitiated) { [weak self] in
            let started = CACurrentMediaTime()
            let codes = StillImageReader.codes(in: picture)
            let millis = (CACurrentMediaTime() - started) * 1000
            Diagnostics.log.notice("still \(picture.width, privacy: .public)x\(picture.height, privacy: .public) read in \(millis, format: .fixed(precision: 0), privacy: .public) ms, \(codes.count, privacy: .public) codes")
            await self?.deliverStill(codes, generation: generation)
        }
    }

    /// A still's read ends the scan as a confirmed live read would: one code is read, several
    /// are offered as a list. A still from an earlier scan, or one that arrives after the scan
    /// ended, is dropped.
    private func deliverStill(_ codes: [DetectedCode], generation: Int) {
        // A still from an earlier scan must not free the slot of the current scan's still.
        if generation == stillGeneration { stillCapture = nil }
        guard generation == stillGeneration,
              availability == .scanning, !isStopped, !interrupted, lowBatteryMessage == nil else {
            log.notice("still dropped stale")
            return
        }
        let readable = codes.compactMap { CameraScanner.gathered($0) }
        guard !readable.isEmpty else { return }
        let now = CameraScanner.nowMillis()
        process(frame: DetectionFrame(box: lastSelectedBox, decoded: true, timestampMillis: now), now: now, type: "still")
        if readable.count == 1 {
            finishReading(readable[0])
        } else {
            showSeveral(readable)
        }
    }
    #endif

    /// Switches the camera to a 4:3 format, so it sees the sensor's full width as Android does, then logs the focus distance and the zoom Apple's advice would give, to decide on
    /// a starting zoom from an iPhone. Called inside the session configuration; the
    /// preset stays when no 4:3 format fits or the camera cannot be locked.
    private func useFourThreeFormat(_ camera: AVCaptureDevice) {
        if let index = CaptureFormat.pick(CaptureFormat.candidates(of: camera)) {
            do {
                try camera.lockForConfiguration()
                camera.activeFormat = camera.formats[index]
                camera.unlockForConfiguration()
            } catch {
                log.error("format lock failed: \(error.localizedDescription, privacy: .public)")
            }
        } else {
            log.notice("format no 4:3 match, keeping preset")
        }
        let format = camera.activeFormat
        let size = CMVideoFormatDescriptionGetDimensions(format.formatDescription)
        let longFov = format.videoFieldOfView
        let shortFov = CaptureFormat.shortSideFieldOfView(longSideDegrees: longFov, width: size.width, height: size.height)
        let focusZoom = CaptureFormat.focusZoom(minimumFocusDistanceMm: camera.minimumFocusDistance,
                                                fieldOfViewDegrees: shortFov, codeWidthMm: 20, fill: 0.2)
        log.notice("format \(size.width, privacy: .public)x\(size.height, privacy: .public) fov \(longFov, privacy: .public)/\(shortFov, privacy: .public) minFocus \(camera.minimumFocusDistance, privacy: .public)mm focusZoom \(focusZoom, privacy: .public)")
    }

    /// The torch a scan starts with: the hand choice of this visit, else the policy's.
    static func torchAtScanStart(userChoice: Bool?, policyStartsLit: Bool) -> Bool {
        userChoice ?? policyStartsLit
    }

    /// One frame's brightness: lights the torch once the frames stay dark, and says so.
    private func onLuma(_ mean: Int) {
        guard availability == .scanning, !isStopped, !interrupted, lowBatteryMessage == nil else { return }
        let now = CameraScanner.nowMillis()
        battery.update(BatteryReading.read())
        let lights = hasTorch && torchPolicy.onFrame(meanLuma: Int32(mean), nowMillis: now)
        lumaSeen = true
        guard lights else {
            // The policy kept the light off for a low battery: say so once, in a dialog.
            if hasTorch, torchPolicy.takeWithheldNotice() {
                tone.update(.silent)
                haptics.stop()
                hapticDriver.invalidate()
                speaker.stop()
                lowBatteryMessage = LowBattery.withheldMessage(battery.percent, dark: torchPolicy.withheldInDark)
                return
            }
            sayHeldOpeningHint(now: now)
            return
        }
        sayHeldOpeningHint(now: now)
        // Said only once the camera took it, as with the zoom notice.
        setTorch(true, reason: "auto_dark") { [weak self] lit in
            guard let self, lit, self.availability == .scanning else { return }
            let text = CoreWording.text(GuideKeys.shared.torchOn, language: self.language)
            self.lastPhrase = text
            self.speaker.speak(text, language: self.language, queued: true)
            self.logSpeech(text, box: nil, type: "torch")
            self.voiceGuide.onSpeech(nowMillis: CameraScanner.nowMillis())
        }
    }

    /// The hint held for the low-battery notice, once the notice can no longer open or the cap passed.
    private func sayHeldOpeningHint(now: Int64) {
        guard openingHintOwed, !holdsOpeningHint(now: now) else { return }
        log.notice("scan hint: released, the low-battery notice can no longer open")
        sayOpeningHint()
    }

    /// The person flipped the switch: applies it and ends automatic control for this visit.
    func toggleTorch(_ on: Bool) {
        torchPolicy.onUserToggle()
        userTorchChoice = on
        setTorch(on, reason: "user")
        if !on { lastPhrase = CameraScanner.phraseAfterTorchOff(lastPhrase, language: language) }
        updateTorchBatteryLine(lit: on)
    }

    /// The phrase shown once the torch is off: «Linterna encendida» would now be false, so it
    /// goes; any other phrase is still what the guidance last said.
    static func phraseAfterTorchOff(_ phrase: String, language: WordingLanguage) -> String {
        phrase == CoreWording.text(GuideKeys.shared.torchOn, language: language) ? "" : phrase
    }

    /// The single place the torch is set, logged with a fixed reason (Android's requestTorch).
    /// The switch follows at once; if the camera refuses, it goes back to what the camera
    /// reports, and `done` says whether the torch is now lit.
    private func setTorch(_ on: Bool, reason: String, done: @escaping @MainActor (Bool) -> Void = { _ in }) {
        guard let camera, hasTorch else {
            torchOn = false
            done(false)
            return
        }
        torchOn = on
        log.notice("torch requested=\(on, privacy: .public) reason=\(reason, privacy: .public)")
        sessionQueue.async {
            do {
                try camera.lockForConfiguration()
                camera.torchMode = on ? .on : .off
                camera.unlockForConfiguration()
            } catch {
                Diagnostics.log.error("torch lock failed: \(error.localizedDescription, privacy: .public)")
            }
            let lit = camera.torchMode == .on
            Task { @MainActor [weak self] in
                self?.torchOn = lit
                done(lit)
            }
        }
    }

    static func makeZoomPolicy(maxRatio: Float) -> ZoomPolicy {
        ZoomPolicy(maxRatio: max(maxRatio, 1), smallSide: 0.25, targetSide: 0.4, settleMillis: 1000, lostMillis: 3000)
    }

    /// Ramps the camera to `ratio`, or jumps there when `animated` is false (a new scan), then
    /// reports on the main actor whether the camera took it.
    private func setZoom(_ ratio: Float, animated: Bool, done: @escaping @MainActor (Bool) -> Void = { _ in }) {
        guard let camera else {
            done(false)
            return
        }
        sessionQueue.async {
            let applied: Bool
            do {
                try camera.lockForConfiguration()
                let factor = min(max(CGFloat(ratio), 1), camera.maxAvailableVideoZoomFactor)
                if animated {
                    camera.ramp(toVideoZoomFactor: factor, withRate: 4)
                } else {
                    camera.cancelVideoZoomRamp()
                    camera.videoZoomFactor = factor
                }
                camera.unlockForConfiguration()
                applied = true
            } catch {
                Diagnostics.log.error("zoom lock failed: \(error.localizedDescription, privacy: .public)")
                applied = false
            }
            Task { @MainActor in done(applied) }
        }
    }

    /// Applies a policy step and says it, as Android's ScanActivity.announceZoom does, but only
    /// once the camera took it. If it did not, the policy goes back to 1x, so it never reads
    /// boxes as zoomed or tells the person about a zoom that did not happen.
    private func apply(_ step: ZoomStep) {
        setZoom(step.ratio, animated: true) { [weak self] applied in
            guard let self, self.availability == .scanning else { return }
            guard applied else {
                self.zoomPolicy.reset()
                self.setZoom(1, animated: false)
                return
            }
            self.log.notice("zoom \(step.ratio, privacy: .public)")
            let key = step.change == .zoomIn ? NoticeKeys.shared.zoomIn : NoticeKeys.shared.zoomNormal
            let text = CoreWording.text(key, language: self.language)
            self.hint = text
            // VoiceOver drops it while it reads the screen, so it is posted until said.
            self.speaker.noticeUntilSaid(text, language: self.language)
            self.voiceGuide.onSpeech(nowMillis: CameraScanner.nowMillis())
        }
    }

    private func resetGuidance() {
        selector.reset()
        stateMachine.reset()
        announcer.reset()
        cueSmoother.reset()
        voiceGuide.reset()
        noCodeHint.reset()
        stillPolicy.reset()
        stillGeneration += 1
        #if canImport(MLKitBarcodeScanning)
        stillCapture = nil
        #endif
        lastSelectedBox = nil
        frameDecider.reset()
        zoomPolicy.reset()
        setZoom(1, animated: false)
        lastState = .searching
        lastPhrase = ""
        hint = ""
        result = ""
        announcedResult = ""
        offersLookupSettings = false
        leaflet = nil
        labelState = .none
        currentRead = nil
        severalChoices = []
        cancelLookup()
        details = []
        searchStartedMillis = CameraScanner.nowMillis()
        lastDetectionMillis = 0
    }

    private func showNotice(_ notice: Availability) {
        availability = notice
        let key: PhraseKey
        switch notice {
        case .denied: key = NoticeKeys.shared.cameraPermissionDenied
        case .failed: key = PackageTextKeys.shared.cameraError
        case .noCamera: key = NoticeKeys.shared.noCamera
        case .unknown, .requesting, .scanning, .read:
            assertionFailure("not a notice: \(notice)")
            return
        }
        let text = CoreWording.text(key, language: language)
        lastPhrase = text
        // VoiceOver reads a notice shown on arrival when it takes focus; speaking it too was heard
        // twice on an iPhone. A failure mid-scan gets no new focus, so it is said.
        if notice == .failed || !UIAccessibility.isVoiceOverRunning {
            speaker.speak(text, language: language)
        }
    }

    // MARK: Per-frame guidance

    /// Android's VolumeNotice warning: low is said, zero vibrates when vibration is on;
    /// nothing while the scan is over or the low-battery dialog is up, as Android's.
    private func giveVolumeWarning(_ warning: (action: VolumeWarning.Action, text: String)?) {
        guard let warning, availability == .scanning, !isStopped, lowBatteryMessage == nil else { return }
        sayOrVibrate(warning)
    }

    /// The same line and warning on the image, clipboard and share screens, which never start the
    /// camera. The volume is only right in an active audio session.
    func checkVolumeWithoutCamera() {
        AudioSessionSetup.activate()
        if let warning = volumeNotice.check() { sayOrVibrate(warning) }
    }

    private func sayOrVibrate(_ warning: (action: VolumeWarning.Action, text: String)) {
        switch warning.action {
        case .speak:
            speaker.noticeUntilSaid(warning.text, language: language)
            logSpeech(warning.text, box: nil, type: "volume")
        case .vibrate:
            guard channels.haptics else { return }
            haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1, tuning: CameraScanner.hapticTuning))
            Diagnostics.log.notice("volume zero: vibrated")
        }
    }

    /// Android's updateTorchBatteryLine: shown and said once while a hand-lit torch runs on a low
    /// battery; hidden otherwise.
    private func updateTorchBatteryLine(lit: Bool) {
        let reading = BatteryReading.read()
        battery.update(reading)
        guard lit, let reading, reading.isLow else {
            torchBatteryLine = nil
            return
        }
        let line = LowBattery.torchLine(reading.levelPercent, language: language)
        if torchBatteryLine == nil { speaker.speakAfterControl(line, language: language) }
        torchBatteryLine = line
    }

    private func handle(codes: [DetectedCode]) {
        // A frame already queued when the scan ended must not restart anything; the search
        // also waits behind the low-battery dialog.
        guard searchRuns else { return }
        if let since = firstFrameAwaitedSince {
            firstFrameAwaitedSince = nil
            log.notice("first frame \((CACurrentMediaTime() - since) * 1000, format: .fixed(precision: 0), privacy: .public) ms after start")
        }
        let now = CameraScanner.nowMillis()
        let rotation = CameraScanner.uprightRotationDegrees()
        let boxes = codes.map { CameraScanner.uprightBox($0.bounds, rotationDegrees: rotation) }
        let index = selector.select(boxes: boxes).map { Int($0.int32Value) }
        let selected = index.map { boxes[$0] }
        if selected != nil { lastDetectionMillis = now }

        // As Android's CodeScanner: every code actually read goes to the FrameDecider, which
        // ends the scan only once one repeats (or a gathering window closes); the guidance
        // target counts only when it was read.
        let reads = codes.map { CameraScanner.gathered($0) }
        let readable = reads.compactMap { $0 }
        let target = index.flatMap { reads[$0] }
        if selected != nil { lastSelectedBox = selected }
        // A code seen and not read for a while gets a high-resolution still.
        // Only while a still can start, so a skipped one does not use up the policy's slot.
        #if canImport(MLKitBarcodeScanning)
        let stillCanStart = hasStill && stillCapture == nil
        #else
        let stillCanStart = false
        #endif
        let seenUnread = selected != nil && target == nil && stillCanStart
        if stillPolicy.onFrame(seenUnread: seenUnread, nowMillis: now) {
            #if canImport(MLKitBarcodeScanning)
            captureStill(source: index.map { codes[$0].type } ?? "none")
            #endif
        }
        let decision = frameDecider.onFrame(readable: readable, target: target, nowMillis: now)
        var delivered: GatheredCode?
        if let single = decision as? FrameDeciderDecisionSingle<GatheredCode> {
            delivered = single.barcode
        } else if let several = decision as? FrameDeciderDecisionSeveral<GatheredCode> {
            // Kotlin/Native exports this list without its element type.
            severalRead = several.barcodes.compactMap { $0 as? GatheredCode }
            // One code left after the casts is read as the only one, as before the list existed.
            if severalRead.count == 1 { delivered = severalRead.first }
            log.notice("several codes: \(self.severalRead.count, privacy: .public)")
        }

        let decided = delivered != nil || severalRead.count > 1
        process(frame: DetectionFrame(box: selected, decoded: decided, timestampMillis: now), now: now,
                type: index.map { codes[$0].type })
        if let delivered {
            finishReading(delivered)
        } else if severalRead.count > 1 {
            showSeveral(severalRead)
        }
        severalRead = []
    }

    /// The core identity of a code the detector read, or nil when it carries no text. The
    /// format is stored as the core `BarcodeFormat` ordinal, so `finishReading` gets it back.
    static func gathered(_ code: DetectedCode) -> GatheredCode? {
        guard let value = code.value, !value.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
        let (format, text) = code.format.map { ($0, value) } ?? coreFormat(type: code.type, value: value)
        guard format != .unknown else { return nil }
        return GatheredCode(format: format.ordinal, value: text)
    }

    /// AVFoundation's code type as the core format. AVFoundation reports a UPC-A as an EAN-13
    /// with a leading zero, where ML Kit reports UPC-A with 12 digits, so that zero is dropped to
    /// read like Android.
    static func coreFormat(type: String, value: String) -> (BarcodeFormat, String) {
        switch AVMetadataObject.ObjectType(rawValue: type) {
        case .qr: return (.qrCode, value)
        case .ean13:
            if value.count == 13, value.hasPrefix("0") { return (.upcA, String(value.dropFirst())) }
            return (.ean13, value)
        case .ean8: return (.ean8, value)
        case .upce: return (.upcE, value)
        case .code39, .code39Mod43: return (.code39, value)
        case .code93: return (.code93, value)
        case .code128: return (.code128, value)
        case .codabar: return (.codabar, value)
        case .itf14, .interleaved2of5: return (.itf, value)
        case .dataMatrix: return (.dataMatrix, value)
        case .pdf417: return (.pdf417, value)
        case .aztec: return (.aztec, value)
        case .gs1DataBar, .gs1DataBarLimited: return (.gs1Databar, value)
        case .gs1DataBarExpanded: return (.gs1DatabarExpanded, value)
        default: return (.unknown, value)
        }
    }

    /// The read ends the scan: the camera stops, «Scanned» was already said by the announcer on
    /// this same frame, and the result sentence follows it, built by the core as on Android.
    /// Several codes read in one decision, waiting for showSeveral.
    private var severalRead: [GatheredCode] = []

    /// The codes to choose from; empty unless several were read at once.
    @Published private(set) var severalChoices: [SeveralCodes.Choice] = []

    /// Android's showSeveral: the camera stops, the count is the outcome text, said by the app
    /// voice or read by VoiceOver's focus, and each code becomes a button.
    private func showSeveral(_ codes: [GatheredCode]) {
        stopCamera()
        availability = .read
        hint = ""
        details = []
        currentRead = nil
        severalChoices = SeveralCodes.choices(codes, language: language, today: CameraScanner.today())
            .map { choice in
                // A document's list says the place first, as Android's «Página 3: …»,
                // «Diapositiva 3: …» or «Imagen 3: …».
                guard let located = documentCode(of: choice.code) else { return choice }
                let label: String
                if let sheet = located.sheet {
                    // A spreadsheet's «Hoja Ventas, celda B3: …».
                    label = DocumentReads.entryLabel(sheet, description: choice.description)
                } else {
                    label = String(format: NSLocalizedString(DocumentReads.entryKey(documentPlace), comment: ""),
                                   located.page, choice.description)
                }
                return SeveralCodes.Choice(code: choice.code, description: label)
            }
        result = [SeveralCodes.message(count: codes.count, language: language), documentNotes]
            .compactMap { $0 }.joined(separator: " ")
        announcedResult = result
        if CameraScanner.speaksResult(voiceOverRunning: UIAccessibility.isVoiceOverRunning) {
            speaker.speak(withSharedNote(result), language: language, queued: true)
        }
    }

    /// «Guardar» in the name sheet: saves the name and returns the refusal to show, or nil.
    /// Once saved, the result names it, «Nombre guardado» is said and shown, and only that is said,
    /// as Android's onNameChanged.
    func saveName(_ name: String) -> String? {
        switch NameEdit.save(name, content: currentRead?.content, store: PersonalLabelStore(), language: language) {
        case .refused(let refusal):
            return refusal
        case .saved(let saved, let confirmation):
            // NameEdit.save refuses without a read, so one is here.
            guard let read = currentRead else { return nil }
            labelState = .saved(saved)
            apply(LookupPresentation.of(.result(ProductLookupResultPersonalLabel(name: saved)), read: read),
                  speaksAnswer: false)
            confirm(confirmation)
            return nil
        }
    }

    /// «Borrar» in the delete confirmation: forgets the name, says «Nombre borrado», and looks the
    /// code up again, as Android does.
    func deleteName() {
        guard let read = currentRead,
              let outcome = NameEdit.delete(content: read.content, store: PersonalLabelStore(), language: language)
        else { return }
        switch outcome {
        case .failed(let message):
            confirm(message)
        case .deleted(let message):
            labelState = .none
            confirm(message)
            startLookup(read, resultAnnounced: true)
        }
    }

    /// A confirmation said after the control's feedback and shown under the result.
    private func confirm(_ text: String) {
        hint = text
        speaker.speakAfterControl(text, language: language)
    }

    /// Android's pickSeveral: the chosen code, with the read vibration, as the only one read.
    func pick(_ choice: SeveralCodes.Choice) {
        // A second tap before the list disappears must not read the code twice.
        guard !severalChoices.isEmpty else { return }
        severalChoices = []
        announcedResult = ""
        // The list already said it.
        sharedNote = nil
        if channels.haptics {
            haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1, tuning: hapticTuning))
        }
        finishReading(choice.code)
    }

    private static func today() -> Gs1Date {
        let parts = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: Date())
        return Gs1Date(year: Int32(parts.year ?? 2026), month: Int32(parts.month ?? 1), day: Int32(parts.day ?? 1))
    }

    private func finishReading(_ code: GatheredCode) {
        let format = CameraScanner.readFormats.first { $0.ordinal == code.format } ?? .unknown
        let calendar = Calendar(identifier: .gregorian)
        let today = calendar.dateComponents([.year, .month, .day], from: Date())
        let read = ReadResult.of(
            raw: code.value, format: format, language: language,
            today: Gs1Date(year: Int32(today.year ?? 2026), month: Int32(today.month ?? 1), day: Int32(today.day ?? 1))
        )
        let sentence = read.sentence
        stopCamera()
        availability = .read
        hint = ""
        readCode = code
        details = read.details + documentLines(for: code)
        result = sentence
        log.notice("read \(format.name, privacy: .public) after \(CameraScanner.nowMillis() - self.searchStartedMillis, privacy: .public) ms")
        currentRead = read
        startLookup(read, resultAnnounced: false)
    }

    // MARK: product lookup

    private var currentRead: ReadResult? {
        didSet { wifiJoined = nil }
    }
    /// «Conectado a Casa.» once the iPhone is on the scanned network: the screen shows it in the
    /// place of «Conectarse» until another read or a new scan.
    @Published private(set) var wifiJoined: String?
    /// What the shown result read, for the payment notice and «Copiar».
    var resultContent: ScannedContent? { currentRead?.content }
    /// The code as read, only for the Wi-Fi password, which is read from it on request.
    var resultRaw: String? { currentRead?.raw }

    /// «Copiar», as Android's copyResult: the sentence, the payment notice and the details
    /// go to the clipboard, and «Copiado al portapapeles.» is said and shown under the result.
    func copyResult() {
        guard let read = currentRead, !result.isEmpty else { return }
        let text = ResultCopy.text(sentence: result, details: details, content: read.content,
                                   language: language, wording: read.wording, raw: read.raw)
        ResultCopy.copy(text, sensitive: ResultCopy.isSensitive(read.content))
        announceCopied()
    }

    /// «Copiado al portapapeles.», said after the control's feedback and shown under the result;
    /// also after «Copiar contraseña».
    func announceCopied() {
        let confirmation = CoreWording.text(OutcomeKeys.shared.copiedToClipboard, language: language)
        hint = confirmation
        speaker.speakAfterControl(confirmation, language: language)
    }

    /// «Conectarse»: iOS asks. Once connected, the outcome takes
    /// the button's place; any other is shown under the result, and the button stays to try again.
    func joinWifi(_ system: WifiSystem) {
        guard wifiTask == nil, let read = currentRead, let wifi = read.content as? ScannedContentWifi else { return }
        speaker.stop()
        detailsSpeaking = false
        hint = ""
        wifiTask = Task { @MainActor [weak self] in
            let outcome = await WifiJoin.join(wifi, raw: read.raw, system: system,
                                              wait: { try? await Task.sleep(nanoseconds: 1_000_000_000) },
                                              connecting: {
                                                  let text = WifiJoin.connectingMessage(wifi)
                                                  self?.wifiConnecting = text
                                                  self?.showWifiNotice(text)
                                              })
            guard !Task.isCancelled, let self else { return }
            self.wifiTask = nil
            self.wifiConnecting = nil
            let text = WifiJoin.message(outcome, wifi: wifi, language: self.language)
            guard outcome.isJoined else {
                self.showWifiNotice(text)
                return
            }
            self.hint = ""
            self.wifiJoined = text
            // With VoiceOver the screen moves its focus to the text, which reads it.
            if UIAccessibility.isVoiceOverRunning {
                self.speaker.stop()
            } else {
                self.speaker.speak(text, language: self.language, queued: true)
            }
        }
    }

    /// Says the connection when VoiceOver's focus did not reach its text, so it is never missed.
    func sayWifiJoined() {
        if let wifiJoined { speaker.noticeUntilSaid(wifiJoined, language: language) }
    }

    /// Joining in progress; a second tap waits for it, and leaving the result drops its outcome.
    private var wifiTask: Task<Void, Never>?
    /// «Conectando con…» while it is shown; it goes when the join is dropped.
    private var wifiConnecting: String?

    /// Shown and said, posted again until VoiceOver says it since iOS's dialog has just closed.
    private func showWifiNotice(_ text: String) {
        hint = text
        speaker.noticeUntilSaid(text, language: language)
    }

    private func cancelWifiJoin() {
        wifiTask?.cancel()
        wifiTask = nil
        if let wifiConnecting, hint == wifiConnecting { hint = "" }
        wifiConnecting = nil
    }

    private var lookupTask: Task<Void, Never>?
    private var releaseTask: Task<Void, Never>?
    private var lookupToken = 0
    /// Whether the lookup of the current result has answered; one stopped early is asked again.
    private var lookupAnswered = true
    private lazy var productLookup = ProductLookup.live(client: ProductLookupClient(
        transport: URLSessionLookupTransport(proxyHost: Gs1ProxySettings.app?.host),
        userAgent: OpenFoodFacts.userAgent(version: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String),
        isOnline: { Connectivity.shared.isOnline },
        gs1Proxy: Gs1ProxySettings.app))

    /// Android's maybeStartProductLookup with holdAnnouncement: a code that may get an answer
    /// waits up to 2 s for it before the sentence is said, so a known name is said in place of the
    /// number; any other code is said at once.
    private func startLookup(_ read: ReadResult, resultAnnounced: Bool) {
        cancelLookup()
        lookupToken += 1
        let token = lookupToken
        guard ProductLookup.mayAnswer(read.content) else {
            if !resultAnnounced { releaseResult() }
            return
        }
        lookupAnswered = false
        if !resultAnnounced {
            releaseTask = Task { @MainActor [weak self] in
                try? await Task.sleep(nanoseconds: ProductLookup.announceWaitNanos)
                guard !Task.isCancelled, let self, self.lookupToken == token else { return }
                self.releaseResult()
            }
        }
        let enabled = LookupSettingsStore().isEnabled
        let preferLocalizedName = language == .spanish
        let lookup = productLookup
        lookupTask = Task { @MainActor [weak self] in
            let outcome = await lookup.lookUp(read.content, preferLocalizedName: preferLocalizedName, enabled: enabled)
            guard !Task.isCancelled, let self, self.lookupToken == token else { return }
            self.labelState = LabelState.of(outcome, key: PersonalLabelStore.key(for: read.content))
            self.apply(LookupPresentation.of(outcome, read: read))
        }
    }

    /// Android's onLookupAnswer: before the sentence was said, a name goes into it and anything
    /// else is said after it; once said, the line changes and the answer is said after it.
    private func apply(_ shown: LookupPresentation, speaksAnswer: Bool = true) {
        lookupAnswered = true
        details = shown.details + (readCode.map(documentLines(for:)) ?? [])
        leaflet = shown.leaflet
        offersLookupSettings = shown.offersLookupSettings
        result = shown.sentence
        let wasAnnounced = !announcedResult.isEmpty
        if !wasAnnounced {
            releaseTask?.cancel()
            releaseResult()
        }
        guard speaksAnswer, let spoken = shown.spoken, wasAnnounced || !shown.hasName else { return }
        // With VoiceOver the sentence is read once the focus lands on it; the answer waits for it.
        if !wasAnnounced, UIAccessibility.isVoiceOverRunning {
            pendingLookupSpeech = spoken
        } else {
            speaker.speak(spoken, language: language, queued: true)
        }
    }

    /// The lookup answer waiting for VoiceOver to read the focused result.
    private var pendingLookupSpeech: String?

    /// ScanView calls this once VoiceOver's focus is on the result: the lookup answer, then the
    /// details when «Leer los detalles después del resultado» is on, each queued.
    func afterResultFocused() {
        Diagnostics.log.notice("result focused, details after result=\(DetailsReadingStore().isEnabled, privacy: .public) lines=\(self.details.count, privacy: .public)")
        let lookup = pendingLookupSpeech
        pendingLookupSpeech = nil
        // One announcement, posted again until said; a second post would drop the first.
        guard let text = CameraScanner.speechAfterResult(lookup: lookup, details: details,
                                                         detailsEnabled: DetailsReadingStore().isEnabled) else { return }
        speaker.speakUntilSaid(text, language: language) { [weak self] in
            self?.detailsSpeaking = false
        }
    }

    /// What follows the focused result: the lookup answer, then the details when they are read
    /// after the result; nil when there is nothing to say.
    nonisolated static func speechAfterResult(lookup: String?, details: [String], detailsEnabled: Bool) -> String? {
        let detailsText = readsDetailsAfterResult(enabled: detailsEnabled, details: details)
            ? ResultDetails.spokenText(details) : nil
        let parts = [lookup, detailsText].compactMap { $0 }
        return parts.isEmpty ? nil : parts.joined(separator: " ")
    }

    /// Whether ScanView says the result first and moves the focus after: with VoiceOver and
    /// «Leer los detalles después del resultado» on, since VoiceOver holds or drops the details
    /// while it reads the focused result.
    var announcesBeforeFocus: Bool {
        CameraScanner.announcesBeforeFocus(voiceOverRunning: UIAccessibility.isVoiceOverRunning,
                                           detailsEnabled: DetailsReadingStore().isEnabled, details: details)
    }

    nonisolated static func announcesBeforeFocus(voiceOverRunning: Bool, detailsEnabled: Bool, details: [String]) -> Bool {
        voiceOverRunning && readsDetailsAfterResult(enabled: detailsEnabled, details: details)
    }

    /// The result, the lookup answer and the details as one announcement, in that order.
    nonisolated static func speechBeforeFocus(sentence: String, lookup: String?, details: [String]) -> String {
        [sentence, lookup, ResultDetails.spokenText(details)]
            .compactMap { $0 }
            .filter { !$0.isEmpty }
            .joined(separator: " ")
    }

    /// The latest the focus waits: VoiceOver's reposts giving up, plus a tenth of a second
    /// per character, so an announcement VoiceOver held without finishing never keeps it away.
    nonisolated static func focusFallback(for text: String) -> TimeInterval {
        PackageTextChoice.readingFallback + Double(text.count) / 10
    }

    /// Counts the waits for the focus, so a stopped one (a sheet, a new scan) never moves it.
    private var focusWait = 0

    /// Says the result and its details with VoiceOver, then calls `focus` once, when it was
    /// said or given up, or at the fallback. A sheet or a new scan in between cancels it.
    func announceResultBeforeFocus(then focus: @escaping @MainActor () -> Void) {
        focusWait += 1
        let wait = focusWait
        let lookup = pendingLookupSpeech
        pendingLookupSpeech = nil
        let sentence = withSharedNote(
            ResultNoticesKt.withPaymentNotice(language: language, text: result, content: currentRead?.content))
        let text = CameraScanner.speechBeforeFocus(sentence: sentence, lookup: lookup, details: details)
        Diagnostics.log.notice("result announced before focus, len=\(text.count, privacy: .public) lines=\(self.details.count, privacy: .public)")
        let moveFocus: @MainActor () -> Void = { [weak self] in
            guard let self, self.focusWait == wait else { return }
            self.focusWait += 1
            Diagnostics.log.notice("result focus after announcement")
            focus()
        }
        speaker.noticeUntilSaid(text, language: language, onEnd: moveFocus)
        DispatchQueue.main.asyncAfter(deadline: .now() + CameraScanner.focusFallback(for: text)) {
            Task { @MainActor in moveFocus() }
        }
    }

    /// A sheet opening over the result stops what is still pending, so it is not said over
    /// the sheet and does not drop that screen's own announcements.
    func quietBeforeSheet() {
        focusWait += 1
        speaker.stop()
        detailsSpeaking = false
    }

    /// Says the result: the app voice without VoiceOver; with it, ScanView moves the focus there.
    private func releaseResult() {
        guard announcedResult.isEmpty, !result.isEmpty else { return }
        announcedResult = result
        // Queued after «Scanned», in the app's voice. With VoiceOver on, ScanView moves its focus
        // to the result, which reads it; announcing it as well would read it twice.
        if CameraScanner.speaksResult(voiceOverRunning: UIAccessibility.isVoiceOverRunning) {
            // The payment notice is said with the sentence, as it is shown.
            speaker.speak(withSharedNote(ResultNoticesKt.withPaymentNotice(language: language, text: result,
                                                                           content: currentRead?.content)),
                          language: language, queued: true)
            // With VoiceOver, ScanView asks for the details once its focus has read the result.
            readDetailsAfterResult()
        }
    }

    private func cancelLookup() {
        lookupTask?.cancel()
        releaseTask?.cancel()
        pendingLookupSpeech = nil
    }

    /// Back from «Configuración» with a result kept: says it if it was still waiting, and looks it
    /// up again when lookup was just turned on, as Android's return from the shortcut.
    func resumeResultAfterSettings() {
        guard availability == .read, let read = currentRead else { return }
        if announcedResult.isEmpty { releaseResult() }
        if !lookupAnswered || (offersLookupSettings && LookupSettingsStore().isEnabled) {
            offersLookupSettings = false
            startLookup(read, resultAnnounced: true)
        }
    }

    /// The details after the result, when «Leer los detalles después del resultado» is on.
    /// Queued behind the result in both voices, as Android's readDetails(automatic = true); the
    /// app voice's reading turns «Leer detalles» into «Detener lectura» until it ends.
    func readDetailsAfterResult() {
        guard CameraScanner.readsDetailsAfterResult(enabled: DetailsReadingStore().isEnabled, details: details) else {
            return
        }
        let text = ResultDetails.spokenText(details)
        // VoiceOver drops the details while it reads the focused result, so they are posted
        // again until said; the app voice turns «Leer detalles» into «Detener lectura».
        if !UIAccessibility.isVoiceOverRunning { detailsSpeaking = true }
        speaker.speakUntilSaid(text, language: language) { [weak self] in
            self?.detailsSpeaking = false
        }
    }

    nonisolated static func readsDetailsAfterResult(enabled: Bool, details: [String]) -> Bool {
        enabled && !details.isEmpty
    }

    /// «Leer detalles», as Android's `readDetails`; how it reads is DetailsReading's choice.
    func readDetails() {
        let text = ResultDetails.spokenText(details)
        guard !text.isEmpty else { return }
        switch DetailsReading.of(voiceOverRunning: UIAccessibility.isVoiceOverRunning, speaking: detailsSpeaking) {
        case .announceAfterControl:
            speaker.speakAfterControl(text, language: language)
        case .stop:
            speaker.stop()
            detailsSpeaking = false
        case .readAloud:
            detailsSpeaking = true
            speaker.readAloud(text, language: language) { [weak self] in
                self?.detailsSpeaking = false
            }
        }
    }

    /// Whether the app says `event`. «Escaneado» alone only without VoiceOver: with it, the
    /// focus reads the result line «Escaneado: <result>.» as one element.
    static func speaksEvent(_ event: SpeechEvent, voiceOverRunning: Bool) -> Bool {
        event != .codeDecoded || !voiceOverRunning
    }

    /// The phrase line above the content: empty once a code is read, since the result line says
    /// «Escaneado» and an older direction would sit above it.
    static func phraseShown(for event: SpeechEvent, text: String) -> String {
        event == .codeDecoded ? "" : text
    }

    /// Whether the app itself says the result: only without VoiceOver, whose focus reads it.
    static func speaksResult(voiceOverRunning: Bool) -> Bool { !voiceOverRunning }

    /// Starts a new scan from the result, like Android's «Escanear de nuevo».
    func scanAgain() {
        clearResult()
        beginScanning()
    }

    /// The result and everything said about it goes, as before a new scan or a new image.
    private func clearResult() {
        speaker.stop()
        readCode = nil
        sharedNote = nil
        resultImage = nil
        cancelWifiJoin()
        documentCodes = []
        documentNotes = nil
        documentInProgress = false
        detailsSpeaking = false
        cancelLookup()
        currentRead = nil
        severalChoices = []
        announcedResult = ""
        offersLookupSettings = false
        leaflet = nil
        labelState = .none
        result = ""
        details = []
    }

    /// A picked image: «Leyendo la imagen…» is shown and said
    /// while it is read. The camera never starts for an image.
    /// [sharedImages] is how many images another app shared, for the note on this one's outcome.
    func showImageReading(sharedImages: Int = 1) {
        clearResult()
        sharedNote = SharedInput.note(images: sharedImages, language: language)
        availability = .unknown
        hint = ""
        lastPhrase = ImageReads.readingMessage(language: language)
        speaker.speakAfterControl(lastPhrase, language: language)
    }

    /// The image the result was read from, in memory only and gone with that result; nil for the
    /// camera and for a document, whose page image is not kept, as on Android.
    private(set) var resultImage: Data?

    /// «Se compartieron 3 imágenes; se leyó la primera.» on the first outcome of a share, as
    /// Android's pendingSharedCountPrefix; nil for any other read.
    @Published private(set) var sharedNote: String?

    /// [text] after that note, as it is shown and said. `result` stays without it, so «Copiar»,
    /// the name and the home screen keep only what was read.
    func withSharedNote(_ text: String) -> String {
        guard let sharedNote else { return text }
        return CoreWording.text(ImageOutcomeKeys.shared.sharedJoin, strings: [sharedNote, text], language: language)
    }

    /// What the image held: the same result as the camera, the list to choose from, or why there
    /// is no code, shown and said.
    /// [image] is kept while its result shows, so «Escanear el texto del producto» reads it.
    func showImageOutcome(_ outcome: ImageReads.Outcome, image: Data? = nil) {
        lastPhrase = ""
        switch outcome {
        case .one, .several: resultImage = image
        case .none, .openFailed: resultImage = nil
        }
        switch outcome {
        case .one(let code):
            finishReading(code)
        case .several(let codes):
            showSeveral(codes)
        case .none, .openFailed:
            let text = withSharedNote(ImageReads.message(outcome, language: language) ?? "")
            lastPhrase = text
            // With VoiceOver the screen moves its focus to this sentence, which reads it; an
            // announcement as well would say it twice. Without VoiceOver the app voice says it.
            if !UIAccessibility.isVoiceOverRunning {
                speaker.speakAfterControl(text, language: language)
            }
        }
    }

    // MARK: PDF

    /// The code shown as the result, to keep its page line when a lookup rebuilds the details.
    private var readCode: GatheredCode?
    /// A PDF's codes with their pages and its limit and skipped notes; empty otherwise.
    private var documentCodes: [PageCode] = []
    private var documentNotes: String?
    /// True from «Abriendo el documento…» until the outcome, so a late page update is dropped.
    private var documentInProgress = false
    /// What the document read is made of: a PDF's pages, a presentation's slides or the images
    /// of another Office document.
    private var documentPlace: DocumentPlace = .page

    private func documentCode(of code: GatheredCode) -> PageCode? {
        documentCodes.first { $0.code == code }
    }

    /// «Encontrado en la página N», or a spreadsheet's «Encontrado en la hoja Ventas, celda B3», and the notes, after the result's own details, as Android.
    private func documentLines(for code: GatheredCode) -> [String] {
        guard let located = documentCode(of: code) else { return [] }
        let found = located.sheet.map { DocumentReads.foundText(sheet: $0, language: language) }
            ?? DocumentReads.foundText(page: located.page, place: documentPlace, language: language)
        return [found] + [documentNotes].compactMap { $0 }
    }

    /// «Abriendo el documento…», shown and said before the first page, slide or image.
    func showDocumentReading(place: DocumentPlace = .page) {
        clearResult()
        documentPlace = place
        availability = .unknown
        hint = ""
        documentInProgress = true
        lastPhrase = DocumentReads.openingMessage(language: language)
        speaker.speakAfterControl(lastPhrase, language: language)
    }

    /// «Leyendo página N de M» (or diapositiva, or imagen), shown and said, each replacing the one before.
    func showDocumentProgress(page: Int, total: Int) {
        guard documentInProgress else { return }
        lastPhrase = DocumentReads.progressText(page: page, total: total, place: documentPlace, language: language)
        speaker.sayProgress(lastPhrase, language: language)
    }

    /// What the PDF held: the result with its page, the list with each page, or why there is no
    /// code, with the limit and skipped notes. Without a code the sentence is focused by the
    /// screen with VoiceOver, so it is said only by the app voice.
    func showDocumentOutcome(_ result: Result<DocumentScan, DocumentFailure>) {
        documentInProgress = false
        lastPhrase = ""
        if case .success(let scan) = result {
            documentNotes = DocumentReads.notes(scan, language: language)
        }
        switch DocumentReads.outcome(result) {
        case .one(let located):
            documentCodes = [located]
            finishReading(located.code)
        case .several(let located):
            documentCodes = located
            showSeveral(located.map(\.code))
        case .failed(let failure):
            sayWithoutCode(DocumentReads.failureMessage(failure, language: language))
        case .none:
            guard case .success(let scan) = result else { return }
            sayWithoutCode([DocumentReads.noCodeMessage(scan, language: language), documentNotes]
                .compactMap { $0 }.joined(separator: " "))
        }
    }

    /// «Lectura cancelada.»: the read stopped and the two choices come back.
    func showDocumentCancelled() {
        clearResult()
        availability = .unknown
        hint = ""
        sayWithoutCode(CoreWording.text(ImageOutcomeKeys.shared.cancelled, language: language))
    }

    private func sayWithoutCode(_ text: String) {
        lastPhrase = text
        if !UIAccessibility.isVoiceOverRunning {
            speaker.speakAfterControl(text, language: language)
        }
    }

    /// «No hay ninguna imagen en el portapapeles.», as Android's
    /// readFromClipboard: over a result it shows under it and is said, and the result stays;
    /// otherwise it takes the result's place, focused by the screen with VoiceOver.
    func showNoClipboardImage() {
        let text = CoreWording.text(ImageOutcomeKeys.shared.noClipboardImage, language: language)
        guard result.isEmpty else {
            hint = text
            speaker.sayProgress(text, language: language)
            return
        }
        clearResult()
        availability = .unknown
        hint = ""
        sayWithoutCode(text)
    }

    /// «Elegir otra imagen o archivo»: the result goes and the two choices come back.
    func clearImageResult() {
        clearResult()
        availability = .unknown
        hint = ""
        lastPhrase = ""
    }

    /// Whether the search may play: scanning, not stopped or interrupted, and no low-battery
    /// notice open (the idle frames kept vibrating and guiding behind it).
    nonisolated static func searchRuns(availability: Availability, stopped: Bool, interrupted: Bool,
                                       noticeOpen: Bool) -> Bool {
        availability == .scanning && !stopped && !interrupted && !noticeOpen
    }

    private var searchRuns: Bool {
        CameraScanner.searchRuns(availability: availability, stopped: isStopped, interrupted: interrupted,
                                 noticeOpen: lowBatteryMessage != nil)
    }

    private func feedEmptyFrameIfIdle() {
        guard searchRuns else { return }
        let now = CameraScanner.nowMillis()
        guard now - lastDetectionMillis >= 150 else { return }
        process(frame: DetectionFrame(box: nil, decoded: false, timestampMillis: now), now: now, type: nil)
    }

    private func process(frame: DetectionFrame, now: Int64, type: String?) {
        let state = stateMachine.onFrame(frame: frame)
        logTransition(to: state, box: frame.box, now: now, type: type)
        if noCodeHint.onState(state: state, nowMillis: now) {
            let text = CoreWording.text(NoticeKeys.shared.noCodeYet, language: language)
            hint = text
            // VoiceOver dropped it while it read the screen, so it is posted until said.
            speaker.noticeUntilSaid(text, language: language)
            logSpeech(text, box: frame.box, type: type)
            voiceGuide.onSpeech(nowMillis: now)
        }
        // A later sighting is a new one, so the guide may ask for «closer» again.
        if state == .searching { voiceGuide.onCodeLost() }
        // A read ends the scan, so only frames still searching or guiding may change the zoom.
        if !frame.decoded, let step = zoomPolicy.onFrame(box: frame.box, nowMillis: now) {
            apply(step)
        }

        // Same order as Android's ScanActivity.handleFrame: the cue first, its direction word
        // while SIGHTED, the vibration for the state and proximity, then the state phrase.
        var proximity: Float = 0
        if state != .decoded, let box = frame.box {
            let cue = cueSmoother.smooth(cue: GuidanceCueKt.computeCue(box: box, targetCoverage: 0.5))
            playTone(ToneRenderer.Tone(AudioCuePlanKt.planAudioCue(
                cue: cue, outputMode: ToneRenderer.currentOutputMode(), tuning: audioTuning)),
                     on: channels.guidanceTones)
            if channels.voiceGuidance, state == .sighted, let instruction = voiceGuide.onCue(state: state, cue: cue, nowMillis: now) {
                let key = instruction.namesPhone
                    ? GuideKeys.shared.movePhone(direction: instruction.direction)
                    : GuideKeys.shared.direction(direction: instruction.direction)
                let text = CoreWording.text(key, language: language)
                lastPhrase = text
                speaker.speak(text, language: language, queued: true)
                logSpeech(text, box: box, type: type)
            }
            proximity = cue.proximity
        } else if state == .searching {
            // The soft search ping says the scan is running; silence sounded like a broken app.
            playSearchSound()
        } else {
            // DECODED, or a box-less frame inside the loss grace period: no cue to play.
            playTone(.silent)
        }

        let hapticPlan = HapticPlanKt.planHaptics(
            state: state,
            proximity: ProximityQuantizerKt.quantizeProximity(proximity: proximity, steps: 5),
            tuning: hapticTuning
        )
        if let plan = hapticDriver.next(state: state, plan: hapticPlan), channels.haptics {
            haptics.play(plan)
        }

        if let event = announcer.onState(state: state, proximity: proximity, nowMillis: now) {
            let text = CoreWording.text(GuideKeys.shared.of(event: event), language: language)
            lastPhrase = CameraScanner.phraseShown(for: event, text: text)
            // The log records only what was said; the guide still hears the event, since the
            // scan ends on «Escaneado» either way.
            if CameraScanner.speaksEvent(event, voiceOverRunning: UIAccessibility.isVoiceOverRunning) {
                speaker.speak(text, language: language)
                logSpeech(text, box: frame.box, type: type)
            }
            voiceGuide.onSpeech(nowMillis: now)
            // Without this the guide would keep asking for «closer» right after «too close».
            if event == .codeTooClose { voiceGuide.suppressCloser() }
        }
    }

    /// What the guidance said, with the box it followed and the detector that saw it (`locator`
    /// or `mlkit.<format>`), so a device test can match a reversed or wrong cue to its cause.
    private func logSpeech(_ text: String, box: NormalizedRect?, type: String?) {
        if let box {
            log.notice("say \"\(text, privacy: .public)\" src=\(type ?? "none", privacy: .public) cx=\(box.centerX, privacy: .public) cy=\(box.centerY, privacy: .public) w=\(box.width, privacy: .public) h=\(box.height, privacy: .public)")
        } else {
            log.notice("say \"\(text, privacy: .public)\" src=\(type ?? "none", privacy: .public)")
        }
    }

    /// Measurement log for how early AVFoundation reports a code, read with Console.app or
    /// `idevicesyslog`. Also logs the upright box so the orientation mapping can be checked: a code
    /// near the top of the screen must log a small centerY.
    private func logTransition(to state: GuidanceState, box: NormalizedRect?, now: Int64, type: String?) {
        guard state != lastState else { return }
        if lastState == .searching, let box {
            let sinceSearch = now - searchStartedMillis
            log.notice("""
                first sight after \(sinceSearch, privacy: .public) ms type=\(type ?? "?", privacy: .public) \
                w=\(Double(box.width), privacy: .public) h=\(Double(box.height), privacy: .public) \
                cx=\(Double(box.centerX), privacy: .public) cy=\(Double(box.centerY), privacy: .public)
                """)
        }
        log.notice("state \(String(describing: self.lastState), privacy: .public) -> \(String(describing: state), privacy: .public)")
        if state == .searching { searchStartedMillis = now }
        lastState = state
    }

    // MARK: Geometry

    /// Metadata bounds are normalized in the camera sensor's own orientation, which is landscape
    /// with the Home side on the right. The core's `normalizeDetection` takes integer pixels, so the
    /// box is expressed on a 10,000-unit grid; the result is normalized again, so the grid size
    /// does not matter.
    static func uprightBox(_ bounds: CGRect, rotationDegrees: Int32) -> NormalizedRect {
        let grid: CGFloat = 10_000
        func unit(_ value: CGFloat) -> Int32 { Int32((min(max(value, 0), 1) * grid).rounded()) }
        let rect = ImageRect(left: unit(bounds.minX), top: unit(bounds.minY),
                             right: unit(bounds.maxX), bottom: unit(bounds.maxY))
        return FrameGeometryKt.normalizeDetection(box: rect, imageWidth: Int32(grid), imageHeight: Int32(grid),
                                                  rotationDegrees: rotationDegrees, mirrored: false)
    }

    /// The clockwise rotation that turns the sensor image upright for the current interface
    /// orientation. The scan screen follows the device orientation, as on Android, and the
    /// interface orientation already holds against small tilts.
    static func uprightRotationDegrees() -> Int32 {
        switch currentInterfaceOrientation() {
        case .landscapeRight: return 0
        case .portraitUpsideDown: return 270
        case .landscapeLeft: return 180
        default: return 90
        }
    }

    /// The screen lock, held off while scanning. The share extension has no camera and no
    /// application object to ask, so it leaves the lock alone.
    static func keepScreenOn(_ on: Bool) {
        #if !SENSESCAN_EXTENSION
        UIApplication.shared.isIdleTimerDisabled = on
        #endif
    }

    static func currentInterfaceOrientation() -> UIInterfaceOrientation {
        #if SENSESCAN_EXTENSION
        return .portrait
        #else
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        return scene?.interfaceOrientation ?? .portrait
        #endif
    }

    /// iOS's settings page for SenseScan, which «Abrir Configuración» opens; the share extension cannot ask for it, so it has none.
    static var appSettingsURL: URL? {
        #if SENSESCAN_EXTENSION
        return nil
        #else
        return URL(string: UIApplication.openSettingsURLString)
        #endif
    }

    /// A box in camera-buffer pixels as the normalized sensor bounds the guidance takes; the
    /// buffer has the sensor's own orientation, like AVFoundation's metadata bounds.
    nonisolated static func normalizedBounds(pixelFrame: CGRect, bufferWidth: CGFloat, bufferHeight: CGFloat) -> CGRect {
        guard bufferWidth > 0, bufferHeight > 0 else { return .zero }
        return CGRect(x: pixelFrame.minX / bufferWidth, y: pixelFrame.minY / bufferHeight,
                      width: pixelFrame.width / bufferWidth, height: pixelFrame.height / bufferHeight)
    }

    /// Monotonic milliseconds, like Android's `SystemClock.elapsedRealtime()`.
    static func nowMillis() -> Int64 { Int64(CACurrentMediaTime() * 1000) }

    /// The formats Android reads with ML Kit, as far as AVFoundation offers them. Micro QR and
    /// MicroPDF417 are left out: the core has no format for them and Android does not read them.
    static let barcodeTypes: Set<AVMetadataObject.ObjectType> = [
        .qr, .aztec, .dataMatrix, .pdf417,
        .ean13, .ean8, .upce, .code128, .code39, .code39Mod43, .code93,
        .itf14, .interleaved2of5, .codabar, .gs1DataBar, .gs1DataBarExpanded, .gs1DataBarLimited,
    ]

    /// Every core format `coreFormat` can return, to turn a stored ordinal back into the format.
    static let readFormats: [BarcodeFormat] = [
        .qrCode, .ean13, .ean8, .upcA, .upcE, .code39, .code93, .code128, .codabar,
        .itf, .dataMatrix, .pdf417, .aztec, .gs1Databar, .gs1DatabarExpanded,
    ]
}

extension CameraScanner: AVCaptureMetadataOutputObjectsDelegate {
    nonisolated func metadataOutput(_ output: AVCaptureMetadataOutput,
                                    didOutput metadataObjects: [AVMetadataObject],
                                    from connection: AVCaptureConnection) {
        // Copy plain values off the AVFoundation objects before hopping to the main actor.
        let codes = metadataObjects
            .compactMap { $0 as? AVMetadataMachineReadableCodeObject }
            .map { DetectedCode(bounds: $0.bounds, type: $0.type.rawValue, value: $0.stringValue) }
        Task { @MainActor in self.handle(codes: codes) }
    }
}

/// Whether the torch was lit when the camera last stopped. Only a running camera's stop counts,
/// so a second stop, with the camera already off and the torch off, keeps what the run ended with.
struct TorchMemory {
    private(set) var litAtStop = false
    private var running = false

    mutating func started() { running = true }

    mutating func stopped(torchOn: Bool) {
        guard running else { return }
        running = false
        litAtStop = torchOn
    }
}
