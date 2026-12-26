@preconcurrency import AVFoundation
import os
import SenseScanCore
@_spi(SenseScanApp) import SenseScanLog
import UIKit
import Vision

/// The text printed on a package, as Android's `PackageTextScanner`: the rear camera's frames, one
/// at a time, or an image file, read on the phone with Apple's Vision. The lines come largest first,
/// with the way the text was turned. It shows, says and plays nothing, and never logs the text.
///
/// Used from the main actor, where every callback runs too. It keeps its callbacks, so capture it
/// weakly in them. The app asks for the camera permission before `start()`, and calls `stop()` when
/// its screen goes away.
@MainActor
public final class PackageTextScanner {
    /// Each frame read, with no lines when it has no text. The readings of a held phone still differ:
    /// give their lines to the core's `PackageTextStability`, which says when they settled.
    public var onReading: @MainActor (_ reading: TextReading) -> Void = { _ in }
    /// The torch changed: told as soon as it is asked for, again if the camera refused, with the torch
    /// back as it was, and when `stop()` turns it off.
    public var onTorchChange: @MainActor (_ on: Bool) -> Void = { _ in }
    /// True when the system takes the camera (a call, another app), false when it gives it back.
    /// Nothing is read in between.
    public var onInterruption: @MainActor (_ interrupted: Bool) -> Void = { _ in }
    /// The camera failed while reading: call `stop()`, then `start()` to try again.
    public var onFailure: @MainActor (_ error: AVError?) -> Void = { _ in }

    /// What an `AVCaptureVideoPreviewLayer` shows.
    public let session = AVCaptureSession()

    /// Whether the camera has a torch; known once started.
    public private(set) var hasTorch = false

    /// Whether the torch is lit.
    public private(set) var torchOn = false {
        didSet { if torchOn != oldValue { onTorchChange(torchOn) } }
    }

    private let output = AVCaptureVideoDataOutput()
    private let queue = DispatchQueue(label: "sensescan.package.text")
    private var camera: AVCaptureDevice?
    private var configured = false
    private var running = false
    /// Reads the frames on `queue`, which it is used from.
    private lazy var frames = PackageTextFrames { [weak self] reading, run in
        Task { @MainActor in self?.deliver(reading, run: run) }
    }
    /// Each run's number: what an earlier run still had in flight after a new start is dropped.
    private var run = 0
    /// Each torch request's number: only the last one's answer from the camera counts, and none does
    /// once stopped, which turned the torch off.
    private var torchRequest = 0
    /// Written once in init and read in deinit, which is not on the main actor.
    nonisolated(unsafe) private var observers: [NSObjectProtocol] = []

    public init() {
        let center = NotificationCenter.default
        observers = [
            center.addObserver(forName: AVCaptureSession.wasInterruptedNotification, object: session, queue: .main) { [weak self] _ in
                Task { @MainActor in self?.cameraInterrupted(true) }
            },
            center.addObserver(forName: AVCaptureSession.interruptionEndedNotification, object: session, queue: .main) { [weak self] _ in
                Task { @MainActor in self?.cameraInterrupted(false) }
            },
            center.addObserver(forName: AVCaptureSession.runtimeErrorNotification, object: session, queue: .main) { [weak self] note in
                let error = note.userInfo?[AVCaptureSessionErrorKey] as? AVError
                Task { @MainActor in self?.cameraFailed(error) }
            },
        ]
    }

    deinit {
        observers.forEach(NotificationCenter.default.removeObserver)
        let session = self.session
        queue.async { if session.isRunning { session.stopRunning() } }
    }

    /// Starts reading afresh; false when there is no rear camera or the app may not use it. Hold the
    /// phone upright: a reading's orientation is told from there.
    public func start() -> Bool {
        guard configure() else { return false }
        run += 1
        running = true
        let session = self.session, frames = self.frames, run = self.run
        queue.async {
            frames.begin(run: run)
            if !session.isRunning { session.startRunning() }
        }
        return true
    }

    /// Stops the camera, which turns the torch off; a frame still being read is dropped.
    public func stop() {
        run += 1
        running = false
        torchRequest += 1
        torchOn = false
        let session = self.session
        queue.async { if session.isRunning { session.stopRunning() } }
    }

    /// Turns the torch on or off while the camera runs; `onTorchChange` tells.
    public func setTorch(_ on: Bool) {
        guard running, let camera, hasTorch else { return }
        torchOn = on
        torchRequest += 1
        let request = torchRequest
        queue.async {
            do {
                try camera.lockForConfiguration()
                camera.torchMode = on ? .on : .off
                camera.unlockForConfiguration()
            } catch {
                DiagnosticLog.log.error("package text torch lock failed: \(error.localizedDescription, privacy: .public)")
            }
            let lit = camera.torchMode == .on
            Task { @MainActor [weak self] in
                guard let self, request == self.torchRequest else { return }
                self.torchOn = lit
            }
        }
    }

    /// The text of an image file, also read turned when the upright reading is poor. Nil when it does
    /// not open or the reading fails; no lines when it has no text. Nil too once its task is
    /// cancelled, which reads no further turn, so a large photo is freed soon.
    public nonisolated static func read(_ image: Data) async -> TextReading? {
        let work = Task.detached(priority: .userInitiated) { () -> TextReading? in
            guard !Task.isCancelled, let picture = StillImageReader.upright(image) else { return nil }
            func lines(_ turn: TextOrientation) throws -> [RecognizedLine] {
                try Task.checkCancellation()
                let orientation = PackageTextVision.visionOrientation(turn, sensorDegrees: 0)
                return try PackageTextVision.readLines(VNImageRequestHandler(cgImage: picture, orientation: orientation),
                                                       buffer: CGSize(width: picture.width, height: picture.height),
                                                       orientation: orientation)
            }
            do {
                let upright = try lines(.upright)
                let reading = PackageTextVision.reading(upright: upright, turnsToTry: { RotationAttempts.turns },
                                                        read: { turn in (try? lines(turn)) ?? [] })
                return Task.isCancelled ? nil : reading
            } catch is CancellationError {
                return nil
            } catch {
                DiagnosticLog.log.notice("package text image failed: \(error.localizedDescription, privacy: .public)")
                return nil
            }
        }
        return await withTaskCancellationHandler { await work.value } onCancel: { work.cancel() }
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
        output.setSampleBufferDelegate(frames, queue: queue)
        session.addOutput(output)
        session.commitConfiguration()
        self.camera = camera
        hasTorch = camera.hasTorch && camera.isTorchModeSupported(.on)
        configured = true
        return true
    }

    private func cameraInterrupted(_ interrupted: Bool) {
        guard running else { return }
        DiagnosticLog.log.notice("package text camera interrupted=\(interrupted, privacy: .public)")
        onInterruption(interrupted)
    }

    private func cameraFailed(_ error: AVError?) {
        guard running else { return }
        DiagnosticLog.log.notice("package text camera runtime error \(error?.code.rawValue ?? -1, privacy: .public)")
        onFailure(error)
    }

    private func deliver(_ reading: TextReading, run: Int) {
        guard run == self.run else { return }
        onReading(reading)
    }
}

/// Reads the camera's frames, one at a time since late ones are dropped. Used only on the frame queue.
private final class PackageTextFrames: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate, @unchecked Sendable {
    private let deliver: (_ reading: TextReading, _ run: Int) -> Void
    private var run = 0
    /// Vision failures in a row; one in 100 is logged, never the text.
    private var failures = 0
    /// Which turned readings a poor frame may spend.
    private var attempts = RotationAttempts()

    init(deliver: @escaping (_ reading: TextReading, _ run: Int) -> Void) {
        self.deliver = deliver
    }

    func begin(run: Int) {
        self.run = run
        attempts.reset()
    }

    /// A poor upright reading is also read turned; only the upright reading's failure is logged, a
    /// turned one that fails counts as no text, as on Android.
    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
        guard let pixels = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        let upright: [RecognizedLine]
        do {
            upright = try PackageTextVision.readLines(pixels, turn: .upright)
            failures = 0
        } catch {
            failures += 1
            if failures % 100 == 1 {
                DiagnosticLog.log.notice("package text vision failed (\(self.failures, privacy: .public) in a row): \(error.localizedDescription, privacy: .public)")
            }
            return
        }
        let reading = PackageTextVision.reading(
            upright: upright,
            turnsToTry: { attempts.rotationsToTry(now: ProcessInfo.processInfo.systemUptime) },
            read: { turn in (try? PackageTextVision.readLines(pixels, turn: turn)) ?? [] }
        )
        attempts.record(reading.orientation)
        deliver(reading, run)
    }
}
