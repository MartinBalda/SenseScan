import AVFoundation
import os
import SenseScanCore
@_spi(SenseScanApp) import SenseScanFeedback
@_spi(SenseScanApp) import SenseScanScanner
import SwiftUI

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

    /// Whether to say that a call or another app has the camera.
    static func saysCameraTaken(_ phase: PackageTextReader.Phase, taken: Bool, inFront: Bool) -> Bool {
        phase == .searching && taken && inFront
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
}

/// The reading side of the screen: `PackageTextScanner` reads the frames or the image, the core
/// decides when the lines settled (`PackageTextStability`), and the screen shows them.
@MainActor
final class PackageTextReader: ObservableObject {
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
    /// The image to read instead of the camera.
    private var image: Data?
    /// The image being read, cancelled when the screen closes or starts again.
    private var imageTask: Task<Void, Never>?

    private let scanner = PackageTextScanner()
    private let stability = PackageTextStability()
    private let haptics = HapticRenderer()
    private let speaker = GuidanceSpeaker()
    private var reading = false
    /// Whether SenseScan is in front: leaving it takes the camera too, and nothing is said then.
    private var inFront = true
    /// True while a call or another app has the camera.
    private var cameraTaken = false
    let language = CoreWording.currentLanguage
    /// Each reading run's number, so a guidance or an image of an earlier run changes nothing after
    /// «Escanear texto de nuevo».
    private var run = 0
    /// Android's VolumeNotice on this screen: the line follows the volume; one warning per visit.
    private lazy var volumeNotice = VolumeNotice(language: language) { [weak self] line in
        self?.volumeLine = line
    }

    init() {
        scanner.onReading = { [weak self] in self?.feed($0) }
        scanner.onTorchChange = { [weak self] in self?.torchOn = $0 }
        scanner.onInterruption = { [weak self] in self?.cameraInterrupted($0) }
        scanner.onFailure = { [weak self] _ in self?.cameraFailed() }
    }

    /// The torch as the scan left it, applied once the camera runs.
    func startTorch(lit: Bool) {
        torchWanted = lit
    }

    /// «Linterna» flipped: the torch follows at once and stays so for this visit.
    func toggleTorch(_ on: Bool) {
        torchWanted = on
        scanner.setTorch(on)
    }

    /// The screen reads [image] on every start, never the camera.
    func use(image: Data?) {
        self.image = image
    }

    /// Asks for the camera when needed, then reads; each notice is shown and said.
    func start() {
        run += 1
        stability.reset()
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
        cameraTaken = false
        imageTask?.cancel()
        imageTask = nil
        // A guidance still being said for this run must not start the reading later.
        run += 1
        speaker.stop()
        scanner.stop()
    }

    private func refuse() {
        phase = .failed
        show(CoreWording.text(PackageTextKeys.shared.cameraDenied, language: language))
    }

    /// The camera failed while looking for text: it says so, and «Escanear texto de nuevo» tries again.
    func cameraFailed() {
        guard phase == .searching else { return }
        stop()
        phase = .failed
        show(CoreWording.text(PackageTextKeys.shared.cameraError, language: language))
    }

    /// A call or another app took the camera: the screen says so, and that it goes on by itself. Once
    /// the camera is back, the guidance is said again and the reading starts afresh after it.
    func cameraInterrupted(_ interrupted: Bool) {
        guard phase == .searching, image == nil else { return }
        cameraTaken = interrupted
        run += 1
        reading = false
        stability.reset()
        speaker.stop()
        guard interrupted else {
            // The system turned the torch off with the camera.
            if torchOn { scanner.setTorch(true) }
            guideThenRead(volumeWarning: nil)
            return
        }
        status = ScreenText.of("package_text_interrupted")
        sayCameraTaken()
    }

    private func sayCameraTaken() {
        guard PackageTextChoice.saysCameraTaken(phase, taken: cameraTaken, inFront: inFront) else { return }
        speaker.noticeUntilSaid(status, language: language)
    }

    /// SenseScan left the front.
    func leftFront() {
        inFront = false
    }

    /// SenseScan is in front again. The camera usually comes back a moment later; if a call still has
    /// it by then, that is said, since it was not when the call covered the screen.
    func cameToFront() {
        guard !inFront else { return }
        inFront = true
        let runNumber = run
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) { [weak self] in
            guard let self, runNumber == self.run else { return }
            self.sayCameraTaken()
        }
    }

    private func begin() {
        guard scanner.start() else {
            phase = .failed
            show(CoreWording.text(PackageTextKeys.shared.cameraError, language: language))
            return
        }
        hasTorch = scanner.hasTorch
        // The camera, already running, shows a lit torch as lit.
        if PackageTextChoice.torchStartsLit(wasLitWhileScanning: torchWanted, hasTorch: hasTorch) {
            scanner.setTorch(true)
        }
        phase = .searching
        // Zero vibrates now; low is said after the guidance, before the reading starts.
        let volumeWarning = volumeNotice.check()
        if volumeWarning?.action == .vibrate, ChannelSettingsStore().load().haptics {
            haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1, tuning: GuidanceTunings.haptic))
        }
        guideThenRead(volumeWarning: volumeWarning?.action == .speak ? volumeWarning?.text : nil)
    }

    /// Shows and says the guidance, then the volume warning. The camera already runs, and its readings
    /// count once those were said (or given up), so the list never cuts them.
    private func guideThenRead(volumeWarning sayVolume: String?) {
        let guidance = CoreWording.text(PackageTextKeys.shared.guidance, language: language)
        let runNumber = run
        status = guidance
        speaker.noticeUntilSaid(guidance, language: language) { [weak self] in
            guard let self else { return }
            guard let sayVolume, self.phase == .searching, runNumber == self.run else {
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
    }

    /// «Leyendo el texto…», only shown since the outcome is said, then the list, or why there
    /// is none. A reading that ends after the screen closed or started again is dropped.
    private func readImage(_ image: Data) {
        phase = .searching
        status = ScreenText.of("package_text_reading")
        let runNumber = run
        imageTask?.cancel()
        imageTask = Task { @MainActor [weak self] in
            let reading = await PackageTextScanner.read(image)
            guard let self, runNumber == self.run else { return }
            guard let reading else {
                self.phase = .failed
                self.show(CoreWording.text(PackageTextKeys.shared.readError, language: self.language))
                return
            }
            self.showList(reading.lines.map(\.text), orientation: reading.orientation)
        }
    }

    /// Counts the camera's readings from here on for this run, once: after the guidance ended, or at the fallback.
    private func startReading(runNumber: Int, late: Bool) {
        guard phase == .searching, !reading, runNumber == run else { return }
        if late { Diagnostics.log.notice("package text guidance end missing; reading started by the fallback") }
        reading = true
    }

    private func show(_ text: String) {
        status = text
        // With VoiceOver an outcome is read from the focus the screen moves to it.
        guard !(UIAccessibility.isVoiceOverRunning && PackageTextChoice.outcomeTakesFocus(phase)) else { return }
        speaker.noticeUntilSaid(text, language: language)
    }

    /// One reading of a frame: the core decides whether the text settled.
    private func feed(_ read: TextReading) {
        guard reading, let settled = stability.feed(lines: read.lines) else { return }
        stop()
        if ChannelSettingsStore().load().haptics {
            haptics.play(HapticPlanKt.planHaptics(state: .decoded, proximity: 1, tuning: GuidanceTunings.haptic))
        }
        showList(settled.map(\.text), orientation: read.orientation)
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
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.willResignActiveNotification)) { _ in
            reader.leftFront()
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in
            reader.cameToFront()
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
