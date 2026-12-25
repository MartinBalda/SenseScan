@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// «Acerca de», as Android's AboutActivity.
final class AboutScreenTests: XCTestCase {
    func testTheVersionSaysTheTestFlightBuildToo() {
        XCTAssertEqual(AboutScreen.version(short: "0.1.0", build: "1012"), "0.1.0 (1012)")
        XCTAssertEqual(AboutScreen.version(short: "0.1.0", build: nil), "0.1.0")
        XCTAssertEqual(AboutScreen.version(short: nil, build: nil), "")
    }

    func testFeedbackOpensADraftToTheContactWithTheAppAsSubject() {
        XCTAssertEqual(AboutScreen.feedbackURL.absoluteString, "mailto:sensescan.app@gmail.com?subject=SenseScan")
    }

    func testThePrivacyPolicyOpensInTheAppsLanguage() {
        XCTAssertEqual(AboutScreen.privacyPolicyURL(spanish: true).absoluteString,
                       "https://martinbalda.github.io/sensescan-privacy/es.html")
        XCTAssertEqual(AboutScreen.privacyPolicyURL(spanish: false).absoluteString,
                       "https://martinbalda.github.io/sensescan-privacy/")
    }

    func testTheLicenseIsApache2() {
        XCTAssertEqual(AboutScreen.licenseURL.absoluteString, "https://www.apache.org/licenses/LICENSE-2.0")
    }

    /// The core bundles the Public Suffix List, so its license is named.
    func testTheThirdPartyComponentsNameThePublicSuffixList() {
        XCTAssertEqual(AboutScreen.thirdPartyKeys,
                       ["about_third_party_mlkit", "about_third_party_psl", "about_third_party_off", "about_third_party_note"])
        XCTAssertTrue(NSLocalizedString("about_third_party_psl", comment: "").contains("Mozilla"))
    }

    // The screen draws its title, then one heading per section in this order.
    func testTheHeadingsAreAndroidsInItsOrder() {
        XCTAssertEqual(AboutScreen.Section.allCases.map(\.headingKey),
                       ["about_license_heading", "about_third_party_heading", "about_privacy_heading", "about_contact_heading"])
        XCTAssertEqual(AboutScreen.headingKeys, ["about_heading"] + AboutScreen.Section.allCases.map(\.headingKey))
    }
}
