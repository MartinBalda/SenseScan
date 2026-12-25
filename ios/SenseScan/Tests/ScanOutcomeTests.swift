@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// How the camera screen tells home it ended.
final class ScanOutcomeTests: XCTestCase {
    private let read = ScanResult(value: "hola", formatName: "Código QR", description: "Código QR: hola",
                                  warnings: [ScanWarning(kind: .notHttps, message: "No usa https.")])

    private func outcome(accepted: Bool = false, _ result: ScanResult? = nil, _ availability: CameraScanner.Availability,
                         codesShown: Bool = false, image: ScanError.Reason? = nil, phrase: String = "aviso") -> ScanOutcome {
        ScanOutcome.of(accepted: accepted, result: result, codesShown: result != nil || codesShown,
                       availability: availability, imageFailure: image,
                       lastPhrase: phrase)
    }

    /// The accepted result goes whole, with its link's warnings.
    func testAcceptedResultIsUsed() {
        XCTAssertEqual(outcome(accepted: true, read, .read), .used(read))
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
        XCTAssertEqual(outcome(read, .read), .readNotUsed)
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

    /// SenseScan's own home keeps saying «Escaneo cancelado.» when the person leaves an image that
    /// gave nothing: they already heard why on that screen.
    func testTheHomeSaysCancelledAfterAnImageThatGaveNothing() {
        let cancelled = NSLocalizedString("scan_cancelled", comment: "")
        XCTAssertEqual(HomeView.statusLine(.cancelled), cancelled)
        XCTAssertEqual(HomeView.statusLine(.error(ScanError(reason: .noCodeFound, message: "x"))), cancelled)
        XCTAssertEqual(HomeView.statusLine(.error(ScanError(reason: .imageUnreadable, message: "x"))), cancelled)
        XCTAssertEqual(HomeView.statusLine(.error(ScanError(reason: .noCamera, message: "aviso"))), "aviso")
        XCTAssertEqual(HomeView.statusLine(.used(read)), "")
    }
}
