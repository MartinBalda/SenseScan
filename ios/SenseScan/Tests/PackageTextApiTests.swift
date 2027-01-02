import AVFoundation
import SenseScanCore
import SenseScanScanner
import UIKit
import XCTest

/// Reading a package's printed text as an app with its own screens does it: only the scanner module
/// and the core, with neither `@testable` nor `@_spi`, so this file stops compiling if something that
/// app needs is no longer public.
final class PackageTextApiTests: XCTestCase {
    /// The camera with the app's own screen: everything it tells has a callback, and without a camera,
    /// as in the simulator, it says so instead of starting.
    @MainActor
    func testAnotherAppUsesThePackageTextCamera() {
        let scanner = PackageTextScanner()
        let stability = PackageTextStability()
        var settled: [String] = []
        var torch: [Bool] = []
        scanner.onReading = { [weak scanner] reading in
            guard let lines = stability.feed(lines: reading.lines) else { return }
            scanner?.stop()
            settled = lines.map(\.text)
        }
        scanner.onTorchChange = { torch.append($0) }
        scanner.onInterruption = { interrupted in _ = interrupted }
        scanner.onFailure = { error in _ = error?.code }
        _ = AVCaptureVideoPreviewLayer(session: scanner.session)
        #if targetEnvironment(simulator)
            XCTAssertFalse(scanner.start())
            XCTAssertFalse(scanner.hasTorch)
            scanner.setTorch(true)
            XCTAssertFalse(scanner.torchOn)
            XCTAssertTrue(torch.isEmpty)
        #endif
        scanner.stop()
        XCTAssertTrue(settled.isEmpty)
    }

    /// The text of an image file, and which way it was turned.
    func testAnotherAppReadsTheTextOfAnImage() async throws {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let size = CGSize(width: 1200, height: 500)
        let picture = UIGraphicsImageRenderer(size: size, format: format).image { context in
            UIColor.white.setFill()
            context.fill(CGRect(origin: .zero, size: size))
            ("TOMATE" as NSString).draw(in: CGRect(x: 100, y: 120, width: 1000, height: 300), withAttributes: [
                .font: UIFont.boldSystemFont(ofSize: 180), .foregroundColor: UIColor.black,
            ])
        }
        let read = await PackageTextScanner.read(try XCTUnwrap(picture.pngData()))
        let reading = try XCTUnwrap(read)
        XCTAssertEqual(reading.lines.map { $0.text.uppercased() }, ["TOMATE"])
        XCTAssertEqual(reading.orientation, .upright)
    }

    /// Something that is not an image is told apart from an image without text.
    func testAnotherAppHearsThatAnImageDidNotOpen() async {
        let read = await PackageTextScanner.read(Data("not an image".utf8))
        XCTAssertNil(read)
    }
}
