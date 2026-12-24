import Foundation

/// «Elegir voz» as the iPhone's own Settings lists voices: a double tap marks a voice and plays nothing, so
/// VoiceOver's «marcado» is heard alone; «Escuchar muestra», a custom action on each voice (and a
/// button beside it on screen), plays its sample at once, since VoiceOver says nothing after an
/// action. iOS gives no way to know when VoiceOver stops speaking, so Android's wait for the screen
/// reader cannot be ported. Nothing is saved here: «Aceptar» keeps [marked].
final class VoicePreview {
    /// The voice marked in the list: an identifier, or nil for «Predeterminada del sistema».
    private(set) var marked: String?

    private let play: (String?) -> Void
    private let stop: () -> Void

    init(stored: String?, play: @escaping (String?) -> Void, stop: @escaping () -> Void) {
        marked = stored
        self.play = play
        self.stop = stop
    }

    /// Marks `identifier`; a sample still playing stops.
    func tap(_ identifier: String?) {
        marked = identifier
        stop()
    }

    /// «Escuchar muestra»: plays the sample in `identifier` at once, cutting the one before,
    /// without marking it.
    func listen(_ identifier: String?) {
        stop()
        play(identifier)
    }

    /// «Aceptar», «Cancelar» or the sheet closing: a sample still playing stops.
    func finish() {
        stop()
    }
}
