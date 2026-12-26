import CoreMedia
import SenseScanCore
import SenseScanScanner
import UIKit
import XCTest

/// Reading codes as an app with its own screens uses it: only the scanner module and the core, with
/// neither `@testable` nor `@_spi`, so this file stops compiling if something that app needs is no
/// longer public.
final class ScannerApiTests: XCTestCase {
    private struct OwnReader: CodeReader {
        let name = "own"
        func codes(in frame: CMSampleBuffer) throws -> [DetectedCode] { [] }
        func codes(in picture: CGImage) throws -> [DetectedCode] {
            [DetectedCode(bounds: CGRect(x: 0, y: 0, width: 1, height: 1), type: name, value: "1", format: .qrCode)]
        }
    }

    private var made: (() -> any CodeReader)?

    override func setUp() {
        super.setUp()
        made = CodeReaders.make
        CodeReaders.make = { OwnReader() }
    }

    override func tearDown() {
        if let made { CodeReaders.make = made }
        super.tearDown()
    }

    /// An image file and a picture already decoded are read by the app's own reader.
    func testAnotherAppReadsAnImage() async throws {
        let blank = UIGraphicsImageRenderer(size: CGSize(width: 40, height: 40)).image { context in
            UIColor.white.setFill()
            context.fill(CGRect(x: 0, y: 0, width: 40, height: 40))
        }
        let fromFile = await StillImageReader.read(blank.pngData())
        XCTAssertEqual(fromFile?.map(\.value), ["1"])
        XCTAssertEqual(fromFile?.first?.format, .qrCode)
        XCTAssertEqual(StillImageReader.codes(in: try XCTUnwrap(blank.cgImage)).map(\.type), ["own"])
    }

    /// Something that is not an image is told apart from an image without codes.
    func testAnotherAppHearsThatAnImageDidNotOpen() async {
        let read = await StillImageReader.read(Data("not an image".utf8))
        XCTAssertNil(read)
    }
}
