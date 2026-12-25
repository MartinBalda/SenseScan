@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// «Cómo usar SenseScan», as Android's HelpActivity and HelpContent.
final class GuideTests: XCTestCase {
    func testTheTopicsAreAndroidsTenInItsOrder() {
        XCTAssertEqual(GuideTopic.allCases.map(\.headingKey), [
            "help_s1_heading", "help_s2_heading", "help_s3_heading", "help_s4_heading",
            "help_s4_link_warnings_heading", "help_s4_products_heading", "help_s4_code_types_heading",
            "help_s5_heading", "help_s6_heading", "help_s7_heading",
        ])
    }

    func testEachTopicButTheLastOffersTheNextOne() {
        XCTAssertEqual(GuideTopic.camera.next, .multipleCodes)
        XCTAssertEqual(GuideTopic.settings.next, .accessibilityTips)
        XCTAssertNil(GuideTopic.accessibilityTips.next)
    }

    func testEveryGuideStringExistsInEnglishAndSpanish() throws {
        let keys = GuideTopic.allCases.map(\.headingKey)
            + ["help_title", "help_topics_heading", "help_next_topic %@", "first_steps_title", "first_steps_index_line"]
        for language in ["en", "es"] {
            let path = try XCTUnwrap(AppText.bundle.path(forResource: "Localizable", ofType: "strings",
                                                                          inDirectory: nil, forLocalization: language))
            let table = try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
            for key in keys { XCTAssertNotNil(table[key], "\(language): \(key)") }
        }
    }

    // «Cómo usar SenseScan» is the help row's own words on the home screen.
    func testTheGuideTitleIsTheHomeRowsLabel() throws {
        let path = try XCTUnwrap(AppText.bundle.path(forResource: "Localizable", ofType: "strings",
                                                  inDirectory: nil, forLocalization: "es"))
        let table = try XCTUnwrap(NSDictionary(contentsOfFile: path) as? [String: String])
        XCTAssertEqual(table["help_title"], table["help"])
    }
}
