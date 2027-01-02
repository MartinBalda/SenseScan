#if canImport(MLKitBarcodeScanning)
    import CoreMedia
    import MLKitBarcodeScanning
    import MLKitVision
    import SenseScanCore
    @_spi(SenseScanApp) import SenseScanKit
    @_spi(SenseScanApp) import SenseScanScanner
    import UIKit

    /// ML Kit, as on Android. Compiled only into the device build, where CocoaPods adds it; the
    /// simulator build of the unit tests reads with Vision, because ML Kit ships no arm64 simulator slice.
    /// On iOS it reports only codes it read, or saw and could not read; `FrameReader` finds the others.
    final class MLKitCodeReader: CodeReader {
        let name = "mlkit"

        /// The formats Android reads with ML Kit (GS1 DataBar comes from ZXing there), each with its
        /// core format. One table, so the scanner options and the mapping cannot drift apart.
        private static let formats: [(mlKit: MLKitBarcodeScanning.BarcodeFormat, core: SenseScanCore.BarcodeFormat)] = [
            (.qrCode, .qrCode), (.aztec, .aztec), (.dataMatrix, .dataMatrix), (.PDF417, .pdf417),
            (.EAN13, .ean13), (.EAN8, .ean8), (.UPCA, .upcA), (.UPCE, .upcE),
            (.code128, .code128), (.code39, .code39), (.code93, .code93), (.ITF, .itf), (.codaBar, .codabar),
        ]

        private let scanner: BarcodeScanner

        init() {
            let wanted = MLKitCodeReader.formats.reduce(into: MLKitBarcodeScanning.BarcodeFormat()) { $0.insert($1.mlKit) }
            scanner = BarcodeScanner.barcodeScanner(options: BarcodeScannerOptions(formats: wanted))
        }

        /// The frame keeps the sensor's orientation (`.up`), so boxes come in the sensor's own frame;
        /// ML Kit reads barcodes in any orientation.
        func codes(in frame: CMSampleBuffer) throws -> [DetectedCode] {
            guard let pixels = CMSampleBufferGetImageBuffer(frame) else { return [] }
            return try codes(in: VisionImage(buffer: frame),
                             width: CVPixelBufferGetWidth(pixels), height: CVPixelBufferGetHeight(pixels))
        }

        func codes(in picture: CGImage) throws -> [DetectedCode] {
            try codes(in: VisionImage(image: UIImage(cgImage: picture)), width: picture.width, height: picture.height)
        }

        private func codes(in image: VisionImage, width: Int, height: Int) throws -> [DetectedCode] {
            image.orientation = .up
            return try scanner.results(in: image).map { barcode in
                DetectedCode(
                    bounds: DetectedCode.normalizedBounds(pixelFrame: barcode.frame, bufferWidth: CGFloat(width),
                                                          bufferHeight: CGFloat(height)),
                    // Diagnostic only: `format` already carries the core format.
                    type: "mlkit.\(barcode.format.rawValue)",
                    // As Android's `DecodePolicy.readValueOf`.
                    value: StillImageReader.readValue(text: barcode.rawValue, isPdf417: barcode.format == .PDF417,
                                                      bytes: barcode.rawData),
                    format: MLKitCodeReader.formats.first { $0.mlKit == barcode.format }?.core ?? .unknown
                )
            }
        }
    }
#endif

/// The reader this app brings: ML Kit where it is built in. The app and its share extension
/// install it as they start.
enum AppCodeReader {
    static func install() {
        #if canImport(MLKitBarcodeScanning)
            CodeReaders.make = { MLKitCodeReader() }
        #endif
    }
}
