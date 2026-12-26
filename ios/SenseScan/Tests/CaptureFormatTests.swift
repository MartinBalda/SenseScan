@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// The camera format and the focus-distance zoom.
final class CaptureFormatTests: XCTestCase {
    private func size(_ width: Int32, _ height: Int32, fps: Double = 30) -> CaptureFormat.Candidate {
        CaptureFormat.Candidate(width: width, height: height, maxFrameRate: fps)
    }

    func testPicksTheSmallestFourThreeFormatAtLeastAndroidsWidth() {
        let candidates = [
            size(1920, 1080), size(640, 480), size(4032, 3024), size(1920, 1440), size(3088, 2316),
        ]
        XCTAssertEqual(CaptureFormat.pick(candidates), 3)
    }

    func testTakesTheFirstOfTwoEqualFormats() {
        let candidates = [size(1280, 720), size(1920, 1440), size(1920, 1440)]
        XCTAssertEqual(CaptureFormat.pick(candidates), 1)
    }

    func testSkipsFormatsSlowerThanThirtyFramesASecond() {
        let candidates = [size(1440, 1080, fps: 15), size(1920, 1440, fps: 30)]
        XCTAssertEqual(CaptureFormat.pick(candidates), 1)
    }

    func testKeepsThePresetWhenNoFourThreeFormatIsLargeEnough() {
        XCTAssertNil(CaptureFormat.pick([size(1920, 1080), size(640, 480), size(1280, 960)]))
    }

    func testShortSideFieldOfViewOfFourThree() {
        // tan(30) * 3/4 = 0.433, atan = 23.4 degrees, twice that.
        XCTAssertEqual(CaptureFormat.shortSideFieldOfView(longSideDegrees: 60, width: 4, height: 3),
                       46.8, accuracy: 0.1)
    }

    func testNoZoomWhenTheCameraFocusesCloseEnough() {
        // A 20 mm code fills 0.2 of a 47-degree view at 100 / (2 tan 23.5) = 115 mm.
        XCTAssertEqual(CaptureFormat.focusZoom(minimumFocusDistanceMm: 50, fieldOfViewDegrees: 47,
                                               codeWidthMm: 20, fill: 0.2), 1, accuracy: 0.001)
    }

    func testZoomsByTheFocusDistanceRatio() {
        XCTAssertEqual(CaptureFormat.focusZoom(minimumFocusDistanceMm: 230, fieldOfViewDegrees: 47,
                                               codeWidthMm: 20, fill: 0.2), 2, accuracy: 0.01)
    }

    func testNoZoomWhenTheFocusDistanceIsUnknown() {
        XCTAssertEqual(CaptureFormat.focusZoom(minimumFocusDistanceMm: -1, fieldOfViewDegrees: 47,
                                               codeWidthMm: 20, fill: 0.2), 1)
    }
}
