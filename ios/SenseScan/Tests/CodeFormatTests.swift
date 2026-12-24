@testable import SenseScan
import SenseScanCore
import XCTest

/// The core formats a read keeps, stored as their ordinals until the scan ends.
@MainActor
final class CodeFormatTests: XCTestCase {
    /// Every format Vision reports must be one the read can turn back from its stored ordinal;
    /// otherwise the result would say «unknown».
    func testEveryVisionFormatRoundTripsThroughTheStoredOrdinal() {
        for symbology in VisionCodeReader.symbologies {
            let format = VisionCodeReader.coreFormat(symbology)
            XCTAssertNotEqual(format, .unknown, symbology.rawValue)
            XCTAssertTrue(CameraScanner.readFormats.contains(format), symbology.rawValue)
        }
        XCTAssertTrue(CameraScanner.readFormats.contains(.upcA))
    }

    /// A code whose reader names no format, or one the core does not know, is not a read.
    func testACodeWithoutAKnownFormatIsNotRead() {
        for format in [nil, BarcodeFormat.unknown] {
            let code = CameraScanner.DetectedCode(bounds: .zero, type: "x", value: "123", format: format)
            XCTAssertNil(CameraScanner.gathered(code))
        }
    }

    func testStoredOrdinalsAreUnique() {
        let ordinals = CameraScanner.readFormats.map(\.ordinal)
        XCTAssertEqual(Set(ordinals).count, ordinals.count)
    }
}
