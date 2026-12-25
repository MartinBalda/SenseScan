@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The iPhone app names the device «iPhone», as its other texts do, never «teléfono» or «phone».
final class DeviceWordingTests: XCTestCase {
    private let keys = ["lookup_saved_description", "lookup_clear_confirm_message",
                        "label_delete_message", "about_privacy_p2"]

    func testTheSavedDataTextsSayThisIPhone() {
        for key in keys {
            let spanish = GuideText.label(key, .spanish)
            let english = GuideText.label(key, .english)
            XCTAssertTrue(spanish.contains("este iPhone"), "\(key): \(spanish)")
            XCTAssertFalse(spanish.contains("teléfono"), "\(key): \(spanish)")
            XCTAssertTrue(english.contains("this iPhone"), "\(key): \(english)")
            XCTAssertFalse(english.contains("this phone"), "\(key): \(english)")
        }
    }

    /// «Acerca de» says where codes are read: on your iPhone.
    func testCodesAreReadOnYourIPhone() {
        XCTAssertTrue(GuideText.label("about_privacy_p1", .spanish).hasPrefix("Los códigos se leen en tu iPhone."))
        XCTAssertTrue(GuideText.label("about_privacy_p1", .english).hasPrefix("Codes are read on your iPhone."))
    }
}
