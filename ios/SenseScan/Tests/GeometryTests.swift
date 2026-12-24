import CoreGraphics
import SenseScanCore
@testable import SenseScan
import XCTest

/// The sensor box turned upright for the interface orientation.
@MainActor
final class GeometryTests: XCTestCase {
    func testCenteredBoxStaysCenteredInEveryOrientation() {
        let bounds = CGRect(x: 0.4, y: 0.4, width: 0.2, height: 0.2)
        for rotation: Int32 in [0, 90, 180, 270] {
            let box = CameraScanner.uprightBox(bounds, rotationDegrees: rotation)
            XCTAssertEqual(box.centerX, 0.5, accuracy: 0.001, "\(rotation)")
            XCTAssertEqual(box.centerY, 0.5, accuracy: 0.001, "\(rotation)")
        }
    }

    /// The sensor is landscape with the Home side on the right, so in portrait its left edge is
    /// the top of the screen: a code near the top must get a small centerY.
    func testSensorLeftIsScreenTopInPortrait() {
        let bounds = CGRect(x: 0.0, y: 0.4, width: 0.2, height: 0.2)
        let box = CameraScanner.uprightBox(bounds, rotationDegrees: 90)
        XCTAssertEqual(box.centerY, 0.1, accuracy: 0.001)
        XCTAssertEqual(box.centerX, 0.5, accuracy: 0.001)
    }

    func testBoundsOutsideTheFrameAreClamped() {
        let box = CameraScanner.uprightBox(CGRect(x: -0.5, y: -0.5, width: 2, height: 2), rotationDegrees: 0)
        XCTAssertEqual(box.width, 1, accuracy: 0.001)
        XCTAssertEqual(box.height, 1, accuracy: 0.001)
    }
}

/// ML Kit reports boxes in pixels of the camera buffer; the guidance takes the same normalized
/// sensor bounds AVFoundation's metadata gives.
@MainActor
final class BufferBoundsTests: XCTestCase {
    func testPixelFrameIsNormalizedByTheBufferSize() {
        let bounds = CameraScanner.normalizedBounds(pixelFrame: CGRect(x: 480, y: 270, width: 960, height: 540),
                                                    bufferWidth: 1920, bufferHeight: 1080)
        XCTAssertEqual(bounds, CGRect(x: 0.25, y: 0.25, width: 0.5, height: 0.5))
    }

    func testEmptyBufferGivesAnEmptyBox() {
        let bounds = CameraScanner.normalizedBounds(pixelFrame: CGRect(x: 1, y: 1, width: 2, height: 2),
                                                    bufferWidth: 0, bufferHeight: 0)
        XCTAssertEqual(bounds, .zero)
    }
}

/// A code whose format the detector already knows skips the AVFoundation type mapping, so an
/// ML Kit UPC-A keeps its 12 digits.
@MainActor
final class KnownFormatTests: XCTestCase {
    func testKnownFormatIsKept() {
        let code = CameraScanner.DetectedCode(bounds: .zero, type: "mlkit", value: "012345678905", format: .upcA)
        XCTAssertEqual(CameraScanner.gathered(code)?.value, "012345678905")
        XCTAssertEqual(CameraScanner.gathered(code)?.format, BarcodeFormat.upcA.ordinal)
    }

    /// A code seen but not read has no value: it guides, but never ends the scan.
    func testSeenButUnreadableCodeIsNotRead() {
        let code = CameraScanner.DetectedCode(bounds: .zero, type: "mlkit", value: nil, format: .ean13)
        XCTAssertNil(CameraScanner.gathered(code))
    }
}
