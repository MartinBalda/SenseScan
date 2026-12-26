import SenseScanCore

/// The words of the camera guidance, from the shared core: what an app with its own screen both
/// says, with `GuidanceSpeaker`, and shows.
public enum GuidancePhrase {
    /// «Código encontrado», «Centrado», «Escaneado»…
    public static func of(_ event: SpeechEvent, language: WordingLanguage) -> String {
        text(GuideKeys.shared.of(event: event), language: language)
    }

    /// «Izquierda», or «Mueve el teléfono a la izquierda» with `namesPhone`, for the first
    /// direction of a scan, so a new user knows it is the phone that moves.
    public static func of(_ direction: VoiceDirection, namesPhone: Bool = false, language: WordingLanguage) -> String {
        text(namesPhone ? GuideKeys.shared.movePhone(direction: direction) : GuideKeys.shared.direction(direction: direction),
             language: language)
    }

    /// Any phrase of the core's catalog that takes no arguments.
    @_spi(SenseScanApp) public static func text(_ key: PhraseKey, language: WordingLanguage) -> String {
        let noArgs = KotlinArray<AnyObject>(size: 0) { _ in nil }
        return SenseScanWording.shared.catalog.text(key: key, language: language, args: noArgs)
    }
}
