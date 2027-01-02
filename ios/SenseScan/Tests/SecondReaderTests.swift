@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import UIKit
import Vision
import XCTest

/// Apple's Vision as the camera's second reader, in the place
/// of Android's live ZXing retry: it reads a code ML Kit sees but cannot read (the vCard and
/// MeCard test images) and GS1 DataBar, which ML Kit does not read at all.
final class SecondReaderTests: XCTestCase {
    /// Vision's symbologies as the core's formats, DataBar included.
    func testVisionSymbologiesAreCoreFormats() {
        XCTAssertEqual(SecondReader.coreFormat(.qr), .qrCode)
        XCTAssertEqual(SecondReader.coreFormat(.gs1DataBar), .gs1Databar)
        XCTAssertEqual(SecondReader.coreFormat(.gs1DataBarLimited), .gs1Databar)
        XCTAssertEqual(SecondReader.coreFormat(.gs1DataBarExpanded), .gs1DatabarExpanded)
        XCTAssertEqual(SecondReader.coreFormat(.pdf417), .pdf417)
        XCTAssertEqual(SecondReader.coreFormat(.aztec), .aztec)
        XCTAssertEqual(SecondReader.coreFormat(.dataMatrix), .dataMatrix)
        XCTAssertTrue(SecondReader.symbologies.contains(.gs1DataBarExpanded))
    }

    /// It runs only on a frame with a code seen but not read, at most every 300 ms.
    func testItRunsOnlyOnASeenButUnreadCodeAndNotTooOften() {
        var schedule = SecondReaderSchedule()
        XCTAssertFalse(schedule.shouldTry(seenUnread: false, nowMillis: 1_000))
        XCTAssertTrue(schedule.shouldTry(seenUnread: true, nowMillis: 1_000))
        XCTAssertFalse(schedule.shouldTry(seenUnread: true, nowMillis: 1_299))
        XCTAssertTrue(schedule.shouldTry(seenUnread: true, nowMillis: 1_300))
        XCTAssertEqual(SecondReaderSchedule.intervalMillis, 300)
    }

    /// Retail codes stay with ML Kit, so Vision has no format for them.
    func testRetailCodesAreNotVisionsFormats() {
        XCTAssertEqual(SecondReader.coreFormat(.ean13), .unknown)
        XCTAssertFalse(SecondReader.symbologies.contains(.ean13))
    }

    /// The test images ML Kit cannot read on the iPhone are read by Vision, with their
    /// format and a box inside the frame.
    /// Device only: in the simulator Vision's barcode detector reads nothing.
    func testVisionReadsTheVCardMeCardAndDataBarTestImages() throws {
        #if targetEnvironment(simulator)
            throw XCTSkip("Vision reads no barcode in the simulator (L146, L147)")
        #endif
        let vcard = SecondReader.read(try pixels("sensescan_prueba_contacto_vcard_completo"))
        XCTAssertEqual(vcard.count, 1)
        XCTAssertEqual(vcard.first?.format, .qrCode)
        XCTAssertTrue(vcard.first?.value?.hasPrefix("BEGIN:VCARD") == true)

        let mecard = SecondReader.read(try pixels("sensescan_prueba_contacto_mecard"))
        XCTAssertEqual(mecard.count, 1)
        XCTAssertTrue(mecard.first?.value?.hasPrefix("MECARD:") == true)

        let databar = SecondReader.read(try pixels("sensescan_prueba_gs1_databar_expandido"))
        XCTAssertEqual(databar.count, 1)
        XCTAssertEqual(databar.first?.format, .gs1DatabarExpanded)
        XCTAssertTrue(databar.first?.value?.contains("0109521234543213") == true)

        for code in vcard + mecard + databar {
            XCTAssertGreaterThanOrEqual(code.bounds.minX, 0)
            XCTAssertGreaterThanOrEqual(code.bounds.minY, 0)
            XCTAssertLessThanOrEqual(code.bounds.maxX, 1.0001)
            XCTAssertLessThanOrEqual(code.bounds.maxY, 1.0001)
        }
    }

    /// Vision gets the region around the seen code, widened by half its size and at least 5 % of
    /// the frame on each side, clamped to the frame and turned to Vision's bottom-left origin,
    /// so a long, thin DataBar Expanded keeps its resolution.
    func testVisionLooksAroundTheSeenCode() throws {
        let middle = try XCTUnwrap(SecondReader.regionOfInterest(around: [CGRect(x: 0.4, y: 0.45, width: 0.2, height: 0.1)]))
        XCTAssertEqual(middle.minX, 0.3, accuracy: 1e-9)
        XCTAssertEqual(middle.minY, 0.4, accuracy: 1e-9)
        XCTAssertEqual(middle.width, 0.4, accuracy: 1e-9)
        XCTAssertEqual(middle.height, 0.2, accuracy: 1e-9)

        let corner = try XCTUnwrap(SecondReader.regionOfInterest(around: [CGRect(x: 0.85, y: 0, width: 0.1, height: 0.05)]))
        XCTAssertEqual(corner.minX, 0.8, accuracy: 1e-9)
        XCTAssertEqual(corner.minY, 0.9, accuracy: 1e-9)
        XCTAssertEqual(corner.width, 0.2, accuracy: 1e-9)
        XCTAssertEqual(corner.height, 0.1, accuracy: 1e-9)

        let both = try XCTUnwrap(SecondReader.regionOfInterest(around: [
            CGRect(x: 0.4, y: 0.45, width: 0.1, height: 0.1), CGRect(x: 0.5, y: 0.45, width: 0.1, height: 0.1),
        ]))
        XCTAssertEqual(both.minX, 0.3, accuracy: 1e-9)
        XCTAssertEqual(both.width, 0.4, accuracy: 1e-9)

        XCTAssertNil(SecondReader.regionOfInterest(around: []))
    }

    /// A test image as a camera-like BGRA frame.
    private func pixels(_ name: String) throws -> CVPixelBuffer {
        let url = try XCTUnwrap(Bundle(for: SecondReaderTests.self).url(forResource: name, withExtension: "png"))
        let image = try XCTUnwrap(UIImage(contentsOfFile: url.path)?.cgImage)
        var created: CVPixelBuffer?
        let attributes = [kCVPixelBufferCGImageCompatibilityKey: true,
                          kCVPixelBufferCGBitmapContextCompatibilityKey: true] as CFDictionary
        CVPixelBufferCreate(nil, image.width, image.height, kCVPixelFormatType_32BGRA, attributes, &created)
        let buffer = try XCTUnwrap(created)
        CVPixelBufferLockBaseAddress(buffer, [])
        defer { CVPixelBufferUnlockBaseAddress(buffer, []) }
        let context = try XCTUnwrap(CGContext(
            data: CVPixelBufferGetBaseAddress(buffer), width: image.width, height: image.height,
            bitsPerComponent: 8, bytesPerRow: CVPixelBufferGetBytesPerRow(buffer),
            space: CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue))
        context.setFillColor(UIColor.white.cgColor)
        context.fill(CGRect(x: 0, y: 0, width: image.width, height: image.height))
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        return buffer
    }

    /// Vision's boxes start at the bottom left; the scanner's, like ML Kit's, at the top left.
    func testVisionBoxesAreTurnedToTheTopLeft() {
        let box = SecondReader.topLeft(CGRect(x: 0.1, y: 0.2, width: 0.3, height: 0.4))
        XCTAssertEqual(box.minX, 0.1, accuracy: 1e-9)
        XCTAssertEqual(box.minY, 0.4, accuracy: 1e-9)
        XCTAssertEqual(box.width, 0.3, accuracy: 1e-9)
        XCTAssertEqual(box.height, 0.4, accuracy: 1e-9)
    }
}
