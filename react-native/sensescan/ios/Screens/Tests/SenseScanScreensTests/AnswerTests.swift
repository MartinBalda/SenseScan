@testable import SenseScanKit
@testable import SenseScanScreens
import XCTest

/// JavaScript receives the same as on Android: see AnswerTest.kt.
final class AnswerTests: XCTestCase {
    func testAnAcceptedCodeCrossesWithItsWarnings() {
        let result = ScanResult(value: "http://example.com", formatName: "QR code", description: "Web link: example.com",
                                warnings: [ScanWarning(kind: .notHttps, message: "The link is not secure.")])
        assert(.used(result), gives: [
            "type": "used", "value": "http://example.com", "format": "QR code",
            "description": "Web link: example.com",
            "warnings": [["kind": "notHttps", "message": "The link is not secure."]],
        ])
    }

    func testEveryWarningHasTheNameJavaScriptKnows() {
        let names: [(ScanWarning.Kind, String)] = [
            (.notHttps, "notHttps"), (.ipAddress, "ipAddress"), (.punycode, "punycode"), (.userInfo, "userInfo"),
            (.unusualPort, "unusualPort"), (.embeddedDomain, "embeddedDomain"), (.lookalikeBrand, "lookalikeBrand"),
            (.hiddenCharacters, "hiddenCharacters"), (.invalidAmount, "invalidAmount"),
            (.expiredProduct, "expiredProduct"), (.unreadableContent, "unreadableContent"), (.partlyRead, "partlyRead"),
        ]
        for (kind, name) in names {
            let result = ScanResult(value: "1", formatName: "", description: "", warnings: [ScanWarning(kind: kind, message: "")])
            let warnings = ScanOutcome.used(result).answer["warnings"] as? [[String: String]]
            XCTAssertEqual(warnings?.first?["kind"], name)
        }
    }

    func testLeavingSaysWhetherACodeWasRead() {
        assert(.readNotUsed, gives: ["type": "readNotUsed"])
        assert(.cancelled, gives: ["type": "cancelled"])
    }

    func testAnErrorCrossesWithItsReasonAndItsSentence() {
        let names: [(ScanError.Reason, String)] = [
            (.cameraPermissionDenied, "cameraPermissionDenied"), (.noCamera, "noCamera"), (.cameraFailed, "cameraFailed"),
            (.imageUnreadable, "imageUnreadable"), (.noCodeFound, "noCodeFound"),
        ]
        for (reason, name) in names {
            assert(.error(ScanError(reason: reason, message: "A sentence.")),
                   gives: ["type": "error", "reason": name, "message": "A sentence."])
        }
    }

    private func assert(_ outcome: ScanOutcome, gives expected: [String: Any], line: UInt = #line) {
        XCTAssertEqual(outcome.answer as NSDictionary, expected as NSDictionary, line: line)
    }
}
