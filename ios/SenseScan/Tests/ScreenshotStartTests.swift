@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// The screens CI's simulator screenshots open directly.
final class ScreenshotStartTests: XCTestCase {
    func testOnlyTheKnownScreensAreOpened() {
        XCTAssertEqual(ScreenshotStart.of("scan"), .scan)
        XCTAssertEqual(ScreenshotStart.of("settings"), .settings)
        XCTAssertNil(ScreenshotStart.of(nil))
        XCTAssertNil(ScreenshotStart.of("Settings"))
        XCTAssertNil(ScreenshotStart.of("help"))
    }

    /// The screens added after the first screenshots: the guide, the first steps,
    /// practice and About, so the designers get every screen the home screen opens.
    func testTheGuideFirstStepsPracticeAndAboutAreOpened() {
        XCTAssertEqual(ScreenshotStart.of("guide"), .guide)
        XCTAssertEqual(ScreenshotStart.of("first-steps"), .firstSteps)
        XCTAssertEqual(ScreenshotStart.of("practice"), .practice)
        XCTAssertEqual(ScreenshotStart.of("about"), .about)
        XCTAssertNil(ScreenshotStart.of("Guide"))
        XCTAssertNil(ScreenshotStart.of("home"))
    }

    /// Practice scrolled to its end, so the designers get the
    /// phrase and direction buttons, which the top of the screen does not reach.
    func testPracticeCanOpenAtItsEnd() {
        XCTAssertEqual(ScreenshotStart.of("practice-end"), .practiceEnd)
        XCTAssertEqual(ScreenshotStart.of("practice"), .practice)
        XCTAssertNil(ScreenshotStart.of("practice-End"))
    }

    /// The app tells ci/screenshots.sh it is on screen with a file, instead of the script waiting
    /// a fixed 6 s, after which 4 of 35 captures were still blank.
    func testTheReadyMarkIsAFileTheScriptCanFind() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent(UUID().uuidString, isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let file = directory.appendingPathComponent("screenshot-ready")

        XCTAssertEqual(ScreenshotReady.fileName, "screenshot-ready")
        XCTAssertFalse(FileManager.default.fileExists(atPath: file.path))
        ScreenshotReady.mark(in: directory)
        XCTAssertTrue(FileManager.default.fileExists(atPath: file.path))
        ScreenshotReady.mark(in: directory)
        XCTAssertTrue(FileManager.default.fileExists(atPath: file.path))
    }

    /// The mark comes after practice's scroll to its end, so a `practice-end` capture never shows
    /// the top of the screen (review of d7ac60a9, R2-001).
    func testTheReadyMarkWaitsForPracticesScroll() {
        XCTAssertGreaterThan(ScreenshotReady.delay, PracticeView.scrollToEndDelay)
    }
}
