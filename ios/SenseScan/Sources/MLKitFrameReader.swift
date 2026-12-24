#if canImport(MLKitBarcodeScanning)
import AVFoundation
import MLKitBarcodeScanning
import MLKitVision
import SenseScanCore
import UIKit

/// ML Kit, as on Android, reads every camera frame and reports
/// codes it sees even before it can read them, so the guidance can lead the user to the code.
/// Compiled only into the device build, where CocoaPods adds ML Kit; the simulator build used by
/// the unit tests keeps AVFoundation, because ML Kit ships no arm64 simulator slice.
final class MLKitFrameReader: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
    /// The formats Android reads with ML Kit (GS1 DataBar comes from ZXing there), each with its
    /// core format. One table, so the scanner options and the mapping cannot drift apart.
    static let formats: [(mlKit: MLKitBarcodeScanning.BarcodeFormat, core: SenseScanCore.BarcodeFormat)] = [
        (.qrCode, .qrCode), (.aztec, .aztec), (.dataMatrix, .dataMatrix), (.PDF417, .pdf417),
        (.EAN13, .ean13), (.EAN8, .ean8), (.UPCA, .upcA), (.UPCE, .upcE),
        (.code128, .code128), (.code39, .code39), (.code93, .code93), (.ITF, .itf), (.codaBar, .codabar),
    ]

    private let scanner: BarcodeScanner
    private let deliver: @Sendable ([CameraScanner.DetectedCode]) -> Void
    /// Frames ML Kit failed on in a row; one failure in every 100 is logged (the 1st, 101st…), so a broken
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

    func setReading(_ on: Bool) {
        gate.lock(); reading = on; gate.unlock()
    }

    private var isReading: Bool {
        gate.lock(); defer { gate.unlock() }
        return reading
    }

    init(deliver: @escaping @Sendable ([CameraScanner.DetectedCode]) -> Void,
         luma: @escaping @Sendable (Int) -> Void) {
        let wanted = MLKitFrameReader.formats.reduce(into: MLKitBarcodeScanning.BarcodeFormat()) { $0.insert($1.mlKit) }
        scanner = BarcodeScanner.barcodeScanner(options: BarcodeScannerOptions(formats: wanted))
        self.deliver = deliver
        self.luma = luma
    }

    /// Runs on the frame queue; the output drops late frames, so one frame is read at a time.
    /// The image keeps the sensor's orientation (`.up`), so boxes come in the same frame as
    /// AVFoundation's metadata bounds; ML Kit reads barcodes in any orientation (an assumption
    /// the device test confirms).
    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
        guard isReading, let pixels = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        if frames % 5 == 0, let mean = GraySampler.meanLuma(pixels) { luma(mean) }
        frames += 1
        let width = CGFloat(CVPixelBufferGetWidth(pixels))
        let height = CGFloat(CVPixelBufferGetHeight(pixels))
        let image = VisionImage(buffer: sampleBuffer)
        image.orientation = .up
        let barcodes: [Barcode]
        do {
            barcodes = try scanner.results(in: image)
            failures = 0
        } catch {
            if failures % 100 == 0 {
                Diagnostics.log.notice("mlkit frame failed (\(self.failures + 1, privacy: .public) in a row): \(error.localizedDescription, privacy: .public)")
            }
            failures += 1
            return
        }
        // As with AVFoundation's metadata, only frames with codes are sent; CameraScanner's
        // timer feeds the empty frames that let the guidance notice a lost code.
        guard !barcodes.isEmpty else {
            // iOS ML Kit reports only codes it read, so the core locator looks for codes it
            // cannot read yet, as Android's potential barcodes. Unread, they guide only.
            let located = GraySampler.locate(in: pixels, step: 2)
            let boxes = located.boxes
            if locatorRuns % 100 == 0 {
                Diagnostics.log.notice("locator bars \(located.barsMillis, format: .fixed(precision: 1), privacy: .public) ms, qr \(located.matrixMillis, format: .fixed(precision: 1), privacy: .public) ms, \(boxes.count, privacy: .public) found")
            }
            locatorRuns += 1
            guard !boxes.isEmpty else { return }
            // Seen but not read, as GS1 DataBar always is for ML Kit: Vision tries it.
            if let read = readWithVision(pixels, around: boxes) {
                deliver(read)
                return
            }
            // Each box names its finder (bars, QR, DataMatrix, PDF417) in the log.
            deliver(zip(boxes, located.kinds).map { CameraScanner.DetectedCode(bounds: $0, type: $1, value: nil) })
            return
        }
        // ML Kit saw a code it could not read (the vCard and MeCard test images): Vision tries it.
        let seen = barcodes.map {
            CameraScanner.normalizedBounds(pixelFrame: $0.frame, bufferWidth: width, bufferHeight: height)
        }
        let values = barcodes.map { StillImageReader.readValue($0) }
        if values.allSatisfy({ ($0 ?? "").isEmpty }), let read = readWithVision(pixels, around: seen) {
            deliver(read)
            return
        }
        let codes = zip(barcodes, values).map { barcode, value in
            CameraScanner.DetectedCode(
                bounds: CameraScanner.normalizedBounds(pixelFrame: barcode.frame, bufferWidth: width, bufferHeight: height),
                // Diagnostic only: `format` already carries the core format.
                type: "mlkit.\(barcode.format.rawValue)",
                value: value,
                format: MLKitFrameReader.coreFormat(barcode.format)
            )
        }
        deliver(codes)
    }

    /// Tries of the second reader so far: every other one reads the region around the seen code, the rest the whole frame, in case the seen box missed part of the code.
    private var visionTries = 0

    /// Vision's reads on a seen-but-unread frame, at most every 300 ms; nil when it is not its
    /// turn or it read nothing, so the unread boxes keep guiding.
    private func readWithVision(_ pixels: CVPixelBuffer, around seen: [CGRect]) -> [CameraScanner.DetectedCode]? {
        let now = Int64(CACurrentMediaTime() * 1000)
        guard secondReader.shouldTry(seenUnread: true, nowMillis: now) else { return nil }
        let region = visionTries % 2 == 0 ? seen : []
        visionTries += 1
        let read = SecondReader.read(pixels, around: region)
        return read.isEmpty ? nil : read
    }

    static func coreFormat(_ format: MLKitBarcodeScanning.BarcodeFormat) -> SenseScanCore.BarcodeFormat {
        formats.first { $0.mlKit == format }?.core ?? .unknown
    }
}
#endif
