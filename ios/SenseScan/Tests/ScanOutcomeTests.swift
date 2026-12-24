@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// How the camera screen tells home it ended.
final class ScanOutcomeTests: XCTestCase {
    func testAcceptedResultIsUsed() {
        let outcome = ScanOutcome.of(accepted: true, result: "Código QR: hola", availability: .read, lastPhrase: "Escaneado")
        XCTAssertEqual(outcome, .used("Código QR: hola"))
    }

    /// Android's ScanResult.warnings: the accepted result carries its link's warnings.
    func testAnAcceptedLinkCarriesItsWarnings() {
        let outcome = ScanOutcome.of(accepted: true, result: "Enlace", warnings: ["No usa https."],
                                     availability: .read, lastPhrase: "")
        XCTAssertEqual(outcome, .used("Enlace", warnings: ["No usa https."]))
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
        let outcome = ScanOutcome.of(accepted: false, result: "Código QR: hola", availability: .read, lastPhrase: "Escaneado")
        XCTAssertEqual(outcome, .readNotUsed)
    }

    func testEveryNoticeEndsAsAnErrorWithItsPhrase() {
        for notice: CameraScanner.Availability in [.denied, .noCamera, .failed] {
            let outcome = ScanOutcome.of(accepted: false, result: "", availability: notice, lastPhrase: "aviso")
            XCTAssertEqual(outcome, .error("aviso"), "\(notice)")
        }
    }

    /// The outcome is read before stop() moves `.scanning` to `.unknown`; either way, leaving
    /// without a read is a cancel, never an error.
    func testLeavingWithoutAReadIsCancelled() {
        for state: CameraScanner.Availability in [.unknown, .requesting, .scanning] {
            let outcome = ScanOutcome.of(accepted: false, result: "", availability: state, lastPhrase: "Buscando")
            XCTAssertEqual(outcome, .cancelled, "\(state)")
        }
    }
}
