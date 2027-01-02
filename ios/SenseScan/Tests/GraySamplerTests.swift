import CoreVideo
@testable import SenseScan
import SenseScanCore
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// A camera-sized BGRA frame, sampled to grey and searched by the core locator, the path ML Kit
/// frames take when ML Kit reads nothing.
final class GraySamplerTests: XCTestCase {
    /// Modules of a code-like pattern: varied bar and space widths, as the locator's second check
    /// requires; even stripes are rejected as leaves or a grille. Module 0 is dark.
    private static let modules: [Bool] = {
        var seed: UInt32 = 12345
        return (0 ..< 90).map { i in
            if i == 0 { return true }
            seed = seed &* 1103515245 &+ 12345
            return (seed >> 16) & 1 == 1
        }
    }()

    /// A 1440x1080 BGRA buffer, light grey, with a code-like pattern of 4 px modules in
    /// x 400..760 and y 300..600. Also used by `FrameReaderTests`.
    static func cameraFrame() throws -> CVPixelBuffer {
        try frame { x, y in GraySamplerTests.isBar(x, y, top: 300, bottom: 600) }
    }

    private static func isBar(_ x: Int, _ y: Int, top: Int, bottom: Int) -> Bool {
        (400 ..< 760).contains(x) && (top ..< bottom).contains(y) && modules[(x - 400) / 4]
    }

    /// A 1440x1080 BGRA buffer, light grey, with the corners of a 25-module QR code of 8 px
    /// modules in x 500..700 and y 400..600: three finder patterns, the nested squares the matrix
    /// locator looks for.
    private func qrFrame() throws -> CVPixelBuffer {
        try Self.frame { x, y in GraySamplerTests.isQrCorner(x, y, left: 500, top: 400, module: 8) }
    }

    /// The three finder patterns of a 25-module QR code whose top left is (`left`, `top`).
    private static func isQrCorner(_ x: Int, _ y: Int, left: Int, top: Int, module: Int) -> Bool {
        guard x >= left, y >= top else { return false }
        let column = (x - left) / module, row = (y - top) / module
        for (finderLeft, finderTop) in [(0, 0), (18, 0), (0, 18)]
            where (finderLeft ..< finderLeft + 7).contains(column) && (finderTop ..< finderTop + 7).contains(row) {
            return max(abs(column - finderLeft - 3), abs(row - finderTop - 3)) != 2
        }
        return false
    }

    private static func frame(dark isDark: (Int, Int) -> Bool) throws -> CVPixelBuffer {
        var made: CVPixelBuffer?
        let status = CVPixelBufferCreate(nil, 1440, 1080, kCVPixelFormatType_32BGRA, nil, &made)
        let buffer = try XCTUnwrap(made, "CVPixelBufferCreate failed: \(status)")
        CVPixelBufferLockBaseAddress(buffer, [])
        defer { CVPixelBufferUnlockBaseAddress(buffer, []) }
        let base = try XCTUnwrap(CVPixelBufferGetBaseAddress(buffer)).assumingMemoryBound(to: UInt8.self)
        let rowBytes = CVPixelBufferGetBytesPerRow(buffer)
        for y in 0 ..< 1080 {
            for x in 0 ..< 1440 {
                let value: UInt8 = isDark(x, y) ? 30 : 210
                let pixel = base + y * rowBytes + x * 4
                pixel[0] = value
                pixel[1] = value
                pixel[2] = value
                pixel[3] = 255
            }
        }
        return buffer
    }

    func testSamplesEverySecondPixelToGrey() throws {
        let gray = try XCTUnwrap(GraySampler.sample(try Self.cameraFrame(), step: 2))
        XCTAssertEqual(gray.width, 720)
        XCTAssertEqual(gray.height, 540)
        XCTAssertEqual(gray.data.count, 720 * 540)
        XCTAssertEqual(Int(gray.data[0]), 210, accuracy: 1)
        XCTAssertEqual(Int(gray.data[150 * 720 + 200]), 30, accuracy: 1)
    }

    func testLocatesTheBarsInTheSampledFrame() throws {
        let found = GraySampler.locate(in: try Self.cameraFrame(), step: 2).boxes
        let box = try XCTUnwrap(found.first)
        XCTAssertEqual(box.midX, 580.0 / 1440, accuracy: 0.05)
        XCTAssertEqual(box.midY, 450.0 / 1080, accuracy: 0.05)
        XCTAssertEqual(box.width, 360.0 / 1440, accuracy: 0.05)
        XCTAssertEqual(box.height, 300.0 / 1080, accuracy: 0.05)
    }

    func testLocatesAQrCodeInTheSampledFrame() throws {
        let found = GraySampler.locate(in: try qrFrame(), step: 2).boxes
        let box = try XCTUnwrap(found.first)
        XCTAssertEqual(box.midX, 600.0 / 1440, accuracy: 0.03)
        XCTAssertEqual(box.midY, 500.0 / 1080, accuracy: 0.03)
        XCTAssertEqual(box.width, 200.0 / 1440, accuracy: 0.03)
        XCTAssertEqual(box.height, 200.0 / 1080, accuracy: 0.03)
    }

    /// A 300 px QR code and a shorter 360x150 px bar region: one size order across both
    /// locators, so the larger QR code comes first.
    func testListsTheBoxesLargestFirstAcrossBothLocators() throws {
        let buffer = try Self.frame { x, y in
            GraySamplerTests.isBar(x, y, top: 700, bottom: 850)
                || GraySamplerTests.isQrCorner(x, y, left: 900, top: 100, module: 12)
        }
        let found = GraySampler.locate(in: buffer, step: 2).boxes
        XCTAssertEqual(found.count, 2)
        let first = try XCTUnwrap(found.first)
        XCTAssertEqual(first.midX, 1050.0 / 1440, accuracy: 0.03)
        XCTAssertEqual(first.midY, 250.0 / 1080, accuracy: 0.03)
    }

    /// Each box names the finder that saw it, in the same order, so the device log tells which
    /// one guided toward a medicine box with only a barcode.
    func testEachBoxNamesTheFinderThatSawIt() throws {
        let buffer = try Self.frame { x, y in
            GraySamplerTests.isBar(x, y, top: 700, bottom: 850)
                || GraySamplerTests.isQrCorner(x, y, left: 900, top: 100, module: 12)
        }
        XCTAssertEqual(GraySampler.locate(in: buffer, step: 2).kinds, ["locator-qr", "locator-bars"])
    }

    func testTheFinderNamesInTheLog() {
        XCTAssertEqual(GraySampler.kindName(.qrCode), "locator-qr")
        XCTAssertEqual(GraySampler.kindName(.dataMatrix), "locator-datamatrix")
        XCTAssertEqual(GraySampler.kindName(.pdf417), "locator-pdf417")
    }

    func testLocatesNothingInAPlainFrame() throws {
        var made: CVPixelBuffer?
        CVPixelBufferCreate(nil, 1440, 1080, kCVPixelFormatType_32BGRA, nil, &made)
        let buffer = try XCTUnwrap(made)
        CVPixelBufferLockBaseAddress(buffer, [])
        let base = try XCTUnwrap(CVPixelBufferGetBaseAddress(buffer))
        memset(base, 128, CVPixelBufferGetDataSize(buffer))
        CVPixelBufferUnlockBaseAddress(buffer, [])
        XCTAssertEqual(GraySampler.locate(in: buffer, step: 2).boxes, [])
    }
}
