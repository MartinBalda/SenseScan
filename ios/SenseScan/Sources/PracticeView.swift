import CoreHaptics
import SenseScanCore
@_spi(SenseScanApp) import SenseScanFeedback
@_spi(SenseScanApp) import SenseScanKit
import SwiftUI

/// The practice screen's sections that answer a press with a VoiceOver announcement.
enum PracticeSection { case tones, distance, patterns, phrases, directions }

/// When a press's result is announced with VoiceOver. VoiceOver reads a button again before its
/// result; after trying a timing per section, testing kept a short
/// wait and then cutting VoiceOver: at once, the result itself was cut.
enum PracticeFeedback: Equatable {
    /// Waits for VoiceOver to finish with the button, then queues behind it (the old timing).
    case queuedAfterControl
    /// Interrupts whatever VoiceOver is saying, after this many seconds.
    case interrupting(after: TimeInterval)

    /// Tone buttons change their label, which reads well, so they keep the old timing.
    static func of(_ section: PracticeSection) -> PracticeFeedback {
        switch section {
        case .tones: return .queuedAfterControl
        case .distance, .patterns, .phrases, .directions: return .interrupting(after: 0.15)
        }
    }
}

/// Posts the practice screen's announcements with VoiceOver. A newer press or leaving the
/// screen drops one still waiting, so stale phrases never cut the current one.
final class PracticeAnnouncer {
    private let voiceOverRunning: () -> Bool
    private let post: (String, Bool) -> Void
    private let schedule: (TimeInterval, @escaping () -> Void) -> Void
    private var generation = 0

    init(voiceOverRunning: @escaping () -> Bool = { UIAccessibility.isVoiceOverRunning },
         post: @escaping (String, Bool) -> Void = PracticeAnnouncer.postToVoiceOver,
         schedule: @escaping (TimeInterval, @escaping () -> Void) -> Void = PracticeAnnouncer.afterDelay) {
        self.voiceOverRunning = voiceOverRunning
        self.post = post
        self.schedule = schedule
    }

    /// Announces `text` at the feedback's timing; false without VoiceOver, so the caller can use
    /// the app voice. The only place that decides whether VoiceOver is on.
    @discardableResult
    func announce(_ text: String, feedback: PracticeFeedback) -> Bool {
        guard voiceOverRunning() else { return false }
        generation += 1
        let mine = generation
        let (delay, queued): (TimeInterval, Bool) = switch feedback {
        case .queuedAfterControl: (GuidanceSpeaker.controlFeedbackDelay, true)
        case let .interrupting(after): (after, false)
        }
        let send = { [weak self] in
            guard let self, self.generation == mine else { return }
            self.post(text, queued)
        }
        if delay == 0 { send() } else { schedule(delay, send) }
        return true
    }

    /// Drops an announcement still waiting.
    func cancel() { generation += 1 }

    /// Without a speech language, as the scan's own announcements: VoiceOver keeps the user's voice.
    static func postToVoiceOver(_ text: String, queued: Bool) {
        UIAccessibility.post(notification: .announcement, argument: NSAttributedString(
            string: text, attributes: [.accessibilitySpeechQueueAnnouncement: queued]))
    }

    static func afterDelay(_ delay: TimeInterval, _ run: @escaping () -> Void) {
        DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: run)
    }
}

/// What the practice screen plays; the live one drives the same renderers as a scan.
protocol PracticeOutputs: AnyObject {
    var canVibrate: Bool { get }
    func playTone(pan: Float, pitch: Float)
    func stopTone()
    func vibrate(_ state: GuidanceState, proximity: Float)
    func stopVibration()
    func say(_ text: String, feedback: PracticeFeedback)
    /// A press's result, with VoiceOver only; without it the screen's own text already shows it.
    func announce(_ text: String, feedback: PracticeFeedback)
    func stopSpeech()
}

/// The scan's own tone, vibration and voice, as Android's PracticeActivity uses them: the core's
/// cue plan for a tone at a position, its haptic plan through a sequencer for each pattern, and
/// the guide's phrases.
final class LivePracticeOutputs: PracticeOutputs {
    private let tone = ToneRenderer()
    private let haptics = HapticRenderer()
    /// As Android: a sequencer, not the scan's driver, so pressing the same pattern twice plays it again.
    private let sequencer = HapticSequencer(gapMillis: 150)
    private let speaker = GuidanceSpeaker()
    private let announcer = PracticeAnnouncer()
    private let language: WordingLanguage

    init(language: WordingLanguage) { self.language = language }

    var canVibrate: Bool { CHHapticEngine.capabilitiesForHardware().supportsHaptics }

    func playTone(pan: Float, pitch: Float) {
        let plan = AudioCuePlanKt.planAudioCue(cue: GuidanceCue(pan: pan, pitch: pitch, proximity: 0),
                                               outputMode: ToneRenderer.currentOutputMode(),
                                               tuning: GuidanceTunings.audio)
        tone.update(ToneRenderer.Tone(plan))
        tone.start()
    }

    func stopTone() { tone.stop() }

    func vibrate(_ state: GuidanceState, proximity: Float) {
        let plan = HapticPlanKt.planHaptics(state: state, proximity: proximity, tuning: GuidanceTunings.haptic)
        haptics.play(sequencer.next(state: state, plan: plan))
    }

    func stopVibration() {
        haptics.stop()
        sequencer.reset()
    }

    /// The voice that guides the camera: the app voice without VoiceOver or once one was chosen,
    /// else a VoiceOver announcement at the section's timing.
    func say(_ text: String, feedback: PracticeFeedback) {
        if speaker.guidesWithAppVoice(language: language) || !announcer.announce(text, feedback: feedback) {
            speaker.speakGuidance(text, language: language)
        }
    }

    /// A phrase a chosen voice is still saying is cut, so VoiceOver is heard alone.
    func announce(_ text: String, feedback: PracticeFeedback) {
        if announcer.announce(text, feedback: feedback) { speaker.stop() }
    }

    /// Also drops a phrase still waiting to be announced. One VoiceOver is already saying cannot be
    /// taken back.
    func stopSpeech() {
        announcer.cancel()
        speaker.stop()
    }
}

/// The practice screen's state, Android's PracticeActivity without its views, so the tests read
/// the same labels and announcements VoiceOver gets.
@MainActor
final class PracticeModel: ObservableObject {
    enum Axis { case pan, pitch }

    /// One «Reproducir tono» button: where its tone sits and the name of that place.
    struct TonePosition: Hashable {
        let axis: Axis
        let index: Int
        let pan: Float
        let pitch: Float
        let nameKey: String
    }

    /// Nine named places from far left to far right (`practice_pan_0` to `_8`).
    static let panPositions = 9
    /// Five named heights from the bottom of the frame to the top (`practice_pitch_0` to `_4`).
    static let pitchPositions = 5
    /// Five named distances from far away to close enough to read (`practice_proximity_0` to `_4`).
    static let proximityPositions = 5
    /// One press of «Acercar» or «Alejar» moves to the next named distance.
    static let proximityStep = 1 / Float(proximityPositions - 1)

    let language: WordingLanguage
    private let outputs: PracticeOutputs
    @Published private(set) var playing: TonePosition?
    @Published private(set) var proximity: Float = 0.5
    /// The pattern vibrating, nil when none.
    @Published private(set) var pattern: GuidanceState?

    init(outputs: PracticeOutputs, language: WordingLanguage) {
        self.outputs = outputs
        self.language = language
    }

    /// Every label on the screen, in the model's language, so headings, buttons and announcements agree.
    func text(_ key: String) -> String { GuideText.label(key, language) }
    private func text(_ key: String, _ argument: String) -> String {
        String(format: text(key), argument)
    }

    /// Nine positions from far left to far right at the middle pitch, and five from the top of
    /// the frame to the bottom at the centre, as Android.
    func tones(_ axis: Axis) -> [TonePosition] {
        switch axis {
        case .pan:
            // Pan runs from -1 (far left) to 1 (far right); place N is named practice_pan_N.
            let spacing = 2 / Float(PracticeModel.panPositions - 1)
            return (0 ..< PracticeModel.panPositions).map {
                TonePosition(axis: .pan, index: $0, pan: -1 + Float($0) * spacing, pitch: 0.5,
                             nameKey: "practice_pan_\($0)")
            }
        case .pitch:
            // Buttons go top to bottom, but heights are named bottom to top (practice_pitch_0 is
            // the bottom), so button `row` plays height `top - row`.
            let top = PracticeModel.pitchPositions - 1
            return (0 ..< PracticeModel.pitchPositions).map { row in
                let height = top - row
                return TonePosition(axis: .pitch, index: row, pan: 0, pitch: Float(height) / Float(top),
                                    nameKey: "practice_pitch_\(height)")
            }
        }
    }

    func label(_ position: TonePosition) -> String {
        text(playing == position ? "stop_tone_position %@" : "play_tone_position %@", text(position.nameKey))
    }

    /// Plays the tone, or stops it when it is the one playing; the result is announced.
    func toggle(_ position: TonePosition) -> String {
        if playing == position {
            outputs.stopTone()
            playing = nil
            return text("tone_stopped_announcement")
        }
        outputs.stopTone()
        outputs.playTone(pan: position.pan, pitch: position.pitch)
        playing = position
        return text("tone_playing_announcement %@", text(position.nameKey))
    }

    var proximityText: String {
        let index = Int((proximity / PracticeModel.proximityStep).rounded())
        return text("proximity_label %@", text("practice_proximity_\(index)"))
    }

    var stateText: String {
        guard let pattern else { return text("state_label %@", text("state_none")) }
        return text("state_label %@", text(PracticeModel.patternKey(pattern)))
    }

    static func patternKey(_ state: GuidanceState) -> String {
        switch state {
        case .sighted: return "state_sighted"
        case .aligned: return "state_aligned"
        case .decoded: return "state_decoded"
        case .searching: return "state_searching"
        // Kotlin enums reach Swift as classes, so a default is required; the core has no other state.
        default: return "state_searching"
        }
    }

    /// «Acercar el código» or «Alejar el código»: replays the pattern playing, or the search one,
    /// at the new distance; one announcement says both.
    func step(closer: Bool) -> String {
        let next = proximity + (closer ? PracticeModel.proximityStep : -PracticeModel.proximityStep)
        proximity = min(1, max(0, next))
        let state = play(pattern ?? .searching)
        return "\(proximityText). \(state)"
    }

    /// Vibrates the pattern and says which; without vibration, says so.
    func play(_ state: GuidanceState) -> String {
        guard outputs.canVibrate else { return text("vibration_unavailable") }
        outputs.vibrate(state, proximity: proximity)
        pattern = state
        return stateText
    }

    func stopVibration() -> String {
        outputs.stopVibration()
        pattern = nil
        return stateText
    }

    /// A guidance phrase, always said here, even the «Escaneado» a scan leaves to VoiceOver.
    func say(_ event: SpeechEvent, in section: PracticeSection) {
        outputs.say(CoreWording.text(GuideKeys.shared.of(event: event), language: language),
                    feedback: PracticeFeedback.of(section))
    }

    func sayDirection(_ direction: VoiceDirection) {
        outputs.say(CoreWording.text(GuideKeys.shared.direction(direction: direction), language: language),
                    feedback: PracticeFeedback.of(.directions))
    }

    /// A press's result at its section's timing (`PracticeFeedback.of`).
    func announce(_ text: String, in section: PracticeSection) {
        outputs.announce(text, feedback: PracticeFeedback.of(section))
    }

    /// Leaving the screen, or the app going to the background, stops everything, as Android's onPause.
    func pause() {
        outputs.stopTone()
        playing = nil
        outputs.stopVibration()
        pattern = nil
        outputs.stopSpeech()
    }
}

/// «Practicar sonidos y vibraciones», Android's PracticeActivity, for VoiceOver first: headings,
/// a short explanation under each, and buttons whose result is announced.
struct PracticeView: View {
    @StateObject private var model: PracticeModel
    @Environment(\.scenePhase) private var scenePhase
    @AccessibilityFocusState private var titleFocused: Bool
    @State private var focusedOnce = false
    /// Opens at the last button instead of the title: CI's `practice-end` screenshot only.
    private let scrolledToEnd: Bool
    private static let endID = "practice-end"
    /// After the push animation, so the scroll view has its final size. `ScreenshotReady.delay`
    /// is longer, so the capture comes after the scroll.
    static let scrollToEndDelay: TimeInterval = 0.5

    init(scrolledToEnd: Bool = false) {
        self.scrolledToEnd = scrolledToEnd
        let language = CoreWording.currentLanguage
        _model = StateObject(wrappedValue: PracticeModel(outputs: LivePracticeOutputs(language: language),
                                                         language: language))
    }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    ScreenTitle(Text(AppText.of("practice")))
                        .accessibilityFocused($titleFocused)
                    explanation("tone_toggle_explanation")

                    section("horizontal_stepper_heading", "horizontal_stepper_explanation")
                    toneButtons(.pan)
                    section("vertical_stepper_heading", "vertical_stepper_explanation")
                    toneButtons(.pitch)

                    section("proximity_stepper_heading", "proximity_stepper_explanation")
                    Text(verbatim: model.proximityText)
                    // A pair centres its labels, as Android's practice layout.
                    HStack {
                        action("move_code_closer", .distance, centred: true) { model.step(closer: true) }
                        action("move_code_farther", .distance, centred: true) { model.step(closer: false) }
                    }

                    section("state_selector_heading", "state_selector_explanation")
                    Text(verbatim: model.stateText)
                    ForEach([GuidanceState.searching, .sighted, .aligned, .decoded], id: \.self) { state in
                        action(PracticeModel.patternKey(state), .patterns) { model.play(state) }
                    }
                    action("stop_vibration", .patterns) { model.stopVibration() }

                    section("speech_section_heading", "speech_section_explanation")
                    ForEach(PracticeView.phrases, id: \.key) { phrase in
                        button(model.text(phrase.key)) { model.say(phrase.event, in: .phrases) }
                    }

                    section("direction_section_heading", "direction_section_explanation")
                    ForEach(PracticeView.directions, id: \.key) { cue in
                        button(model.text(cue.key)) { model.sayDirection(cue.direction) }
                    }
                    button(model.text("speak_too_close")) { model.say(.codeTooClose, in: .directions) }
                        .id(PracticeView.endID)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding()
            }
            .onAppear {
                guard scrolledToEnd else { return }
                DispatchQueue.main.asyncAfter(deadline: .now() + PracticeView.scrollToEndDelay) {
                    proxy.scrollTo(PracticeView.endID, anchor: .bottom)
                }
            }
        }
        .brandToolbar()
        .onAppear {
            guard !focusedOnce, !scrolledToEnd else { return }
            focusedOnce = true
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { titleFocused = true }
        }
        .onDisappear { model.pause() }
        .onChange(of: scenePhase) { phase in
            if phase != .active { model.pause() }
        }
    }

    private struct Phrase { let key: String; let event: SpeechEvent }
    private struct Direction { let key: String; let direction: VoiceDirection }

    private static let phrases = [
        Phrase(key: "speak_code_sighted", event: .codeSighted), Phrase(key: "speak_code_aligned", event: .codeAligned),
        Phrase(key: "speak_code_decoded", event: .codeDecoded), Phrase(key: "speak_code_lost", event: .codeLost),
    ]
    private static let directions = [
        Direction(key: "speak_direction_left", direction: .left), Direction(key: "speak_direction_right", direction: .right),
        Direction(key: "speak_direction_up", direction: .up), Direction(key: "speak_direction_down", direction: .down),
        Direction(key: "speak_direction_closer", direction: .closer),
    ]

    private func section(_ heading: String, _ explanationKey: String) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(verbatim: model.text(heading))
                .font(.title3.weight(.semibold))
                .accessibilityAddTraits(.isHeader)
                .padding(.top, 12)
            explanation(explanationKey)
        }
    }

    private func explanation(_ key: String) -> some View {
        Text(verbatim: model.text(key)).fixedSize(horizontal: false, vertical: true)
    }

    private func toneButtons(_ axis: PracticeModel.Axis) -> some View {
        ForEach(model.tones(axis), id: \.self) { position in
            action(verbatim: model.label(position), .tones) { model.toggle(position) }
        }
    }

    private func action(_ key: String, _ section: PracticeSection, centred: Bool = false,
                        _ run: @escaping () -> String) -> some View {
        action(verbatim: model.text(key), section, centred: centred, run)
    }

    /// A button whose result is announced, as Android's announceForAccessibility after a press,
    /// at its section's timing.
    private func action(verbatim title: String, _ section: PracticeSection, centred: Bool = false,
                        _ run: @escaping () -> String) -> some View {
        button(title, centred: centred) { model.announce(run(), in: section) }
    }

    /// Every practice button: full width and at least 44 points high. Its label is at the start,
    /// as Android's, except the closer/farther pair, which passes
    /// `centred`. The bordered style centres a label's second and later lines, so the text sets
    /// its own alignment too.
    private func button(_ title: String, centred: Bool = false,
                        _ run: @escaping () -> Void) -> some View {
        Button(action: run) {
            Text(verbatim: title)
                .multilineTextAlignment(centred ? .center : .leading)
                .frame(maxWidth: .infinity, minHeight: 44, alignment: centred ? .center : .leading)
        }
        .buttonStyle(.bordered)
    }
}
