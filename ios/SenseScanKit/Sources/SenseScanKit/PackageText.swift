import AVFoundation
import os
import SenseScanCore
@_spi(SenseScanApp) import SenseScanFeedback
@_spi(SenseScanApp) import SenseScanScanner
import SwiftUI
import Vision

// «Escanear el texto del producto», as Android's
// PackageTextActivity: the camera reads the package's text with Apple's Vision, the lines are
// listed largest first with a checkbox each, and the checked ones become the product's name.
// The text read is never logged, here or in Diagnostics.

/// The screen's pure rules, tested on their own.
enum PackageTextChoice {
    /// The checked lines in list order, each trimmed, joined with one space; nil when none.
    /// The core's packageTextName.
    static func name(lines: [String], checked: Set<Int>) -> String? {
        PackageTextChoiceKt.packageTextName(lines: lines, checked: Set(checked.map { KotlinInt(int: Int32($0)) }))
    }

    /// The latest the reading waits for the guidance's end, one second after
    /// VoiceOver's reposts would have given up, so a lost end never leaves the camera idle.
    static let readingFallback: TimeInterval = Double(AnnouncementRetry.maxAttempts) * AnnouncementRetry.interval + 1

    /// The outcomes VoiceOver focus moves to, so it lands on the status and not on a checkbox.
    static func outcomeTakesFocus(_ phase: PackageTextReader.Phase) -> Bool {
        phase == .list || phase == .empty
    }

    /// The torch starts as it was while the code was scanned, on a camera that has one.
    static func torchStartsLit(wasLitWhileScanning: Bool, hasTorch: Bool) -> Bool {
        wasLitWhileScanning && hasTorch
    }

    /// «Linterna» shows while the camera looks for text, as the scan screen's switch shows
    /// only while scanning; the torch goes off with the camera once the text is read.
    static func showsTorchSwitch(_ phase: PackageTextReader.Phase, hasTorch: Bool) -> Bool {
        phase == .searching && hasTorch
    }

    /// The core's count, then the turn to make when the text was not upright, so VoiceOver
    /// reads both from the one status line.
    static func status(count: Int, orientation: TextOrientation, language: WordingLanguage) -> String {
        let found = CoreWording.quantity(PackageTextKeys.shared.found, count: count, language: language)
        guard let hint = hint(orientation, language: language) else { return found }
        return found + " " + hint
    }

    /// The core's packageTextHintKey: the turn to make, or nil when the text is upright.
    static func hint(_ orientation: TextOrientation, language: WordingLanguage) -> String? {
        PackageTextChoiceKt.packageTextHintKey(orientation: orientation).map { CoreWording.text($0, language: language) }
    }

    /// One Vision line as the core's: Vision's normalized corners start at the bottom left; the
    /// core wants pixels from the top left, the height of the left edge, and the angle of the top
    /// edge, clockwise positive, as Android's recognizer gives them.
    static func line(text: String, topLeft: CGPoint, topRight: CGPoint, bottomLeft: CGPoint,
                     confidence: Float?, imageSize: CGSize) -> RecognizedLine {
        func pixels(_ point: CGPoint) -> CGPoint {
            CGPoint(x: point.x * imageSize.width, y: (1 - point.y) * imageSize.height)
        }
        let left = pixels(topLeft), right = pixels(topRight), bottom = pixels(bottomLeft)
        let height = hypot(bottom.x - left.x, bottom.y - left.y)
        let angle = atan2(right.y - left.y, right.x - left.x) * 180 / .pi
        return RecognizedLine(
            text: text,
            height: Int32(height.rounded()),
            top: Int32(min(left.y, right.y).rounded()),
            left: Int32(min(left.x, bottom.x).rounded()),
            confidence: confidence.map { KotlinFloat(float: $0) },
            angle: KotlinFloat(float: Float(angle))
        )
    }

    /// Android's `PackageTextRecognizer.readOriented`: a good [upright] reading is kept, its
    /// turn told by the lines' own angles; a poor one is also read turned to each orientation
    /// [turnsToTry] names (asked only then), and the core's `chooseOrientation` keeps a turn only
    /// when it clearly reads better.
    static func reading(upright: [RecognizedLine], turnsToTry: () -> [TextOrientation],
                        read: (TextOrientation) -> [RecognizedLine]) -> TextReading {
        let turns = PackageTextOrientationKt.uprightReadsWell(lines: upright)
            ? [] : turnsToTry().filter { $0 != .upright }
        guard !turns.isEmpty else {
            return TextReading(lines: upright, orientation: PackageTextOrientationKt.orientationFromAngles(lines: upright))
        }
        var rotated: [TextOrientation: [RecognizedLine]] = [:]
        for turn in turns { rotated[turn] = read(turn) }
        return PackageTextOrientationKt.chooseOrientation(upright: upright, rotated: rotated)
    }

    /// The orientation Vision reads the frame in, turned [turn] further clockwise. The phone is
    /// held upright, so the sensor's landscape frame needs a quarter turn clockwise (`.right`);
    /// a chosen image, already upright, needs none ([sensorDegrees] 0).
    static func visionOrientation(_ turn: TextOrientation, sensorDegrees: Int = 90) -> CGImagePropertyOrientation {
        switch (sensorDegrees + Int(turn.rotationDegrees)) % 360 {
        case 90: return .right
        case 180: return .down
        case 270: return .left
        default: return .up
        }
    }

    /// The size of the picture Vision reads: a quarter turn swaps the buffer's sides.
    static func imageSize(buffer: CGSize, orientation: CGImagePropertyOrientation) -> CGSize {
        switch orientation {
        case .right, .left, .rightMirrored, .leftMirrored: return CGSize(width: buffer.height, height: buffer.width)
        default: return buffer
        }
    }
}

/// Android's `RotationAttemptPolicy` (jvmMain, so not in the core): when the camera may spend
/// extra readings on turned pictures, so three more are never run on every frame. A full cycle is
/// allowed once per [interval]; after a turn won, only that one is tried on the frames in between.
/// Report each reading's orientation with [record]. Not thread-safe: the reader's frame queue owns it.
struct RotationAttempts {
    static let turns: [TextOrientation] = [.quarterTurnRight, .upsideDown, .quarterTurnLeft]

    let interval: TimeInterval
    private var lastCycleAt: TimeInterval?
    private var remembered: TextOrientation = .upright

    init(interval: TimeInterval = 1.5) {
        self.interval = interval
    }

    /// The turns to try on a frame whose upright reading was poor, at [now] in seconds; may be empty.
    mutating func rotationsToTry(now: TimeInterval) -> [TextOrientation] {
        if lastCycleAt == nil || now - lastCycleAt! >= interval {
            lastCycleAt = now
            return Self.turns
        }
        return remembered == .upright ? [] : [remembered]
    }

    /// Remembers the latest reading's orientation (`.upright` when no turn won).
    mutating func record(_ orientation: TextOrientation) {
        remembered = orientation
    }

    mutating func reset() {
        lastCycleAt = nil
        remembered = .upright
    }
}

/// The camera side of the screen: Vision reads one frame at a time, the core orders the lines and
/// decides when they settled (`PackageTextStability`), and the screen shows them.
@MainActor
final class PackageTextReader: NSObject, ObservableObject {
    enum Phase: Equatable { case asking, searching, list, empty, failed }

    @Published private(set) var phase: Phase = .searching
    @Published private(set) var status = ""
    @Published private(set) var lines: [String] = []
    @Published private(set) var expiry: String?
    /// «El volumen está bajo.» while the system volume is too low.
    @Published private(set) var volumeLine: String?
    /// The camera has a torch, and whether it is lit; «Linterna» shows both.
    @Published private(set) var hasTorch = false
    @Published private(set) var torchOn = false
    /// What the person last chose with «Linterna», kept for «Escanear texto de nuevo».
    private var torchWanted = false
    private var camera: AVCaptureDevice?
    /// The image to read instead of the camera.
    private var image: Data?
    /// The image being read, cancelled when the screen closes or starts again.
    private var imageTask: Task<Void, Never>?

    let session = AVCaptureSession()
    private let output = AVCaptureVideoDataOutput()
    private let queue = DispatchQueue(label: "sensescan.package.text")
    private let stability = PackageTextStability()
    private let haptics = HapticRenderer()
    private let speaker = GuidanceSpeaker()
    private var configured = false
    private var reading = false
    let language = CoreWording.currentLanguage
    /// Each reading run's number, read by the frame queue: a frame of an earlier run, still in
    /// flight after «Escanear texto de nuevo», is ignored (review R3-stale-frame-after-restart).
    private let run = OSAllocatedUnfairLock(initialState: 0)
    /// Vision failures in a row on the frame queue; one in 100 is logged, never the text.
    private let failures = OSAllocatedUnfairLock(initialState: 0)
    /// Which turned readings a poor frame may spend; used only on the frame queue.
    nonisolated(unsafe) private var attempts = RotationAttempts()
    /// Android's VolumeNotice on this screen: the line follows the volume; one warning per visit.
    private lazy var volumeNotice = VolumeNotice(language: language) { [weak self] line in
        self?.volumeLine = line
    }

    /// The torch as the scan left it, applied once the camera runs.
    func startTorch(lit: Bool) {
        torchWanted = lit
    }

    /// «Linterna» flipped: the torch follows at once and stays so for this visit.
    func toggleTorch(_ on: Bool) {
        torchWanted = on
        setTorch(on)
    }

    private func setTorch(_ on: Bool) {
        guard let camera, hasTorch else { return }
        torchOn = on
        queue.async {
            do {
                try camera.lockForConfiguration()
                camera.torchMode = on ? .on : .off
                camera.unlockForConfiguration()
            } catch {
                Diagnostics.log.error("package text torch lock failed: \(error.localizedDescription, privacy: .public)")
            }
            let lit = camera.torchMode == .on
            Task { @MainActor [weak self] in self?.torchOn = lit }
        }
    }

    /// The screen reads [image] on every start, never the camera.
    func use(image: Data?) {
        self.image = image
    }

    /// Asks for the camera when needed, then reads; each notice is shown and said.
    func start() {
        run.withLock { $0 += 1 }
        stability.reset()
        queue.async { self.attempts.reset() }
        lines = []
        expiry = nil
        if let image {
            readImage(image)
            return
        }
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            begin()
        case .notDetermined:
            phase = .asking
            show(CoreWording.text(PackageTextKeys.shared.cameraRationale, language: language))
            AVCaptureDevice.requestAccess(for: .video) { granted in
                Task { @MainActor in
                    if granted { self.begin() } else { self.refuse() }
                }
            }
        default:
            refuse()
        }
    }

    /// A notice answering a control just used, such as «Marca al menos una línea».
    func sayAfterControl(_ text: String) {
        speaker.speakAfterControl(text, language: language)
    }

    /// The screen is gone: the volume line stops following the volume buttons.
    func leave() {
        stop()
        volumeNotice.stopWatching()
    }

    func stop() {
        reading = false
        imageTask?.cancel()
        imageTask = nil
        // Stopping the session turns the torch off; the switch must not say otherwise.
        torchOn = false
        // A guidance still being said for this run must not start the reading later.
        run.withLock { $0 += 1 }
        speaker.stop()
        let session = self.session
        queue.async { if session.isRunning { session.stopRunning() } }
    }

    private func refuse() {
        phase = .failed
        show(CoreWording.text(PackageTextKeys.shared.cameraDenied, language: language))
    }

    private func begin() {
        guard configure() else {
            phase = .failed
            show(CoreWording.text(PackageTextKeys.shared.cameraError, language: language))
            return
        }
        phase = .searching
        // The preview starts now, the reading once the guidance was said (or given up), so the
        // list never cuts it.
        let guidance = CoreWording.text(PackageTextKeys.shared.guidance, language: language)
        let runNumber = run.withLock { $0 }
        status = guidance
        // Zero vibrates now; low is said after the guidance, before the reading starts.
        let volumeWarning = volumeNotice.check()
        if volumeWarning?.action == .vibrate, ChannelSettingsStore().load().haptics {
            haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1, tuning: GuidanceTunings.haptic))
        }
        let sayVolume = volumeWarning?.action == .speak ? volumeWarning?.text : nil
        speaker.noticeUntilSaid(guidance, language: language) { [weak self] in
            guard let self else { return }
            guard let sayVolume, self.phase == .searching, runNumber == self.run.withLock({ $0 }) else {
                self.startReading(runNumber: runNumber, late: false)
                return
            }
            self.speaker.noticeUntilSaid(sayVolume, language: self.language) { [weak self] in
                self?.startReading(runNumber: runNumber, late: false)
            }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + PackageTextChoice.readingFallback) { [weak self] in
            self?.startReading(runNumber: runNumber, late: true)
        }
        let session = self.session
        queue.async { if !session.isRunning { session.startRunning() } }
        // After the session, which the torch needs running; a lit torch shows as lit.
        if PackageTextChoice.torchStartsLit(wasLitWhileScanning: torchWanted, hasTorch: hasTorch) {
            setTorch(true)
        }
    }

    /// «Leyendo el texto…», only shown since the outcome is said, then the list, or why there
    /// is none. A reading that ends after the screen closed or started again is dropped.
    private func readImage(_ image: Data) {
        phase = .searching
        status = ScreenText.of("package_text_reading")
        let runNumber = run.withLock { $0 }
        imageTask?.cancel()
        imageTask = Task { @MainActor [weak self] in
            let reading = await PackageTextReader.read(image: image)
            guard let self, runNumber == self.run.withLock({ $0 }) else { return }
            guard let reading else {
                self.phase = .failed
                self.show(CoreWording.text(PackageTextKeys.shared.readError, language: self.language))
                return
            }
            self.showList(reading.lines.map(\.text), orientation: reading.orientation)
        }
    }

    /// The text of a chosen image, in every orientation once when the upright reading is poor, as
    /// Android's PackageTextScanner.readImage; nil when it does not open or Vision fails. Once
    /// cancelled it reads no further turn, so closing the screen frees a large photo soon.
    nonisolated static func read(image: Data) async -> TextReading? {
        let work = Task.detached(priority: .userInitiated) { () -> TextReading? in
            guard !Task.isCancelled, let picture = StillImageReader.upright(image) else { return nil }
            func lines(_ turn: TextOrientation) throws -> [RecognizedLine] {
                try Task.checkCancellation()
                let orientation = PackageTextChoice.visionOrientation(turn, sensorDegrees: 0)
                return try PackageTextReader.readLines(VNImageRequestHandler(cgImage: picture, orientation: orientation),
                                                       buffer: CGSize(width: picture.width, height: picture.height),
                                                       orientation: orientation)
            }
            do {
                let upright = try lines(.upright)
                let reading = PackageTextChoice.reading(upright: upright, turnsToTry: { RotationAttempts.turns },
                                                        read: { turn in (try? lines(turn)) ?? [] })
                return Task.isCancelled ? nil : reading
            } catch is CancellationError {
                return nil
            } catch {
                Diagnostics.log.notice("package text image failed: \(error.localizedDescription, privacy: .public)")
                return nil
            }
        }
        return await withTaskCancellationHandler { await work.value } onCancel: { work.cancel() }
    }

    /// Starts reading frames for this run, once: after the guidance ended, or at the fallback.
    private func startReading(runNumber: Int, late: Bool) {
        guard phase == .searching, !reading, runNumber == run.withLock({ $0 }) else { return }
        if late { Diagnostics.log.notice("package text guidance end missing; reading started by the fallback") }
        reading = true
    }

    private func show(_ text: String) {
        status = text
        // With VoiceOver an outcome is read from the focus the screen moves to it.
        guard !(UIAccessibility.isVoiceOverRunning && PackageTextChoice.outcomeTakesFocus(phase)) else { return }
        speaker.noticeUntilSaid(text, language: language)
    }

    private func configure() -> Bool {
        if configured { return true }
        guard let camera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: camera),
              session.canAddInput(input), session.canAddOutput(output) else { return false }
        session.beginConfiguration()
        session.sessionPreset = .high
        session.addInput(input)
        output.alwaysDiscardsLateVideoFrames = true
        output.setSampleBufferDelegate(self, queue: queue)
        session.addOutput(output)
        session.commitConfiguration()
        self.camera = camera
        hasTorch = camera.hasTorch && camera.isTorchModeSupported(.on)
        configured = true
        return true
    }

    /// One reading, on the main actor: the core decides whether the text settled.
    private func feed(_ read: [RecognizedLine], orientation: TextOrientation, runNumber: Int) {
        guard reading, runNumber == run.withLock({ $0 }), let settled = stability.feed(lines: read) else { return }
        stop()
        if ChannelSettingsStore().load().haptics {
            haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1, tuning: GuidanceTunings.haptic))
        }
        showList(settled.map(\.text), orientation: orientation)
    }

    private func showList(_ texts: [String], orientation: TextOrientation) {
        lines = texts
        guard !texts.isEmpty else {
            phase = .empty
            show(CoreWording.text(PackageTextKeys.shared.none, language: language))
            return
        }
        // The expired-or-not wording needs today; Calendar.component never fails for these units.
        let calendar = Calendar(identifier: .gregorian), now = Date()
        let today = Gs1Date(year: Int32(calendar.component(.year, from: now)),
                            month: Int32(calendar.component(.month, from: now)),
                            day: Int32(calendar.component(.day, from: now)))
        let wording = ResultWording(language: language, locale: Locale.current, today: today)
        expiry = PackageExpiryParserKt.findPackageExpiry(lines: texts).map {
            PackageExpiryLineKt.packageExpiryLine(wording: wording, expiry: $0)
        }
        phase = .list
        // The count and the turn in the status, then the expiry, as Android says them.
        status = PackageTextChoice.status(count: texts.count, orientation: orientation, language: language)
        // With VoiceOver the status takes focus and is read from it; the expiry follows it.
        guard !UIAccessibility.isVoiceOverRunning else { return }
        speaker.noticeUntilSaid([status, expiry].compactMap { $0 }.joined(separator: " "),
                                               language: language)
    }
}

extension PackageTextReader: AVCaptureVideoDataOutputSampleBufferDelegate {
    /// Runs on the reader's queue; late frames are dropped, so one frame is read at a time. A poor
    /// upright reading is also read turned; only the upright reading's failure is logged, a
    /// turned one that fails counts as no text, as on Android.
    nonisolated func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer,
                                   from connection: AVCaptureConnection) {
        guard let pixels = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        let runNumber = run.withLock { $0 }
        let upright: [RecognizedLine]
        do {
            upright = try Self.readLines(pixels, turn: .upright)
            failures.withLock { $0 = 0 }
        } catch {
            let count = failures.withLock { (value: inout Int) -> Int in value += 1; return value }
            if count % 100 == 1 {
                Diagnostics.log.notice("package text vision failed (\(count, privacy: .public) in a row): \(error.localizedDescription, privacy: .public)")
            }
            return
        }
        let reading = PackageTextChoice.reading(
            upright: upright,
            turnsToTry: { attempts.rotationsToTry(now: ProcessInfo.processInfo.systemUptime) },
            read: { turn in (try? Self.readLines(pixels, turn: turn)) ?? [] }
        )
        attempts.record(reading.orientation)
        Task { @MainActor in self.feed(reading.lines, orientation: reading.orientation, runNumber: runNumber) }
    }

    /// One Vision reading of the frame turned [turn], its lines ordered largest first by the core.
    nonisolated private static func readLines(_ pixels: CVPixelBuffer, turn: TextOrientation) throws -> [RecognizedLine] {
        let orientation = PackageTextChoice.visionOrientation(turn)
        return try readLines(VNImageRequestHandler(cvPixelBuffer: pixels, orientation: orientation),
                             buffer: CGSize(width: CVPixelBufferGetWidth(pixels), height: CVPixelBufferGetHeight(pixels)),
                             orientation: orientation)
    }

    /// One Vision reading of a picture of [buffer] size, read in [orientation].
    nonisolated private static func readLines(_ handler: VNImageRequestHandler, buffer: CGSize,
                                              orientation: CGImagePropertyOrientation) throws -> [RecognizedLine] {
        let size = PackageTextChoice.imageSize(buffer: buffer, orientation: orientation)
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.recognitionLanguages = ["es-ES", "en-US", "pt-BR"]
        request.usesLanguageCorrection = true
        try handler.perform([request])
        let read: [RecognizedLine] = (request.results ?? []).compactMap { observation in
            guard let best = observation.topCandidates(1).first else { return nil }
            return PackageTextChoice.line(text: best.string, topLeft: observation.topLeft,
                                          topRight: observation.topRight, bottomLeft: observation.bottomLeft,
                                          confidence: best.confidence, imageSize: size)
        }
        return PackageTextOrderingKt.orderPackageLines(lines: read, maxLines: PackageTextOrderingKt.MAX_PACKAGE_LINES)
    }
}

/// «Texto del producto»: the title is a heading and takes VoiceOver focus; the status is
/// shown and said; the lines are real checkboxes; «Usar como nombre» opens the name sheet
/// prefilled. Closing it changes nothing.
struct PackageTextView: View {
    @StateObject private var reader = PackageTextReader()
    @State private var checked: Set<Int> = []
    @State private var selectionError: String?
    @State private var nameDraft: String?
    @AccessibilityFocusState private var titleFocused: Bool
    @AccessibilityFocusState private var errorFocused: Bool
    @AccessibilityFocusState private var statusFocused: Bool
    /// Set once the screen goes, so the delayed start never runs the camera after it.
    @State private var closed = false
    let context: String
    /// The image the code came from, read instead of the camera; nil for a camera scan.
    var image: Data?
    /// Whether the torch was lit while the code was scanned.
    var torchLit = false
    /// Saves the name and returns the refusal to show, or nil once saved.
    let save: (String) -> String?
    let close: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // The title as the first heading, as Android's PackageTextActivity.
                    ScreenTitle(Text(ScreenText.of("package_text_title")))
                        .accessibilityFocused($titleFocused)
                    // First under the title, as Android's volumeNoticeLine, while the volume is low.
                    if let line = reader.volumeLine {
                        Text(verbatim: line)
                    }
                    if !context.isEmpty {
                        Text(verbatim: context)
                    }
                    Text(verbatim: reader.status)
                        .accessibilityFocused($statusFocused)
                    if let expiry = reader.expiry {
                        Text(verbatim: expiry)
                    }
                    // The scan screen's «Linterna», while the camera looks for text.
                    if PackageTextChoice.showsTorchSwitch(reader.phase, hasTorch: reader.hasTorch) {
                        Toggle(ScreenText.of("torch_switch"), isOn: Binding(get: { reader.torchOn },
                                                             set: { reader.toggleTorch($0) }))
                    }
                    if reader.phase == .list {
                        ForEach(Array(reader.lines.enumerated()), id: \.offset) { index, line in
                            lineToggle(index: index, line: line)
                        }
                        if let selectionError {
                            Text(verbatim: selectionError)
                                .foregroundStyle(.red)
                                .accessibilityFocused($errorFocused)
                        }
                        Button(ScreenText.of("package_text_use"), action: useAsName)
                            .buttonStyle(.borderedProminent)
                            .frame(minHeight: 48)
                    }
                    // A camera that failed may work on a second try.
                    if [PackageTextReader.Phase.list, .empty, .failed].contains(reader.phase) {
                        Button(ScreenText.of("package_text_again")) {
                            checked = []
                            selectionError = nil
                            reader.start()
                        }
                        .buttonStyle(.bordered)
                        .frame(minHeight: 48)
                    }
                }
                .padding()
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(ScreenText.of("cancel"), action: close)
                }
            }
            .brandToolbar()
        }
        .onAppear {
            closed = false
            // The heading takes focus first, then the guidance is said after it.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                guard !closed else { return }
                titleFocused = true
                reader.use(image: image)
                reader.startTorch(lit: torchLit)
                reader.start()
            }
        }
        .onDisappear {
            closed = true
            reader.leave()
        }
        .onChange(of: reader.phase) { phase in
            guard PackageTextChoice.outcomeTakesFocus(phase) else { return }
            // The outcome, not a checkbox, gets VoiceOver; if it already has it, it is said.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                guard !closed, UIAccessibility.isVoiceOverRunning else { return }
                if statusFocused {
                    UIAccessibility.post(notification: .announcement, argument: reader.status)
                } else {
                    statusFocused = true
                }
            }
        }
        .sheet(isPresented: Binding(get: { nameDraft != nil }, set: { if !$0 { nameDraft = nil } })) {
            NameSheet(text: nameDraft ?? "", save: { name in
                let refusal = save(name)
                if refusal == nil { nameDraft = nil }
                return refusal
            }, cancel: { nameDraft = nil })
        }
    }

    /// A real checkbox: VoiceOver reads the line, then «marcado» or «no marcado» (CVS Checkbox.md).
    private func lineToggle(index: Int, line: String) -> some View {
        let isOn = checked.contains(index)
        return Button {
            if isOn { checked.remove(index) } else { checked.insert(index) }
            selectionError = nil
        } label: {
            HStack(alignment: .firstTextBaseline, spacing: 12) {
                Image(systemName: isOn ? "checkmark.square" : "square")
                    .accessibilityHidden(true)
                Text(verbatim: line)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(minHeight: 48)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: line))
        // As the settings' radio buttons: the role and state are read as the value.
        .accessibilityRemoveTraits(.isButton)
        .accessibilityAddTraits(isOn ? .isSelected : [])
        .accessibilityValue(Text(ScreenText.of(isOn ? "checkbox_checked" : "checkbox_unchecked")))
    }

    /// Nothing checked shows and says «Marca al menos una línea» and opens nothing.
    private func useAsName() {
        guard let name = PackageTextChoice.name(lines: reader.lines, checked: checked) else {
            let text = CoreWording.text(PackageTextKeys.shared.checkOne, language: reader.language)
            selectionError = text
            reader.sayAfterControl(text)
            return
        }
        nameDraft = name
    }
}
