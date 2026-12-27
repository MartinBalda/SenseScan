import SenseScanCore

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

/// The torch rules of a scan.
extension CameraScanner {
    /// Android's onResume: a new torch mode drops the hand choice, so the mode decides the next
    /// scan; the same mode keeps it.
    nonisolated static func handChoiceAfter(previous: TorchMode, now: TorchMode, choice: Bool?) -> Bool? {
        previous == now ? choice : nil
    }

    /// The torch a scan starts with: the hand choice of this visit, else the policy's.
    static func torchAtScanStart(userChoice: Bool?, policyStartsLit: Bool) -> Bool {
        userChoice ?? policyStartsLit
    }

    /// The phrase shown once the torch is off: «Linterna encendida» would now be false, so it
    /// goes; any other phrase is still what the guidance last said.
    static func phraseAfterTorchOff(_ phrase: String, language: WordingLanguage) -> String {
        phrase == CoreWording.text(GuideKeys.shared.torchOn, language: language) ? "" : phrase
    }
}
