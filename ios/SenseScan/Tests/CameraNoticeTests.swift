@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The camera's spoken notices under VoiceOver.
final class CameraNoticeTests: XCTestCase {
    /// Android's first-time hint (`NoticeKeys.firstTime`), said each time the camera screen
    /// opens; the iPhone never had it.
    func testTheCameraOpensWithTheFirstTimeHint() {
        XCTAssertEqual(CameraScanner.openingHint(language: .spanish),
                       "Mueve el teléfono despacio; los sonidos te guían hacia el código.")
    }

    /// A state phrase interrupts, so a notice still being posted again is stale and stops; a
    /// queued phrase leaves it.
    func testAStatePhraseStopsAPendingRepost() {
        XCTAssertTrue(GuidanceSpeaker.cancelsPendingRepost(queued: false))
        XCTAssertFalse(GuidanceSpeaker.cancelsPendingRepost(queued: true))
    }
}
