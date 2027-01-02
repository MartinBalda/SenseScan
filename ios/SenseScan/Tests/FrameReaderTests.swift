import CoreMedia
import CoreVideo
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// What a camera frame gives whichever library reads the codes: the guidance toward a code nobody
/// has read yet, the second reader's turn and the light for the torch are SenseScan's own.
final class FrameReaderTests: XCTestCase {
    /// What a frame reader handed on, and what it asked the second reader.
    private final class Seen: @unchecked Sendable {
        var codes: [[DetectedCode]] = []
        var luma: [Int] = []
        var secondAsked: [[CGRect]] = []
    }

    private struct Broken: Error {}

    private func frameReader(_ reader: FakeCodeReader, second: [DetectedCode] = [],
                             seen: Seen) -> FrameReader {
        FrameReader(reader: reader,
                    secondRead: { _, boxes in seen.secondAsked.append(boxes); return second },
                    deliver: { seen.codes.append($0) },
                    luma: { seen.luma.append($0) })
    }

    /// A camera frame with a barcode-like pattern in the middle.
    private func barsFrame() throws -> CMSampleBuffer {
        let pixels = try GraySamplerTests.cameraFrame()
        var format: CMVideoFormatDescription?
        CMVideoFormatDescriptionCreateForImageBuffer(allocator: nil, imageBuffer: pixels, formatDescriptionOut: &format)
        var timing = CMSampleTimingInfo(duration: .invalid, presentationTimeStamp: .zero, decodeTimeStamp: .invalid)
        var frame: CMSampleBuffer?
        CMSampleBufferCreateReadyWithImageBuffer(allocator: nil, imageBuffer: pixels,
                                                 formatDescription: try XCTUnwrap(format),
                                                 sampleTiming: &timing, sampleBufferOut: &frame)
        return try XCTUnwrap(frame)
    }

    /// A code the reader does not report still guides: the locator's box is handed on, unread.
    func testACodeTheReaderMissesStillGuides() throws {
        let seen = Seen()
        frameReader(FakeCodeReader { [] }, seen: seen).read(try barsFrame())
        let codes = try XCTUnwrap(seen.codes.first)
        XCTAssertEqual(codes.map(\.type), ["locator-bars"])
        let code = try XCTUnwrap(codes.first)
        XCTAssertNil(code.value)
        XCTAssertEqual(code.bounds.midX, 580.0 / 1440, accuracy: 0.05)
        XCTAssertEqual(code.bounds.midY, 450.0 / 1080, accuracy: 0.05)
    }

    /// The second reader is asked about what the locator found, and its read is what counts.
    func testTheSecondReaderReadsWhatTheLocatorFound() throws {
        let seen = Seen()
        frameReader(FakeCodeReader { [] }, second: [FakeCodeReader.code("hello")], seen: seen).read(try barsFrame())
        XCTAssertEqual(seen.secondAsked.count, 1)
        XCTAssertEqual(seen.secondAsked.first?.count, 1)
        XCTAssertEqual(seen.codes.first?.map(\.value), ["hello"])
    }

    /// A code the reader saw and could not read goes to the second reader, around its own box.
    func testTheSecondReaderTriesACodeSeenButNotRead() throws {
        let seen = Seen()
        frameReader(FakeCodeReader { [FakeCodeReader.code(nil)] }, second: [FakeCodeReader.code("hello")], seen: seen)
            .read(try barsFrame())
        XCTAssertEqual(seen.secondAsked, [[FakeCodeReader.code(nil).bounds]])
        XCTAssertEqual(seen.codes.first?.map(\.value), ["hello"])
    }

    /// When nobody can read it, the code seen still guides.
    func testAnUnreadCodeStillGuidesWhenTheSecondReaderFails() throws {
        let seen = Seen()
        frameReader(FakeCodeReader { [FakeCodeReader.code(nil)] }, seen: seen).read(try barsFrame())
        XCTAssertEqual(seen.codes.first?.map(\.type), ["fake"])
        XCTAssertEqual(seen.codes.first?.map(\.value), [nil])
    }

    /// Two frames far enough apart for the second reader to run on both.
    private func twoSecondReads(_ reader: FakeCodeReader) throws -> [[CGRect]] {
        let seen = Seen()
        let frames = frameReader(reader, seen: seen)
        let frame = try barsFrame()
        frames.read(frame)
        Thread.sleep(forTimeInterval: Double(SecondReaderSchedule.intervalMillis) / 1000 + 0.05)
        frames.read(frame)
        return seen.secondAsked
    }

    /// Every other try reads the whole frame, in case the box seen missed part of the code.
    func testEveryOtherSecondReadTakesTheWholeFrame() throws {
        let asked = try twoSecondReads(FakeCodeReader { [FakeCodeReader.code(nil)] })
        XCTAssertEqual(asked, [[FakeCodeReader.code(nil).bounds], []])
    }

    /// When Vision is the reader it has just searched the whole frame, so it looks again only
    /// around the box.
    func testVisionDoesNotSearchTheWholeFrameTwice() throws {
        let box = FakeCodeReader.code(nil).bounds
        let asked = try twoSecondReads(FakeCodeReader(name: VisionCodeReader().name) { [FakeCodeReader.code(nil)] })
        XCTAssertEqual(asked, [[box], [box]])
    }

    func testACodeReadGoesStraightThrough() throws {
        let seen = Seen()
        frameReader(FakeCodeReader { [FakeCodeReader.code("hello")] }, seen: seen).read(try barsFrame())
        XCTAssertEqual(seen.codes.first?.map(\.value), ["hello"])
        XCTAssertTrue(seen.secondAsked.isEmpty)
    }

    func testAFrameTheReaderFailsOnHandsOnNothing() throws {
        let seen = Seen()
        frameReader(FakeCodeReader { throw Broken() }, seen: seen).read(try barsFrame())
        XCTAssertTrue(seen.codes.isEmpty)
        XCTAssertTrue(seen.secondAsked.isEmpty)
    }

    /// The light is measured on the 1st frame and every 5th after it, for the torch.
    func testTheLightIsMeasuredWhateverTheReader() throws {
        let seen = Seen()
        let reader = frameReader(FakeCodeReader { [] }, seen: seen)
        let frame = try barsFrame()
        for _ in 0 ..< 6 { reader.read(frame) }
        XCTAssertEqual(seen.luma.count, 2)
        XCTAssertGreaterThan(try XCTUnwrap(seen.luma.first), 150)
    }

    /// Paused under «Ayuda» or «Configuración», a frame is neither read nor measured.
    func testAPausedReaderReadsNothing() throws {
        let seen = Seen()
        let fake = FakeCodeReader { [FakeCodeReader.code("hello")] }
        let reader = frameReader(fake, seen: seen)
        reader.setReading(false)
        reader.read(try barsFrame())
        XCTAssertEqual(fake.calls, 0)
        XCTAssertTrue(seen.codes.isEmpty)
        XCTAssertTrue(seen.luma.isEmpty)
        reader.setReading(true)
        reader.read(try barsFrame())
        XCTAssertEqual(seen.codes.count, 1)
    }
}
