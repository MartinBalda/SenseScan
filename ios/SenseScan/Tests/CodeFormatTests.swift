@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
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

    /// Vision reports a UPC-A as an EAN-13 with a leading zero; ML Kit and Android give its 12 digits.
    func testVisionsLeadingZeroEan13IsAUpcA() {
        let upcA = VisionCodeReader.reported(.ean13, "0012345678905")
        XCTAssertEqual(upcA.format, .upcA)
        XCTAssertEqual(upcA.value, "012345678905")
        let ean13 = VisionCodeReader.reported(.ean13, "7790001234567")
        XCTAssertEqual(ean13.format, .ean13)
        XCTAssertEqual(ean13.value, "7790001234567")
        let qr = VisionCodeReader.reported(.qr, "0012345678905")
        XCTAssertEqual(qr.format, .qrCode)
        XCTAssertEqual(qr.value, "0012345678905")
        XCTAssertNil(VisionCodeReader.reported(.ean13, nil).value)
    }

    /// A code whose reader names no format, or one the core does not know, is not a read.
    func testACodeWithoutAKnownFormatIsNotRead() {
        for format in [nil, BarcodeFormat.unknown] {
            let code = DetectedCode(bounds: .zero, type: "x", value: "123", format: format)
            XCTAssertNil(CameraScanner.gathered(code))
        }
    }

    func testStoredOrdinalsAreUnique() {
        let ordinals = CameraScanner.readFormats.map(\.ordinal)
        XCTAssertEqual(Set(ordinals).count, ordinals.count)
    }
}
