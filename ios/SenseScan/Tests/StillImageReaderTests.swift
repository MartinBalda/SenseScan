@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import AVFoundation
import ImageIO
import SenseScanCore
import Vision
import XCTest

/// The picked image's reader. Decoding is checked on the iPhone,
/// as the camera's is; these pin the size it reads at, what does not open, and Vision's formats.
final class StillImageReaderTests: XCTestCase {
    /// A PNG of `width` x `height` pixels, all black.
    private func png(width: Int, height: Int) throws -> Data {
        try image(width: width, height: height, type: "public.png")
    }

    /// A JPEG, as the camera writes a photo.
    private func jpeg(width: Int, height: Int) throws -> Data {
        try image(width: width, height: height, type: "public.jpeg")
    }

    private func image(width: Int, height: Int, type: String) throws -> Data {
        let context = try XCTUnwrap(CGContext(data: nil, width: width, height: height, bitsPerComponent: 8,
                                              bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(),
                                              bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue))
        context.setFillColor(CGColor(red: 0, green: 0, blue: 0, alpha: 1))
        context.fill(CGRect(x: 0, y: 0, width: width, height: height))
        let image = try XCTUnwrap(context.makeImage())
        let data = NSMutableData()
        let destination = try XCTUnwrap(CGImageDestinationCreateWithData(data, type as CFString, 1, nil))
        CGImageDestinationAddImage(destination, image, nil)
        XCTAssertTrue(CGImageDestinationFinalize(destination))
        return data as Data
    }

    /// A 12 MP photo is read at half its size, 2016 pixels, keeping its proportions: a JPEG decodes
    /// straight to half, while 2048 needed the whole 48 MB photo in memory first, more than the share
    /// sheet's 120 MB allows next to ML Kit.
    func testALargePhotoIsDecodedScaledDown() throws {
        let picture = try XCTUnwrap(StillImageReader.upright(try jpeg(width: 4032, height: 3024)))
        XCTAssertEqual(picture.width, 2016)
        XCTAssertEqual(picture.height, 1512)
    }

    /// The longest side is halved until it is at most 2048, as Android's MAX_SIDE allows.
    func testTheDecodedSideHalvesUntilItFits() {
        XCTAssertEqual(StillImageReader.decodedSide(longest: 4032), 2016)
        XCTAssertEqual(StillImageReader.decodedSide(longest: 8064), 2016)
        XCTAssertEqual(StillImageReader.decodedSide(longest: 5712), 1428)
        XCTAssertEqual(StillImageReader.decodedSide(longest: 2048), 2048)
        XCTAssertEqual(StillImageReader.decodedSide(longest: 800), 800)
    }

    /// Only a photo halves: JPEG and HEIC decode straight to a half, a PNG screenshot does not, so
    /// it reads at 2048 instead of losing half its detail.
    func testOnlyPhotosHalve() {
        XCTAssertTrue(StillImageReader.halvesToFit(typeIdentifier: "public.jpeg"))
        XCTAssertTrue(StillImageReader.halvesToFit(typeIdentifier: "public.heic"))
        XCTAssertTrue(StillImageReader.halvesToFit(typeIdentifier: "public.heif"))
        XCTAssertFalse(StillImageReader.halvesToFit(typeIdentifier: "public.png"))
        XCTAssertFalse(StillImageReader.halvesToFit(typeIdentifier: nil))
        XCTAssertEqual(StillImageReader.decodedSide(longest: 2560, halving: false), 2048)
        XCTAssertEqual(StillImageReader.decodedSide(longest: 1500, halving: false), 1500)
    }

    func testALargeScreenshotReadsAtTheFullLimit() throws {
        let picture = try XCTUnwrap(StillImageReader.upright(try png(width: 2560, height: 1440)))
        XCTAssertEqual(picture.width, 2048)
        XCTAssertEqual(picture.height, 1152)
    }

    func testASmallImageKeepsItsSize() throws {
        let picture = try XCTUnwrap(StillImageReader.upright(try png(width: 800, height: 600)))
        XCTAssertEqual(picture.width, 800)
        XCTAssertEqual(picture.height, 600)
    }

    func testNothingPickedDoesNotOpen() async {
        let codes = await StillImageReader.read(nil)
        XCTAssertNil(codes)
    }

    func testAFileThatIsNotAnImageDoesNotOpen() async {
        let codes = await StillImageReader.read(Data("not an image".utf8))
        XCTAssertNil(codes)
    }

    private struct Broken: Error {}

    /// The app's reader answers when it read something, and Vision is not asked.
    func testTheFirstReaderIsEnoughWhenItReads() throws {
        let first = FakeCodeReader(name: "first") { [FakeCodeReader.code("hello")] }
        let second = FakeCodeReader(name: "second") { [FakeCodeReader.code("other")] }
        let read = StillImageReader.codes(in: try blank(), first: first, second: second)
        XCTAssertEqual(read.codes.map(\.value), ["hello"])
        XCTAssertEqual(read.reader, "first")
        XCTAssertEqual(second.calls, 0)
    }

    /// The second reader answers when the first reads nothing, sees a code it cannot read, or fails.
    func testTheSecondReaderAnswersForTheFirst() throws {
        let answers: [() throws -> [DetectedCode]] = [
            { [] }, { [FakeCodeReader.code(nil)] }, { throw Broken() },
        ]
        for answer in answers {
            let second = FakeCodeReader(name: "second") { [FakeCodeReader.code("other")] }
            let read = StillImageReader.codes(in: try blank(), first: FakeCodeReader(name: "first", answer), second: second)
            XCTAssertEqual(read.codes.map(\.value), ["other"])
            XCTAssertEqual(read.reader, "second")
        }
    }

    /// An app that reads with Vision alone does not search the same picture twice.
    func testTheSameReaderIsNotAskedTwice() throws {
        let first = FakeCodeReader(name: "vision") { [] }
        let second = FakeCodeReader(name: "vision") { [] }
        XCTAssertTrue(StillImageReader.codes(in: try blank(), first: first, second: second).codes.isEmpty)
        XCTAssertEqual(first.calls, 1)
        XCTAssertEqual(second.calls, 0)
    }

    private func blank() throws -> CGImage {
        try XCTUnwrap(StillImageReader.upright(try png(width: 20, height: 20)))
    }

    /// Retail and industrial codes Vision reads on a whole image get their own core format.
    func testVisionFormatsMapToTheCore() {
        XCTAssertEqual(VisionCodeReader.coreFormat(.ean13), .ean13)
        XCTAssertEqual(VisionCodeReader.coreFormat(.upce), .upcE)
        XCTAssertEqual(VisionCodeReader.coreFormat(.i2of5), .itf)
        XCTAssertEqual(VisionCodeReader.coreFormat(.itf14), .itf)
        XCTAssertEqual(VisionCodeReader.coreFormat(.qr), .qrCode)
        XCTAssertEqual(VisionCodeReader.coreFormat(.gs1DataBarExpanded), .gs1DatabarExpanded)
    }

    /// Every symbology asked of Vision maps to a format the core knows.
    func testEverySymbologyAskedHasACoreFormat() {
        for symbology in VisionCodeReader.symbologies {
            XCTAssertNotEqual(VisionCodeReader.coreFormat(symbology), .unknown, symbology.rawValue)
        }
    }

    /// The fixed-width block of an invented Ontario health card, 87 characters.
    private let ontarioBlock = "@ON HC01.1" + " " + "AB1234567" + "1234567897" + "ANA PRUEBA".padding(toLength: 28, withPad: " ", startingAt: 0)
        + "19900102" + " " + "20240304" + "20290102" + "  " + "AB"

    /// An Ontario health card's PDF417 is binary, so Vision gives it no text: its bytes are read
    /// as the card. The fixture is a simulated card's code,
    /// invented data, 911 bytes, 25 columns, error correction level 6 like the real card.
    /// Device only, like `SecondReaderTests`: in the simulator Vision's barcode detector reads
    /// nothing (this test failed there in build 19).
    func testAnOntarioHealthCardIsReadFromItsBytes() throws {
        #if targetEnvironment(simulator)
        throw XCTSkip("Vision reads no barcode in the simulator (ios-app.md L146, L147)")
        #endif
        guard #available(iOS 17.0, *) else { throw XCTSkip("Vision gives a code's bytes from iOS 17") }
        let url = try XCTUnwrap(Bundle(for: StillImageReaderTests.self)
            .url(forResource: "sensescan_prueba_tarjeta_salud_ontario_codigo", withExtension: "png"))
        let picture = try XCTUnwrap(StillImageReader.upright(try Data(contentsOf: url)))
        let value = try XCTUnwrap(StillImageReader.codes(in: picture).first?.value)
        XCTAssertEqual(value, ontarioBlock)
        XCTAssertNotNil(CanadianHealthCardKt.parseCanadianHealthCard(raw: value))
    }

    /// The bytes become the card's block only when they are one; anything else stays unread.
    func testOnlyOntarioBytesAreAdmitted() {
        let tail = Data((0..<824).map { UInt8(truncatingIfNeeded: $0 &* 37) })
        XCTAssertEqual(StillImageReader.ontarioText(Data(ontarioBlock.utf8) + tail), ontarioBlock)
        XCTAssertNil(StillImageReader.ontarioText(Data(repeating: 0x41, count: 911)))
        XCTAssertNil(StillImageReader.ontarioText(Data(ontarioBlock.prefix(40).utf8)))
        XCTAssertNil(StillImageReader.ontarioText(nil))
    }

    /// The choice both readers share: text wins; a PDF417 with no text becomes
    /// the card only when its bytes are one; any other code keeps the reader's value.
    func testTheReadValueRule() {
        let card = Data(ontarioBlock.utf8) + Data(repeating: 0, count: 824)
        XCTAssertEqual(StillImageReader.readValue(text: "hello", isPdf417: true, bytes: card), "hello")
        XCTAssertEqual(StillImageReader.readValue(text: nil, isPdf417: true, bytes: card), ontarioBlock)
        XCTAssertEqual(StillImageReader.readValue(text: "", isPdf417: true, bytes: card), ontarioBlock)
        XCTAssertEqual(StillImageReader.readValue(text: "", isPdf417: true, bytes: Data(repeating: 1, count: 900)), "")
        XCTAssertNil(StillImageReader.readValue(text: nil, isPdf417: true, bytes: nil))
        XCTAssertEqual(StillImageReader.readValue(text: "", isPdf417: false, bytes: card), "")
        XCTAssertNil(StillImageReader.readValue(text: nil, isPdf417: false, bytes: card))
    }
    /// The still is taken in silence where iOS allows it (the shutter sound was annoying). Where the law keeps it, the setting stays off, since
    /// asking for it there makes capturePhoto throw.
    func testTheStillIsSilentWhereTheShutterCanBeSilenced() throws {
        guard #available(iOS 18.0, *) else { throw XCTSkip("Shutter suppression needs iOS 18") }
        XCTAssertTrue(CameraScanner.stillSettings(flashOff: true, shutterSuppressionSupported: true)
            .isShutterSoundSuppressionEnabled)
        XCTAssertFalse(CameraScanner.stillSettings(flashOff: true, shutterSuppressionSupported: false)
            .isShutterSoundSuppressionEnabled)
    }

    /// The other still settings stay as they were: no flash, speed first.
    func testTheStillKeepsTheTorchAndPrefersSpeed() {
        let settings = CameraScanner.stillSettings(flashOff: true, shutterSuppressionSupported: false)
        XCTAssertEqual(settings.flashMode, .off)
        XCTAssertEqual(settings.photoQualityPrioritization, .speed)
    }
}
