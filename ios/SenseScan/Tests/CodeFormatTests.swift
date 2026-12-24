import AVFoundation
@testable import SenseScan
import SenseScanCore
import XCTest

/// AVFoundation's code types read as the core formats Android reports.
@MainActor
final class CodeFormatTests: XCTestCase {
    /// AVFoundation reports a UPC-A as an EAN-13 with a leading zero; ML Kit reports 12 digits.
    func testLeadingZeroEan13IsReadAsUpcA() {
        let (format, value) = CameraScanner.coreFormat(type: AVMetadataObject.ObjectType.ean13.rawValue, value: "0012345678905")
        XCTAssertEqual(format, .upcA)
        XCTAssertEqual(value, "012345678905")
    }

    func testOtherEan13KeepsItsDigits() {
        let (format, value) = CameraScanner.coreFormat(type: AVMetadataObject.ObjectType.ean13.rawValue, value: "7790001234567")
        XCTAssertEqual(format, .ean13)
        XCTAssertEqual(value, "7790001234567")
    }

    func testUnwantedTypeIsUnknown() {
        let (format, _) = CameraScanner.coreFormat(type: AVMetadataObject.ObjectType.face.rawValue, value: "x")
        XCTAssertEqual(format, .unknown)
    }

    /// Every type the camera is asked for must map to a format the read can turn back from its
    /// stored ordinal; otherwise the result would say «unknown».
    func testEveryScannedTypeRoundTripsThroughTheStoredOrdinal() {
        for type in CameraScanner.barcodeTypes {
            let (format, _) = CameraScanner.coreFormat(type: type.rawValue, value: "123")
            XCTAssertNotEqual(format, .unknown, type.rawValue)
            XCTAssertTrue(CameraScanner.readFormats.contains(format), type.rawValue)
        }
        let upcA = CameraScanner.coreFormat(type: AVMetadataObject.ObjectType.ean13.rawValue, value: "0012345678905").0
        XCTAssertTrue(CameraScanner.readFormats.contains(upcA))
    }

    func testStoredOrdinalsAreUnique() {
        let ordinals = CameraScanner.readFormats.map(\.ordinal)
        XCTAssertEqual(Set(ordinals).count, ordinals.count)
    }
}
