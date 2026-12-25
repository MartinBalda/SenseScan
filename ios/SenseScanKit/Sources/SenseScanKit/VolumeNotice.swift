import AVFoundation
import SenseScanCore

// The low system volume notice, as Android's VolumeNotice: a
// line shows while the volume is too low to hear the guidance, and the first check of a visit says
// the low warning, or vibrates for zero, since nothing could be heard.

/// The system volume through the core's rule.
enum SystemVolume {
    /// The iPhone's volume buttons move the output volume in 16 steps.
    static let steps = 16

    /// `AVAudioSession.outputVolume` (0 to 1) as the core's level.
    static func level(outputVolume: Float) -> VolumeLevel {
        let current = Int((min(max(outputVolume, 0), 1) * Float(steps)).rounded())
        return VolumeLevelKt.classifyVolume(current: Int32(current), min: 0, max: Int32(steps))
    }

    /// The visible line, which is also what the warning says; nil for a fine volume.
    static func line(_ level: VolumeLevel, language: WordingLanguage) -> String? {
        if level == VolumeLevel.zero { return CoreWording.text(NoticeKeys.shared.volumeZero, language: language) }
        if level == VolumeLevel.low { return CoreWording.text(NoticeKeys.shared.volumeLow, language: language) }
        return nil
    }

    /// The system volume now.
    static func current() -> VolumeLevel {
        level(outputVolume: AVAudioSession.sharedInstance().outputVolume)
    }
}

/// Android's `warned`: only the first check of a visit warns.
struct VolumeWarning {
    enum Action: Equatable { case speak, vibrate }

    private var warned = false

    mutating func first(_ level: VolumeLevel) -> Action? {
        guard !warned else { return nil }
        warned = true
        if level == VolumeLevel.low { return .speak }
        if level == VolumeLevel.zero { return .vibrate }
        return nil
    }
}

/// The line, kept up to date while the screen watches the volume, and the one warning of the
/// visit. The screen owns one per visit, publishes the line through `onLine`, and decides how to
/// speak and vibrate.
@MainActor
final class VolumeNotice {
    private var line: String? {
        didSet { if line != oldValue { onLine(line) } }
    }
    private var warning = VolumeWarning()
    private var observation: NSKeyValueObservation?
    private let language: WordingLanguage
    private let onLine: (String?) -> Void

    init(language: WordingLanguage, onLine: @escaping (String?) -> Void) {
        self.language = language
        self.onLine = onLine
    }

    /// Shows the line for the volume now and follows it; the first call of the visit returns the
    /// warning to give, with its text.
    func check() -> (action: VolumeWarning.Action, text: String)? {
        let level = SystemVolume.current()
        let text = SystemVolume.line(level, language: language)
        line = text
        watch()
        guard let action = warning.first(level), let text else { return nil }
        return (action, text)
    }

    /// Only the line follows the volume buttons; nothing is said, as on Android.
    private func watch() {
        guard observation == nil else { return }
        observation = AVAudioSession.sharedInstance().observe(\.outputVolume, options: [.new]) { [weak self] _, change in
            guard let volume = change.newValue else { return }
            Task { @MainActor in
                guard let self else { return }
                self.line = SystemVolume.line(SystemVolume.level(outputVolume: volume), language: self.language)
            }
        }
    }

    func stopWatching() {
        observation?.invalidate()
        observation = nil
    }
}
