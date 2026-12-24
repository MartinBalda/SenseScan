import CoreGraphics
import CoreMedia
import SenseScanCore
import Vision

/// What reads the codes in a camera frame or a picture. SenseScan finds and guides by itself
/// (`FrameReader`); the reader only says what a code holds, so an app can bring its own, such as
/// ML Kit, or use Apple's Vision, which needs no other library.
protocol CodeReader {
    /// Names the reader in the device log.
    var name: String { get }

    /// The codes in a live frame, kept in the sensor's orientation, with bounds normalized from its
    /// top left. A code seen but not read has no value: it guides, and never ends the scan.
    func codes(in frame: CMSampleBuffer) throws -> [CameraScanner.DetectedCode]

    /// The codes in an upright picture, with bounds normalized from its top left.
    func codes(in picture: CGImage) throws -> [CameraScanner.DetectedCode]
}

/// The reader the camera and the images use.
enum CodeReaders {
    /// Makes one: the camera keeps its own for the whole scan, and each picture gets a new one, as
    /// they are read on different queues. Set once, before the first screen.
    nonisolated(unsafe) static var make: () -> any CodeReader = { VisionCodeReader() }
}

/// Apple's Vision reading every format SenseScan's core knows. It reads the pictures the app's
/// reader finds nothing in, in the place of Android's ZXing retry; the live camera's second look
/// at a code seen but not read is `SecondReader`'s.
struct VisionCodeReader: CodeReader {
    static let readerName = "vision"
    var name: String { VisionCodeReader.readerName }

    static let symbologies: [VNBarcodeSymbology] = [
        .qr, .aztec, .dataMatrix, .pdf417, .ean13, .ean8, .upce, .code128, .code39, .code93,
        .itf14, .i2of5, .codabar, .gs1DataBar, .gs1DataBarExpanded, .gs1DataBarLimited,
    ]

    func codes(in frame: CMSampleBuffer) throws -> [CameraScanner.DetectedCode] {
        try codes(with: VNImageRequestHandler(cmSampleBuffer: frame, orientation: .up))
    }

    /// Only the codes read: a picture has no guidance for the others.
    func codes(in picture: CGImage) throws -> [CameraScanner.DetectedCode] {
        try codes(with: VNImageRequestHandler(cgImage: picture, orientation: .up)).filter { $0.value != nil }
    }

    private func codes(with handler: VNImageRequestHandler) throws -> [CameraScanner.DetectedCode] {
        let request = VNDetectBarcodesRequest()
        request.symbologies = VisionCodeReader.symbologies
        try handler.perform([request])
        return (request.results ?? []).map { observation in
            let read = VisionCodeReader.reported(observation.symbology, StillImageReader.readValue(observation))
            return CameraScanner.DetectedCode(
                bounds: SecondReader.topLeft(observation.boundingBox),
                type: "vision.\(observation.symbology.rawValue)",
                value: read.value,
                format: read.format
            )
        }
    }

    /// What Vision read, as ML Kit and Android report it. Vision has no UPC-A: it gives an EAN-13
    /// with a leading zero, which is dropped to leave the 12 digits printed on the product.
    static func reported(_ symbology: VNBarcodeSymbology,
                         _ value: String?) -> (format: SenseScanCore.BarcodeFormat, value: String?) {
        if symbology == .ean13, let value, value.count == 13, value.hasPrefix("0") {
            return (.upcA, String(value.dropFirst()))
        }
        return (coreFormat(symbology), value)
    }

    /// Vision's symbology as the core format.
    static func coreFormat(_ symbology: VNBarcodeSymbology) -> SenseScanCore.BarcodeFormat {
        switch symbology {
        case .ean13: return .ean13
        case .ean8: return .ean8
        case .upce: return .upcE
        case .code128: return .code128
        case .code39: return .code39
        case .code93: return .code93
        case .itf14, .i2of5: return .itf
        case .codabar: return .codabar
        default: return SecondReader.coreFormat(symbology)
        }
    }
}
