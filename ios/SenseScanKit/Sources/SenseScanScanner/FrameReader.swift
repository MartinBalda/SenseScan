import AVFoundation
import QuartzCore
@_spi(SenseScanApp) import SenseScanLog

/// Turns each camera frame into the codes the guidance follows, whatever library reads them. Codes
/// nobody has read yet are found by the core locator, so the guidance can lead the user to them;
/// Vision tries those, and the frame's light is measured for the torch.
@_spi(SenseScanApp) public final class FrameReader: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
    public typealias SecondRead = (_ pixels: CVPixelBuffer, _ boxes: [CGRect]) -> [DetectedCode]

    private let reader: any CodeReader
    private let secondRead: SecondRead
    private let deliver: @Sendable ([DetectedCode]) -> Void
    /// Frames the reader failed on in a row; one failure in every 100 is logged (the 1st, 101st…), so a broken
    /// detector does not flood the USB log the device tests read.
    private var failures = 0
    /// Frames the locator searched; its cost is logged on the 1st and every 100th.
    private var locatorRuns = 0

    /// When Vision, the second reader, may run.
    private var secondReader = SecondReaderSchedule()

    /// Each 5th frame's mean luma, for the torch.
    private let luma: @Sendable (Int) -> Void
    private var frames = 0

    /// Off while the scan is paused under «Ayuda» or «Configuración»: the session keeps running
    /// there, but its frames are not read. Set on the main actor, read on the frame queue.
    private let gate = NSLock()
    private var reading = true

    public func setReading(_ on: Bool) {
        gate.lock(); reading = on; gate.unlock()
    }

    private var isReading: Bool {
        gate.lock(); defer { gate.unlock() }
        return reading
    }

    public convenience init(reader: any CodeReader, deliver: @escaping @Sendable ([DetectedCode]) -> Void,
                            luma: @escaping @Sendable (Int) -> Void) {
        self.init(reader: reader, secondRead: { SecondReader.read($0, around: $1) }, deliver: deliver, luma: luma)
    }

    init(reader: any CodeReader,
         secondRead: @escaping SecondRead,
         deliver: @escaping @Sendable ([DetectedCode]) -> Void,
         luma: @escaping @Sendable (Int) -> Void) {
        self.reader = reader
        self.secondRead = secondRead
        self.deliver = deliver
        self.luma = luma
    }

    /// Runs on the frame queue; the output drops late frames, so one frame is read at a time.
    public func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
        read(sampleBuffer)
    }

    /// Only frames with codes are handed on; CameraScanner's timer feeds the empty frames that let
    /// the guidance notice a lost code.
    func read(_ frame: CMSampleBuffer) {
        guard isReading, let pixels = CMSampleBufferGetImageBuffer(frame) else { return }
        if frames % 5 == 0, let mean = GraySampler.meanLuma(pixels) { luma(mean) }
        frames += 1
        let codes: [DetectedCode]
        do {
            codes = try reader.codes(in: frame)
            failures = 0
        } catch {
            if failures % 100 == 0 {
                DiagnosticLog.log.notice("\(self.reader.name, privacy: .public) frame failed (\(self.failures + 1, privacy: .public) in a row): \(error.localizedDescription, privacy: .public)")
            }
            failures += 1
            return
        }
        guard !codes.isEmpty else {
            // On iOS neither ML Kit nor Vision reports every code it cannot read yet, so the core
            // locator looks for them, as Android's potential barcodes. Unread, they guide only.
            let located = GraySampler.locate(in: pixels, step: 2)
            let boxes = located.boxes
            if locatorRuns % 100 == 0 {
                DiagnosticLog.log.notice("locator bars \(located.barsMillis, format: .fixed(precision: 1), privacy: .public) ms, qr \(located.matrixMillis, format: .fixed(precision: 1), privacy: .public) ms, \(boxes.count, privacy: .public) found")
            }
            locatorRuns += 1
            guard !boxes.isEmpty else { return }
            // Seen but not read, as GS1 DataBar always is for ML Kit: Vision tries it.
            if let read = readAgain(pixels, around: boxes) {
                deliver(read)
                return
            }
            // Each box names its finder (bars, QR, DataMatrix, PDF417) in the log.
            deliver(zip(boxes, located.kinds).map { DetectedCode(bounds: $0, type: $1, value: nil) })
            return
        }
        // The reader saw a code it could not read (ML Kit, the vCard and MeCard test images):
        // Vision tries it.
        if codes.allSatisfy({ ($0.value ?? "").isEmpty }), let read = readAgain(pixels, around: codes.map(\.bounds)) {
            deliver(read)
            return
        }
        deliver(codes)
    }

    /// Tries of the second reader so far: every other one reads the region around the seen code, the
    /// rest the whole frame, in case the seen box missed part of the code. When Vision is also the
    /// first reader it has just searched the whole frame, so every try reads the region.
    private var visionTries = 0

    /// Vision's reads on a seen-but-unread frame, at most every 300 ms; nil when it is not its
    /// turn or it read nothing, so the unread boxes keep guiding.
    private func readAgain(_ pixels: CVPixelBuffer, around seen: [CGRect]) -> [DetectedCode]? {
        let now = Int64(CACurrentMediaTime() * 1000)
        guard secondReader.shouldTry(seenUnread: true, nowMillis: now) else { return nil }
        let aroundSeen = visionTries % 2 == 0 || reader.name == VisionCodeReader.readerName
        visionTries += 1
        let read = secondRead(pixels, aroundSeen ? seen : [])
        return read.isEmpty ? nil : read
    }
}
