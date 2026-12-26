@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// Apple's privacy manifest: App Store Connect refuses an app that uses certain functions of iOS
/// without saying why. The app and the package each carry theirs, so that another app gets the
/// package's with it.
final class PrivacyManifestTests: XCTestCase {
    private func manifest(_ bundle: Bundle) throws -> [String: Any] {
        let file = try XCTUnwrap(bundle.url(forResource: "PrivacyInfo", withExtension: "xcprivacy"))
        return try XCTUnwrap(NSDictionary(contentsOf: file) as? [String: Any])
    }

    func testTheAppAndThePackageSayWhyTheyUseWhatAppleAsksAbout() throws {
        for (name, bundle) in [("app", Bundle.main), ("package", ScreenText.bundle)] {
            let uses = try XCTUnwrap(manifest(bundle)["NSPrivacyAccessedAPITypes"] as? [[String: Any]], name)
            var reasons: [String: [String]] = [:]
            for use in uses {
                let api = try XCTUnwrap(use["NSPrivacyAccessedAPIType"] as? String, name)
                reasons[api] = try XCTUnwrap(use["NSPrivacyAccessedAPITypeReasons"] as? [String], name)
            }
            XCTAssertEqual(reasons, [
                "NSPrivacyAccessedAPICategoryUserDefaults": ["CA92.1"],
                "NSPrivacyAccessedAPICategorySystemBootTime": ["35F9.1"],
            ], name)
        }
    }

    func testNeitherTracks() throws {
        for (name, bundle) in [("app", Bundle.main), ("package", ScreenText.bundle)] {
            XCTAssertEqual(try manifest(bundle)["NSPrivacyTracking"] as? Bool, false, name)
        }
    }
}
