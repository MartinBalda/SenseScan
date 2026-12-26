import AVFoundation
import SenseScanCore
@_spi(SenseScanApp) import SenseScanFeedback

/// Hearing a search sound in «Configuración» without scanning:
/// «Escuchar sonido» plays it for a moment without choosing it. As in «Elegir voz», marking an
/// option plays nothing: iOS does not tell when VoiceOver stops speaking, so the sound ran over
/// «Botón de opción, marcado», and lowered by audio ducking. Marking an option or leaving the
/// screen stops the one playing.
final class SearchSoundPreview {
    /// How long a sound plays: five of the wood block's 0.7 s beats. VoiceOver lowers the start, so
    /// Android's three beats left too little at full volume.
    static let playTime: TimeInterval = 3.5

    private let play: (SearchSound) -> Void
    private let stop: () -> Void
    private let release: () -> Void
    private let schedule: (TimeInterval, @escaping () -> Void) -> Void
    /// Each new sound or stop makes the end already scheduled stale.
    private var turn = 0
    private var playing = false

    init(play: @escaping (SearchSound) -> Void, stop: @escaping () -> Void, release: @escaping () -> Void,
         schedule: @escaping (TimeInterval, @escaping () -> Void) -> Void) {
        self.play = play
        self.stop = stop
        self.release = release
        self.schedule = schedule
    }

    /// The scan's own renderer and sounds.
    convenience init() {
        let player = SearchSoundPlayer()
        self.init(play: { player.play($0) }, stop: { player.stop() },
                  release: { AudioSessionSetup.deactivate() },
                  schedule: { DispatchQueue.main.asyncAfter(deadline: .now() + $0, execute: $1) })
    }

    /// «Escuchar sonido»: plays at once, since VoiceOver says nothing after an action.
    func listen(_ sound: SearchSound) {
        finish()
        playing = true
        play(sound)
        let mine = turn
        schedule(SearchSoundPreview.playTime) { [weak self] in
            guard let self, self.turn == mine else { return }
            self.silence()
        }
    }

    /// Stops the sound. The audio session is kept: the camera or the app voice
    /// may be about to use it.
    func finish() {
        turn += 1
        guard playing else { return }
        playing = false
        stop()
    }

    /// Stops the sound with nothing else about to be heard (an option marked, the app left), so other
    /// apps get their volume back.
    func silence() {
        let wasPlaying = playing
        finish()
        if wasPlaying { release() }
    }
}

/// Plays a search sound as the scan does: the synthesized ping, or the recorded wood block.
private final class SearchSoundPlayer {
    /// Made on the first sound, since most visits to the settings play none.
    private lazy var tone = ToneRenderer()

    func play(_ sound: SearchSound) {
        tone.start()
        if let sample = SearchSoundSample.load(sound) {
            tone.loop(sample)
        } else {
            if sound == .low {
                Diagnostics.log.error("search sound preview: low sample did not load, playing the ping")
            }
            tone.update(CameraScanner.searchTone)
        }
    }

    func stop() { tone.stop() }
}
