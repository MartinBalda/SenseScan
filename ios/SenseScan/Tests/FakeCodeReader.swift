import CoreGraphics
import CoreMedia
import SenseScanCore
@testable import SenseScan

/// A code reader that answers what a test tells it and counts how often it was asked.
final class FakeCodeReader: CodeReader {
    let name: String
    private let answer: () throws -> [CameraScanner.DetectedCode]
    private(set) var calls = 0

    init(name: String = "fake", _ answer: @escaping () throws -> [CameraScanner.DetectedCode]) {
        self.name = name
        self.answer = answer
    }

    func codes(in frame: CMSampleBuffer) throws -> [CameraScanner.DetectedCode] { try asked() }

    func codes(in picture: CGImage) throws -> [CameraScanner.DetectedCode] { try asked() }

    private func asked() throws -> [CameraScanner.DetectedCode] {
        calls += 1
        return try answer()
    }

    /// A QR code in the middle of the picture; nil for one seen but not read.
    static func code(_ value: String?) -> CameraScanner.DetectedCode {
        CameraScanner.DetectedCode(bounds: CGRect(x: 0.4, y: 0.4, width: 0.2, height: 0.2), type: "fake",
                                   value: value, format: .qrCode)
    }
}
