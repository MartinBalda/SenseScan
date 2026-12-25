@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// How the camera screen tells home it ended.
final class ScanOutcomeTests: XCTestCase {
    private let read = ScanResult(value: "hola", formatName: "Código QR", description: "Código QR: hola",
                                  warnings: [ScanWarning(kind: .notHttps, message: "No usa https.")])

    private func outcome(_ availability: CameraScanner.Availability, result: ScanResult? = nil, accepted: Bool = false,
                         codesShown: Bool = false, image: ScanError.Reason? = nil) -> ScanOutcome {
        ScanOutcome.of(accepted: accepted, result: result, codesShown: result != nil || codesShown,
                       availability: availability, imageFailure: image, lastPhrase: "aviso")
    }

    /// The accepted result goes whole, with its link's warnings.
    func testAcceptedResultIsUsed() {
        XCTAssertEqual(outcome(.read, result: read, accepted: true), .used(read))
    }

    /// Android's lastResultWithWarnings: one line per warning under the last result; without
    /// warnings the line stays as it was.
    func testTheLastResultShowsOneLinePerWarning() {
        let plain = HomeView.lastResult("Código QR: hola", warnings: [])
        XCTAssertTrue(plain.hasSuffix("Código QR: hola."), plain)
        XCTAssertFalse(plain.contains("\n"), plain)
        let lines = HomeView.lastResult("Código QR: hola", warnings: ["Uno.", "Dos."]).components(separatedBy: "\n")
        XCTAssertEqual(lines.first, plain)
        XCTAssertEqual(lines.dropFirst().map { $0 },
                       ["Uno.", "Dos."].map { String(format: NSLocalizedString("last_result_warning %@", comment: ""), $0) })
        XCTAssertFalse(lines.contains { $0.contains("last_result_warning") })
    }

    func testResultLeftWithoutAcceptingIsReadNotUsed() {
        XCTAssertEqual(outcome(.read, result: read), .readNotUsed)
    }

    /// Several codes were found and the person left without choosing one.
    func testAListLeftWithoutChoosingIsReadNotUsed() {
        XCTAssertEqual(outcome(.read, codesShown: true), .readNotUsed)
    }

    func testEveryCameraNoticeEndsAsAnErrorWithItsReasonAndPhrase() {
        let reasons: [(CameraScanner.Availability, ScanError.Reason)] = [
            (.denied, .cameraPermissionDenied), (.noCamera, .noCamera), (.failed, .cameraFailed),
        ]
        for (notice, reason) in reasons {
            XCTAssertEqual(outcome(notice), .error(ScanError(reason: reason, message: "aviso")), "\(notice)")
        }
    }

    /// Android's IMAGE_UNREADABLE and NO_CODE_FOUND: leaving after an image that gave nothing.
    func testAnImageThatGaveNothingEndsAsAnError() {
        for reason in [ScanError.Reason.imageUnreadable, .noCodeFound] {
            XCTAssertEqual(outcome(.unknown, image: reason), .error(ScanError(reason: reason, message: "aviso")))
        }
    }

    /// The outcome is read before stop() moves `.scanning` to `.unknown`; either way, leaving
    /// without a read is a cancel, never an error.
    func testLeavingWithoutAReadIsCancelled() {
        for state: CameraScanner.Availability in [.unknown, .requesting, .scanning] {
            XCTAssertEqual(outcome(state), .cancelled, "\(state)")
        }
    }

    /// As Android's home: whatever stopped the scan, the camera or the image, home says why.
    func testTheHomeSaysWhyAScanGaveNothing() {
        XCTAssertEqual(HomeView.statusLine(.cancelled), NSLocalizedString("scan_cancelled", comment: ""))
        for reason in [ScanError.Reason.cameraPermissionDenied, .noCamera, .cameraFailed, .imageUnreadable, .noCodeFound] {
            XCTAssertEqual(HomeView.statusLine(.error(ScanError(reason: reason, message: "aviso"))), "aviso", "\(reason)")
        }
        XCTAssertEqual(HomeView.statusLine(.used(read)), "")
    }
}
