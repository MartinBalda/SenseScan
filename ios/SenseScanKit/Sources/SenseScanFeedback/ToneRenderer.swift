import AVFoundation
import os
import SenseScanCore
@_spi(SenseScanApp) import SenseScanLog
import UIKit

/// Plays the core's audio cue plans as one continuous sine, or loops a
/// recorded search sound in their place.
///
/// A port of Android's `ToneRenderer`: the oscillator runs from `start()` to `stop()`, `update`
/// only swaps the plan, and the carrier and pulse phases keep running across plans, so a new plan
/// never clicks. A pulse is on for half its period with 8 ms raised-cosine ramps, and a glide
/// slides up to three semitones across the on part.
public final class ToneRenderer {
    /// The plan in plain values, read on the audio thread.
    @_spi(SenseScanApp) public struct Tone {
        var frequencyHz: Float
        var leftGain: Float
        var rightGain: Float
        var pulseHz: Float
        /// 1 slides up, -1 slides down, 0 keeps the pitch.
        var glide: Float

        public static let silent = Tone(frequencyHz: 440, leftGain: 0, rightGain: 0, pulseHz: 0, glide: 0)

        init(frequencyHz: Float, leftGain: Float, rightGain: Float, pulseHz: Float, glide: Float) {
            self.frequencyHz = frequencyHz
            self.leftGain = leftGain
            self.rightGain = rightGain
            self.pulseHz = pulseHz
            self.glide = glide
        }

        public init(_ plan: AudioCuePlan) {
            let glide: Float = plan.glide == GlideDirection.up ? 1 : (plan.glide == GlideDirection.down ? -1 : 0)
            self.init(frequencyHz: plan.frequencyHz, leftGain: plan.leftGain, rightGain: plan.rightGain,
                      pulseHz: plan.pulseHz, glide: glide)
        }
    }

    private static let dutyCycle: Float = 0.5
    private static let attackSeconds: Float = 0.008
    private static let releaseSeconds: Float = 0.008
    private static let glideSemitones: Float = 3
    private static let amplitude: Float = 0.85

    private let engine = AVAudioEngine()
    private var source: AVAudioSourceNode?
    /// Plays the sample of `loop(_:)`; attached once one is asked for.
    private let player = AVAudioPlayerNode()
    private var playerConnected = false
    /// The sample `player` loops, or nil while the plan plays.
    private var looping: AVAudioPCMBuffer?
    private let plan = OSAllocatedUnfairLock(initialState: Tone.silent)
    /// Between start() and stop(). The engine stops itself on a route change (headphones
    /// connected mid-scan) or after a call, so it is restarted while this holds.
    private var wanted = false
    private var observers: [NSObjectProtocol] = []

    public init() {
        let center = NotificationCenter.default
        observers = [
            center.addObserver(forName: .AVAudioEngineConfigurationChange, object: engine, queue: .main) { [weak self] _ in
                self?.restartIfWanted()
            },
            center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
                let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
                guard raw == AVAudioSession.InterruptionType.ended.rawValue else { return }
                self?.restartIfWanted()
            },
        ]
    }

    deinit {
        observers.forEach(NotificationCenter.default.removeObserver)
    }

    /// Swaps the plan, and ends a sample from `loop(_:)`.
    public func update(_ plan: AudioCuePlan) { update(Tone(plan)) }

    @_spi(SenseScanApp) public func update(_ tone: Tone) {
        stopLoop()
        plan.withLock { $0 = tone }
    }

    /// Loops a recorded sample in place of the plan, until the next `update`, as Android's
    /// `loopSample`: passing the same buffer again keeps its place, so the scan can push it on
    /// every frame. Used for «Sonido grave»; the mixer converts its rate to the output's.
    public func loop(_ sample: AVAudioPCMBuffer) {
        plan.withLock { $0 = .silent }
        guard engine.isRunning else { return }
        if looping === sample, player.isPlaying { return }
        if player.engine == nil { engine.attach(player) }
        if looping?.format != sample.format || !playerConnected {
            engine.connect(player, to: engine.mainMixerNode, format: sample.format)
            playerConnected = true
        }
        player.stop()
        player.scheduleBuffer(sample, at: nil, options: .loops)
        player.play()
        looping = sample
    }

    private func stopLoop() {
        guard looping != nil else { return }
        player.stop()
        looping = nil
    }

    public func start() {
        wanted = true
        guard !engine.isRunning else { return }
        AudioSessionSetup.activate()
        if source == nil { attachSource() }
        do {
            try engine.start()
        } catch {
            DiagnosticLog.log.notice("tone engine start failed: \(error.localizedDescription, privacy: .public)")
        }
    }

    public func stop() {
        wanted = false
        update(.silent)
        engine.stop()
    }

    private func restartIfWanted() {
        guard wanted, !engine.isRunning else { return }
        // The player stopped with the engine but may still say it plays: the next loop(_:)
        // schedules the sample again.
        player.stop()
        looping = nil
        start()
    }

    /// Whether the cues should be panned. A single speaker, or the system's Mono Audio setting,
    /// cannot carry left and right, so the core switches to pulses and glides instead, as Android's
    /// `AudioOutputDetector` does.
    public static func currentOutputMode() -> AudioOutputMode {
        if UIAccessibility.isMonoAudioEnabled { return .mono }
        let stereoPorts: Set<AVAudioSession.Port> = [.headphones, .bluetoothA2DP, .bluetoothLE, .usbAudio, .airPlay, .carAudio]
        let outputs = AVAudioSession.sharedInstance().currentRoute.outputs
        return outputs.contains { stereoPorts.contains($0.portType) } ? .stereo : .mono
    }

    private func attachSource() {
        let output = engine.outputNode.inputFormat(forBus: 0)
        let sampleRate = Float(output.sampleRate > 0 ? output.sampleRate : 44_100)
        guard let format = AVAudioFormat(standardFormatWithSampleRate: Double(sampleRate), channels: 2) else { return }
        var phase: Double = 0
        var pulsePhase: Float = 0
        let plan = self.plan

        let node = AVAudioSourceNode(format: format) { _, _, frameCount, audioBufferList -> OSStatus in
            let tone = plan.withLock { $0 }
            let buffers = UnsafeMutableAudioBufferListPointer(audioBufferList)
            guard buffers.count >= 2,
                  let left = buffers[0].mData?.assumingMemoryBound(to: Float.self),
                  let right = buffers[1].mData?.assumingMemoryBound(to: Float.self)
            else { return noErr }
            for frame in 0 ..< Int(frameCount) {
                let frequency = ToneRenderer.instantaneousFrequency(tone, pulsePhase: pulsePhase)
                let envelope = ToneRenderer.pulseEnvelope(pulseHz: tone.pulseHz, pulsePhase: pulsePhase)
                let carrier = Float(sin(2 * Double.pi * phase))
                left[frame] = carrier * envelope * tone.leftGain * ToneRenderer.amplitude
                right[frame] = carrier * envelope * tone.rightGain * ToneRenderer.amplitude
                phase += Double(frequency / sampleRate)
                if phase >= 1 { phase -= 1 }
                if tone.pulseHz > 0 {
                    pulsePhase += tone.pulseHz / sampleRate
                    if pulsePhase >= 1 { pulsePhase -= 1 }
                }
            }
            return noErr
        }
        engine.attach(node)
        engine.connect(node, to: engine.mainMixerNode, format: format)
        source = node
    }

    private static func instantaneousFrequency(_ tone: Tone, pulsePhase: Float) -> Float {
        guard tone.pulseHz > 0, tone.glide != 0 else { return tone.frequencyHz }
        let fraction = min(max(pulsePhase / dutyCycle, 0), 1)
        return tone.frequencyHz * powf(2, fraction * glideSemitones * tone.glide / 12)
    }

    private static func pulseEnvelope(pulseHz: Float, pulsePhase: Float) -> Float {
        guard pulseHz > 0 else { return 1 }
        let attack = min(max(attackSeconds * pulseHz, 0), dutyCycle / 2)
        let release = min(max(releaseSeconds * pulseHz, 0), dutyCycle / 2)
        if pulsePhase < attack { return raisedCosine(pulsePhase / attack) }
        if pulsePhase < dutyCycle - release { return 1 }
        if pulsePhase < dutyCycle { return raisedCosine((dutyCycle - pulsePhase) / release) }
        return 0
    }

    private static func raisedCosine(_ x: Float) -> Float { 0.5 * (1 - cosf(Float.pi * x)) }
}

/// The one audio session the voice and the tones share: heard with the ring switch on silent,
/// lowering other apps' audio while SenseScan guides, and giving it back when the scan ends.
/// The tones and the voice take it by themselves; whoever uses them gives it back with `deactivate()`.
public enum AudioSessionSetup {
    private static var active = false
    /// True from deactivate() until the next activate(): a deactivation retry must not release
    /// the session a new scan has just taken.
    private static var releasing = false
    private static var observers: [NSObjectProtocol] = []
    private static let log = DiagnosticLog.log

    /// Marked active only when it worked, so a failed activation (a call in progress) is tried
    /// again on the next phrase or tone.
    @_spi(SenseScanApp) public static func activate() {
        observeSystemResets()
        releasing = false
        guard !active else { return }
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [.duckOthers])
            try session.setActive(true)
            active = true
        } catch {
            log.notice("audio session activation failed: \(error.localizedDescription, privacy: .public)")
        }
    }

    /// Ducking lasts while the session is active, so other apps' audio returns to full volume
    /// only once it is deactivated.
    /// It fails with «busy» while the voice is still winding down, so it is retried a few times
    /// rather than leaving other apps ducked.
    public static func deactivate() {
        releasing = true
        release(attemptsLeft: 3)
    }

    private static func release(attemptsLeft: Int) {
        guard releasing, active else { return }
        do {
            try AVAudioSession.sharedInstance().setActive(false, options: [.notifyOthersOnDeactivation])
            active = false
            releasing = false
        } catch {
            log.notice("audio session release failed: \(error.localizedDescription, privacy: .public)")
            guard attemptsLeft > 1 else { return }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { release(attemptsLeft: attemptsLeft - 1) }
        }
    }

    /// The system deactivates the session during a call or Siri, and a media-services reset
    /// discards it; either way the next activate sets it up again.
    private static func observeSystemResets() {
        guard observers.isEmpty else { return }
        let center = NotificationCenter.default
        observers = [
            center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { note in
                let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
                guard raw == AVAudioSession.InterruptionType.began.rawValue else { return }
                active = false
            },
            center.addObserver(forName: AVAudioSession.mediaServicesWereResetNotification, object: nil, queue: .main) { _ in
                active = false
            },
        ]
    }
}
