import CoreHaptics
import os
import SenseScanCore
@_spi(SenseScanApp) import SenseScanLog

/// Plays the core's haptic plans with Core Haptics.
///
/// A plan is Android's `createWaveform` shape: durations that alternate off and on, starting with
/// off, and a `repeatIndex` from which the rest loops (-1 plays once). As Android's
/// `HapticRenderer`, each play cancels what was playing, so a one-shot read pattern is never lost
/// behind a looping one. The core's `HapticDriver` decides when a plan changes.
public final class HapticRenderer {
    private var engine: CHHapticEngine?
    private var players: [CHHapticAdvancedPatternPlayer] = []
    /// The looping plan being played, replayed after an engine reset, which drops its players.
    /// The core's `HapticDriver` sends a plan only when it changes, so nothing else would.
    private var looping: HapticPlan?

    public init() {
        guard CHHapticEngine.capabilitiesForHardware().supportsHaptics,
              let engine = try? CHHapticEngine() else { return }
        // Vibration only: the engine must not take part in the voice's and tones' audio session.
        engine.playsHapticsOnly = true
        engine.isAutoShutdownEnabled = true
        // A reset drops the players: restart the engine, then replay a looping plan.
        engine.resetHandler = { [weak self, weak engine] in
            do {
                try engine?.start()
            } catch {
                DiagnosticLog.log.notice("haptic engine restart failed: \(error.localizedDescription, privacy: .public)")
            }
            DispatchQueue.main.async {
                guard let self, let plan = self.looping else { return }
                self.play(plan)
            }
        }
        self.engine = engine
    }

    /// False on a device without Core Haptics, where `play` does nothing.
    public var isAvailable: Bool { engine != nil }

    public func play(_ plan: HapticPlan) {
        guard let engine else { return }
        stop()
        looping = plan.repeatIndex >= 0 ? plan : nil
        let timings = plan.timingsMillis.map { TimeInterval($0.int64Value) / 1000 }
        let repeatIndex = Int(plan.repeatIndex)
        do {
            try engine.start()
            if repeatIndex < 0 || repeatIndex >= timings.count {
                try start(HapticRenderer.segment(timings, from: 0, to: timings.count), loop: false, after: 0, engine: engine)
            } else {
                let intro = HapticRenderer.segment(timings, from: 0, to: repeatIndex)
                // An intro of only off time has no events, so the loop just starts after it.
                if !intro.events.isEmpty {
                    try start(intro, loop: false, after: 0, engine: engine)
                }
                try start(HapticRenderer.segment(timings, from: repeatIndex, to: timings.count), loop: true,
                          after: intro.duration, engine: engine)
            }
        } catch {
            DiagnosticLog.log.notice("haptic plan failed: \(error.localizedDescription, privacy: .public)")
            // The intro may already be playing when the loop fails; stop it rather than lose it.
            stop()
        }
    }

    /// Lets a pattern that plays once reach its end although the screen closes and this renderer
    /// goes: `stop` no longer knows it. A looping one is still stopped, or it would never end.
    public func leavePlaying() {
        guard looping == nil, let engine, !players.isEmpty else { return }
        let left = players
        players = []
        DispatchQueue.main.asyncAfter(deadline: .now() + HapticRenderer.longestOnce) {
            withExtendedLifetime((engine, left)) {}
        }
    }

    /// Longer than any plan that plays once; the read's two pulses take about half a second.
    private static let longestOnce: TimeInterval = 1

    public func stop() {
        looping = nil
        for player in players {
            try? player.stop(atTime: CHHapticTimeImmediate)
        }
        players = []
    }

    /// The vibration events of `timings[from..<to]`, timed from the segment's start. An index's
    /// parity in the whole plan says whether it is off (even) or on (odd).
    static func segment(_ timings: [TimeInterval], from: Int, to: Int) -> (events: [CHHapticEvent], duration: TimeInterval) {
        var events: [CHHapticEvent] = []
        var time: TimeInterval = 0
        for index in from ..< to {
            let length = timings[index]
            if index % 2 == 1, length > 0 {
                events.append(CHHapticEvent(
                    eventType: .hapticContinuous,
                    parameters: [
                        CHHapticEventParameter(parameterID: .hapticIntensity, value: 1),
                        CHHapticEventParameter(parameterID: .hapticSharpness, value: 0.5),
                    ],
                    relativeTime: time,
                    duration: length
                ))
            }
            time += length
        }
        return (events, time)
    }

    private func start(_ segment: (events: [CHHapticEvent], duration: TimeInterval), loop: Bool,
                       after delay: TimeInterval, engine: CHHapticEngine) throws {
        // loopEnd is the whole segment, trailing off time included, so the pause between
        // pulses survives the loop.
        let pattern = try CHHapticPattern(events: segment.events, parameters: [])
        let player = try engine.makeAdvancedPlayer(with: pattern)
        if loop {
            player.loopEnabled = true
            player.loopEnd = segment.duration
        }
        try player.start(atTime: delay > 0 ? engine.currentTime + delay : CHHapticTimeImmediate)
        players.append(player)
    }
}
