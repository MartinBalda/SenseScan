import CoreHaptics
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// Android's waveform shape (off, on, off, on…) as Core Haptics events.
final class HapticSegmentTests: XCTestCase {
    func testOnTimesBecomeEventsAndOffTimesBecomeGaps() {
        let segment = HapticRenderer.segment([0, 0.1, 0.05, 0.1], from: 0, to: 4)
        XCTAssertEqual(segment.events.count, 2)
        XCTAssertEqual(segment.events[0].relativeTime, 0, accuracy: 0.0001)
        XCTAssertEqual(segment.events[0].duration, 0.1, accuracy: 0.0001)
        XCTAssertEqual(segment.events[1].relativeTime, 0.15, accuracy: 0.0001)
        XCTAssertEqual(segment.duration, 0.25, accuracy: 0.0001)
    }

    /// A loop that starts mid-plan keeps the plan's parity: index 2 is off, index 3 is on.
    func testLoopSegmentKeepsThePlanParityAndItsTrailingPause() {
        let segment = HapticRenderer.segment([0.2, 0.1, 0.3, 0.05, 0.4], from: 2, to: 5)
        XCTAssertEqual(segment.events.count, 1)
        XCTAssertEqual(segment.events[0].relativeTime, 0.3, accuracy: 0.0001)
        XCTAssertEqual(segment.events[0].duration, 0.05, accuracy: 0.0001)
        XCTAssertEqual(segment.duration, 0.75, accuracy: 0.0001)
    }

    /// An intro of only off time has no events; play() skips it instead of failing.
    func testOffOnlyIntroHasNoEvents() {
        let segment = HapticRenderer.segment([0.2, 0.1], from: 0, to: 1)
        XCTAssertTrue(segment.events.isEmpty)
        XCTAssertEqual(segment.duration, 0.2, accuracy: 0.0001)
    }

    func testZeroLengthOnTimeIsSkipped() {
        let segment = HapticRenderer.segment([0, 0, 0.1], from: 0, to: 3)
        XCTAssertTrue(segment.events.isEmpty)
        XCTAssertEqual(segment.duration, 0.1, accuracy: 0.0001)
    }
}
