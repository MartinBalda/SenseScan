@preconcurrency import AVFoundation
import os
import QuartzCore
import SenseScanCore
@_spi(SenseScanApp) import SenseScanLog
import UIKit

/// The rear camera looking for codes, as Android's `CodeScanner`: it follows one code among those in
/// view, says where it is at each frame, and hands on the codes once read. It shows, says and plays
/// nothing: a screen does, with `session` for the image and the shared core for the guidance.
///
/// Used from the main actor, where every callback runs too. It keeps its callbacks, so capture it
/// weakly in them. The app asks for the camera permission
/// before `start()`, and calls `stop()` when its screen goes away.
@MainActor
public final class CodeScanner {
    /// Every frame searched, about ten a second even with no code in view, so a lost code is noticed;
    /// its box is upright. The text names what saw the code, for a log.
    public var onFrame: @MainActor (_ frame: DetectionFrame, _ seenBy: String?) -> Void = { _, _ in }
    /// The code read, or several when they were in view together, right after the frame that read
    /// them. The camera keeps running until `stop()`.
    public var onRead: @MainActor (_ codes: [GatheredCode]) -> Void = { _ in }
    /// The brightness of a frame, 0 to 255, for the core's `TorchPolicy`.
    public var onLuma: @MainActor (_ mean: Int) -> Void = { _ in }
    /// The camera took a zoom chosen for a code seen small, or went back from it.
    public var onZoomChange: @MainActor (_ change: ZoomChange) -> Void = { _ in }
    /// The torch changed: told as soon as it is asked for, and again only if the camera refused, with
    /// the torch back as it was.
    public var onTorchChange: @MainActor (_ on: Bool) -> Void = { _ in }
    /// True when the system takes the camera (a call, another app), false when it gives it back.
    /// Nothing is delivered in between; call `reset()` to search afresh.
    public var onInterruption: @MainActor (_ interrupted: Bool) -> Void = { _ in }
    /// The camera failed while scanning: call `stop()`, or `start()` to try again.
    public var onFailure: @MainActor (_ error: AVError?) -> Void = { _ in }

    /// What an `AVCaptureVideoPreviewLayer` shows.
    public let session = AVCaptureSession()

    /// Drops every frame while true, with the camera running: for a notice over the search.
    public var isPaused = false

    /// Whether the camera has a torch; known once started.
    public private(set) var hasTorch = false

    /// Whether the torch is lit.
    public private(set) var torchOn = false {
        didSet { if torchOn != oldValue { onTorchChange(torchOn) } }
    }

    private let interfaceOrientation: @MainActor () -> UIInterfaceOrientation

    private let sessionQueue = DispatchQueue(label: "sensescan.camera.session")
    /// Every camera frame is searched, also for codes nobody can read yet, so guidance can start
    /// before the read, as on Android.
    private let videoOutput = AVCaptureVideoDataOutput()
    private let videoQueue = DispatchQueue(label: "sensescan.camera.frames")
    private lazy var codeReader = CodeReaders.make()
    private lazy var frameReader = FrameReader(
        reader: codeReader,
        deliver: { [weak self] codes in Task { @MainActor in self?.handle(codes: codes) } },
        luma: { [weak self] mean in
            Task { @MainActor in
                guard let self, self.delivers else { return }
                self.onLuma(mean)
            }
        }
    )
    /// A high-resolution still of a code the frames see but cannot read, such as an Ontario
    /// health card's dense PDF417.
    private let photoOutput = AVCapturePhotoOutput()
    private var hasStill = false
    /// The capture in flight, held until its still has been read; nil when none is.
    private var stillCapture: StillCapture?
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
    /// The rear camera, kept for the torch and the zoom once the session is configured.
    private var camera: AVCaptureDevice?

    private let selector = TargetSelector(lockRadius: 0.15)
    private let frameDecider = FrameDecider<GatheredCode>(
        codeOf: { $0 },
        gatherer: CodeGatherer(requiredFrames: 2, windowMillis: CodeGatherer.companion.DEFAULT_WINDOW_MILLIS),
        confirmer: ReadConfirmer(requiredMatches: 2, windowMillis: 1000)
    )
    /// iOS ML Kit suggests no zoom, unlike Android's, so the core policy decides it.
    /// Replaced in `prepare` with the camera's real limit.
    private var zoomPolicy = CodeScanner.makeZoomPolicy(maxRatio: 1)

    /// `FrameReader` hands on only frames with codes, so a timer feeds the empty frames that let the
    /// state machine notice a lost code, as Android's empty frames do.
    private var emptyFrameTimer: Timer?
    private var lastDetectionMillis: Int64 = 0

    /// Between `start()` and `stop()`: late callbacks (queued frames, timer ticks, a still) deliver
    /// nothing after that.
    private var running = false
    /// True while the system holds the camera (a call, another app, Split View).
    private var interrupted = false
    /// Written once in init and read in deinit, which is not on the main actor.
    nonisolated(unsafe) private var observers: [NSObjectProtocol] = []

    private let log = DiagnosticLog.log

    /// `interfaceOrientation` says how the screen is turned, such as a window scene's
    /// `interfaceOrientation`, so the boxes come upright.
    public init(interfaceOrientation: @escaping @MainActor () -> UIInterfaceOrientation) {
        self.interfaceOrientation = interfaceOrientation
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
            DiagnosticLog.log.notice("session stopped as the scanner closed")
        }
    }

    // MARK: Lifecycle

    nonisolated static let configuresAppAudioSession = false

    /// Starts a new search; false when there is no rear camera or the app may not use it.
    public func start() -> Bool {
        guard prepare() else { return false }
        reset()
        run()
        return true
    }

    /// Stops the camera, which turns the torch off.
    public func stop() { stop(keepingSession: false) }

    /// Forgets the codes seen and goes back to 1x, for a new search with the camera running.
    public func reset() {
        selector.reset()
        stillPolicy.reset()
        stillGeneration += 1
        stillCapture = nil
        lastSelectedBox = nil
        frameDecider.reset()
        zoomPolicy.reset()
        setZoom(1, animated: false)
        lastDetectionMillis = 0
    }

    /// Turns the torch on or off; `onTorchChange` tells.
    public func setTorch(_ on: Bool) { setTorch(on, reason: "host") }

    /// Runs the session, prepared and reset; the scan screen sets the torch in between.
    @_spi(SenseScanApp) public func run() {
        running = true
        interrupted = false
        frameReader.setReading(true)
        let session = self.session
        let requested = CACurrentMediaTime()
        firstFrameAwaitedSince = requested
        sessionQueue.async {
            let started = CACurrentMediaTime()
            let wasRunning = session.isRunning
            if !wasRunning { session.startRunning() }
            let done = CACurrentMediaTime()
            DiagnosticLog.log.notice("session start waited \((started - requested) * 1000, format: .fixed(precision: 0), privacy: .public) ms, took \((done - started) * 1000, format: .fixed(precision: 0), privacy: .public) ms, running=\(wasRunning, privacy: .public)")
        }
        // A second start before stop must not leave an older timer feeding frames.
        emptyFrameTimer?.invalidate()
        emptyFrameTimer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.feedEmptyFrameIfIdle() }
        }
    }

    /// `keepingSession` is true for a pause («Ayuda», «Configuración»): the same session, stopped
    /// there and started again on the return, took 9 s to start, so it keeps running
    /// with its frames unread and the torch off.
    @_spi(SenseScanApp) public func stop(keepingSession: Bool) {
        running = false
        interrupted = false
        if keepingSession {
            // A running session keeps the torch lit, so it is turned off by hand.
            setTorch(false, reason: "pause")
        } else {
            // Stopping the session turns the torch off; the switch must not say otherwise.
            torchOn = false
        }
        emptyFrameTimer?.invalidate()
        emptyFrameTimer = nil
        stillGeneration += 1
        stillCapture = nil
        if configured { frameReader.setReading(false) }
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
            DiagnosticLog.log.notice("session stop waited \((started - requested) * 1000, format: .fixed(precision: 0), privacy: .public) ms, took \((done - started) * 1000, format: .fixed(precision: 0), privacy: .public) ms")
        }
    }

    private func cameraInterrupted() {
        guard running else { return }
        log.notice("camera interrupted")
        interrupted = true
        onInterruption(true)
    }

    private func cameraResumed() {
        guard interrupted, running else { return }
        log.notice("camera resumed")
        interrupted = false
        onInterruption(false)
    }

    private func cameraFailed(_ error: AVError?) {
        guard running else { return }
        log.notice("camera runtime error \(error?.code.rawValue ?? -1, privacy: .public)")
        onFailure(error)
    }

    /// Whether frames are delivered: running, not interrupted, and no notice open over the search
    /// (the idle frames kept vibrating and guiding behind it).
    nonisolated static func delivers(running: Bool, interrupted: Bool, paused: Bool) -> Bool {
        running && !interrupted && !paused
    }

    private var delivers: Bool {
        CodeScanner.delivers(running: running, interrupted: interrupted, paused: isPaused)
    }

    // MARK: Session

    /// Sets the session up once; false when there is no rear camera or the app may not use it.
    @_spi(SenseScanApp) public func prepare() -> Bool {
        if configured { return true }
        guard let camera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: camera),
              session.canAddInput(input),
              session.canAddOutput(videoOutput)
        else { return false }

        session.beginConfiguration()
        // No microphone: the capture session must not reconfigure the audio session the voice and
        // the tones share, which it waited on for 9 s after a return.
        session.automaticallyConfiguresApplicationAudioSession = CodeScanner.configuresAppAudioSession
        session.sessionPreset = .high
        session.addInput(input)
        session.addOutput(videoOutput)
        hasStill = session.canAddOutput(photoOutput)
        if hasStill { session.addOutput(photoOutput) }
        useFourThreeFormat(camera)
        useLargestStill(camera)
        videoOutput.alwaysDiscardsLateVideoFrames = true
        videoOutput.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
        videoOutput.setSampleBufferDelegate(frameReader, queue: videoQueue)
        log.notice("detector \(self.codeReader.name, privacy: .public)")
        session.commitConfiguration()
        self.camera = camera
        hasTorch = camera.hasTorch && camera.isTorchModeSupported(.on)
        zoomPolicy = CodeScanner.makeZoomPolicy(maxRatio: Float(camera.maxAvailableVideoZoomFactor))
        configured = true
        return true
    }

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

    // MARK: Stills

    /// The still's settings. The torch, when on, stays as it is: a flash would turn it off and on.
    /// The shutter is silenced where iOS 18 allows it; where the law keeps it,
    /// asking for silence would make capturePhoto throw, so it is asked only when supported.
    nonisolated static func stillSettings(flashOff: Bool, shutterSuppressionSupported: Bool) -> AVCapturePhotoSettings {
        let settings = AVCapturePhotoSettings()
        if flashOff { settings.flashMode = .off }
        settings.photoQualityPrioritization = .speed
        if #available(iOS 18.0, *), shutterSuppressionSupported {
            settings.isShutterSoundSuppressionEnabled = true
        }
        return settings
    }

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
            let settings = CodeScanner.stillSettings(flashOff: output.supportedFlashModes.contains(.off),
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
            DiagnosticLog.log.notice("still \(picture.width, privacy: .public)x\(picture.height, privacy: .public) read in \(millis, format: .fixed(precision: 0), privacy: .public) ms, \(codes.count, privacy: .public) codes")
            await self?.deliverStill(codes, generation: generation)
        }
    }

    /// A still's read ends the scan as a confirmed live read would: one code is read, several
    /// are offered as a list. A still from an earlier scan, or one that arrives after the scan
    /// ended, is dropped.
    private func deliverStill(_ codes: [DetectedCode], generation: Int) {
        // A still from an earlier scan must not free the slot of the current scan's still.
        if generation == stillGeneration { stillCapture = nil }
        guard generation == stillGeneration, delivers else {
            log.notice("still dropped stale")
            return
        }
        let readable = codes.compactMap(\.gathered)
        guard !readable.isEmpty else { return }
        onFrame(DetectionFrame(box: lastSelectedBox, decoded: true, timestampMillis: CodeScanner.nowMillis()), "still")
        onRead(readable)
    }

    // MARK: Torch and zoom

    /// The single place the torch is set, logged with a fixed reason (Android's requestTorch).
    /// `torchOn` follows at once; if the camera refuses, it goes back to what the camera
    /// reports, and `done` says whether the torch is now lit.
    @_spi(SenseScanApp) public func setTorch(_ on: Bool, reason: String, done: @escaping @MainActor (Bool) -> Void = { _ in }) {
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
                DiagnosticLog.log.error("torch lock failed: \(error.localizedDescription, privacy: .public)")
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
                DiagnosticLog.log.error("zoom lock failed: \(error.localizedDescription, privacy: .public)")
                applied = false
            }
            Task { @MainActor in done(applied) }
        }
    }

    /// Applies a policy step and tells it only once the camera took it. If it did not, the policy
    /// goes back to 1x, so it never reads boxes as zoomed or tells about a zoom that did not happen.
    private func apply(_ step: ZoomStep) {
        setZoom(step.ratio, animated: true) { [weak self] applied in
            guard let self, self.running else { return }
            guard applied else {
                self.zoomPolicy.reset()
                self.setZoom(1, animated: false)
                return
            }
            self.log.notice("zoom \(step.ratio, privacy: .public)")
            self.onZoomChange(step.change == .zoomIn ? .zoomIn : .backToNormal)
        }
    }

    // MARK: Frames

    private func handle(codes: [DetectedCode]) {
        // A frame already queued when the scan ended must not restart anything; the search
        // also waits behind a notice.
        guard delivers else { return }
        if let since = firstFrameAwaitedSince {
            firstFrameAwaitedSince = nil
            log.notice("first frame \((CACurrentMediaTime() - since) * 1000, format: .fixed(precision: 0), privacy: .public) ms after start")
        }
        let now = CodeScanner.nowMillis()
        let rotation = CodeScanner.rotationDegrees(for: interfaceOrientation())
        let boxes = codes.map { CodeScanner.uprightBox($0.bounds, rotationDegrees: rotation) }
        let index = selector.select(boxes: boxes).map { Int($0.int32Value) }
        let selected = index.map { boxes[$0] }
        if selected != nil { lastDetectionMillis = now }

        // As Android's CodeScanner: every code actually read goes to the FrameDecider, which
        // ends the scan only once one repeats (or a gathering window closes); the guidance
        // target counts only when it was read.
        let reads = codes.map(\.gathered)
        let readable = reads.compactMap { $0 }
        let target = index.flatMap { reads[$0] }
        if selected != nil { lastSelectedBox = selected }
        // A code seen and not read for a while gets a high-resolution still.
        // Only while a still can start, so a skipped one does not use up the policy's slot.
        let stillCanStart = hasStill && stillCapture == nil
        let seenUnread = selected != nil && target == nil && stillCanStart
        if stillPolicy.onFrame(seenUnread: seenUnread, nowMillis: now) {
            captureStill(source: index.map { codes[$0].type } ?? "none")
        }
        let decision = frameDecider.onFrame(readable: readable, target: target, nowMillis: now)
        var read: [GatheredCode] = []
        if let single = decision as? FrameDeciderDecisionSingle<GatheredCode> {
            let only: GatheredCode? = single.barcode
            read = only.map { [$0] } ?? []
        } else if let several = decision as? FrameDeciderDecisionSeveral<GatheredCode> {
            // Kotlin/Native exports this list without its element type. One code left after the
            // casts is read as the only one.
            read = several.barcodes.compactMap { $0 as? GatheredCode }
            log.notice("several codes: \(read.count, privacy: .public)")
        }

        deliver(DetectionFrame(box: selected, decoded: !read.isEmpty, timestampMillis: now),
                seenBy: index.map { codes[$0].type })
        if !read.isEmpty { onRead(read) }
    }

    private func feedEmptyFrameIfIdle() {
        guard delivers else { return }
        let now = CodeScanner.nowMillis()
        guard now - lastDetectionMillis >= 150 else { return }
        deliver(DetectionFrame(box: nil, decoded: false, timestampMillis: now), seenBy: nil)
    }

    private func deliver(_ frame: DetectionFrame, seenBy: String?) {
        onFrame(frame, seenBy)
        // A read ends the scan, so only frames still searching or guiding may change the zoom.
        if !frame.decoded, running, let step = zoomPolicy.onFrame(box: frame.box, nowMillis: frame.timestampMillis) {
            apply(step)
        }
    }

    // MARK: Geometry

    /// Detected bounds are normalized in the camera sensor's own orientation, which is landscape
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

    /// The clockwise rotation that turns the sensor image upright for an interface orientation. The
    /// scan screen follows the device orientation, as on Android, and the interface orientation
    /// already holds against small tilts.
    @_spi(SenseScanApp) public nonisolated static func rotationDegrees(for orientation: UIInterfaceOrientation) -> Int32 {
        switch orientation {
        case .landscapeRight: return 0
        case .portraitUpsideDown: return 270
        case .landscapeLeft: return 180
        default: return 90
        }
    }

    /// Monotonic milliseconds, like Android's `SystemClock.elapsedRealtime()`: the clock of every frame.
    public nonisolated static func nowMillis() -> Int64 { Int64(CACurrentMediaTime() * 1000) }
}
