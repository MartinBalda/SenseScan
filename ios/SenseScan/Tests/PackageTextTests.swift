@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import ImageIO
import SenseScanCore
import UIKit
import XCTest

/// «Escanear el texto del producto» on the iPhone, as
/// Android's PackageTextActivity and PersonalLabelController.
final class PackageTextTests: XCTestCase {
    /// The button follows «Guardar un nombre para este producto», never with a saved name, and
    /// is never the primary.
    func testThePackageTextButtonFollowsSaveName() {
        XCTAssertEqual(LabelState.offerSave.buttons, [.saveName, .readPackageText])
        XCTAssertEqual(LabelState.saved("Jabón").buttons, [.changeName, .deleteName])
        XCTAssertFalse(ResultButton.readPackageText.canBePrimary)
        XCTAssertEqual(ResultButton.readPackageText.titleKey(detailsSpeaking: false), "package_text_button")
    }

    /// The checked lines in list order, each trimmed, joined with one space; nil when none.
    func testUseAsNameJoinsTheCheckedLinesInListOrder() {
        let lines = ["DOVE", "  Jabón de tocador ", "100 g"]
        XCTAssertEqual(PackageTextChoice.name(lines: lines, checked: [2, 0]), "DOVE 100 g")
        XCTAssertEqual(PackageTextChoice.name(lines: lines, checked: [1]), "Jabón de tocador")
        XCTAssertNil(PackageTextChoice.name(lines: lines, checked: []))
    }

    /// The core's count, then the turn to make when the text was not upright.
    func testTheStatusSaysTheCountAndTheTurn() {
        XCTAssertEqual(PackageTextChoice.status(count: 1, orientation: .upright, language: .spanish),
                       "Se encontró 1 línea de texto. Márcala si forma el nombre.")
        XCTAssertEqual(PackageTextChoice.status(count: 1, orientation: .upsideDown, language: .spanish),
                       "Se encontró 1 línea de texto. Márcala si forma el nombre. El texto está al revés: gira el producto.")
    }

    /// Vision's normalized corners (bottom-left origin) become the core's line: height from the
    /// left edge, top and left in pixels from the top-left, and the angle clockwise positive.
    func testAVisionLineBecomesARecognizedLine() {
        let size = CGSize(width: 1000, height: 2000)
        let flat = PackageTextVision.line(text: "DOVE", topLeft: CGPoint(x: 0.1, y: 0.6), topRight: CGPoint(x: 0.5, y: 0.6),
                                          bottomLeft: CGPoint(x: 0.1, y: 0.55), confidence: 0.9, imageSize: size)
        XCTAssertEqual(flat.text, "DOVE")
        XCTAssertEqual(flat.height, 100)
        XCTAssertEqual(flat.top, 800)
        XCTAssertEqual(flat.left, 100)
        XCTAssertEqual(flat.angle?.floatValue ?? -1, 0, accuracy: 0.5)
        XCTAssertEqual(flat.confidence?.floatValue ?? 0, 0.9, accuracy: 0.001)

        let down = PackageTextVision.line(text: "JABON", topLeft: CGPoint(x: 0.5, y: 0.8), topRight: CGPoint(x: 0.5, y: 0.4),
                                          bottomLeft: CGPoint(x: 0.45, y: 0.8), confidence: nil, imageSize: size)
        XCTAssertEqual(down.angle?.floatValue ?? -1, 90, accuracy: 0.5)
    }

    /// The core's plural, through the new Swift helper.
    func testThePluralWordingComesFromTheCore() {
        XCTAssertEqual(CoreWording.quantity(PackageTextKeys.shared.found, count: 3, language: .english),
                       "Found 3 lines of text. Check the ones that make up the name.")
    }

    /// The list and «no text» outcomes take VoiceOver focus, so a checkbox never does; the
    /// search, the permission ask and the camera error do not move it.
    func testTheOutcomeTakesFocus() {
        XCTAssertTrue(PackageTextChoice.outcomeTakesFocus(.list))
        XCTAssertTrue(PackageTextChoice.outcomeTakesFocus(.empty))
        XCTAssertFalse(PackageTextChoice.outcomeTakesFocus(.searching))
        XCTAssertFalse(PackageTextChoice.outcomeTakesFocus(.asking))
        XCTAssertFalse(PackageTextChoice.outcomeTakesFocus(.failed))
    }

    /// The reading waits for the guidance: it starts once VoiceOver said it, or once the
    /// reposts gave up, so the camera never stays idle.
    func testTheGuidanceEndsWhenSaidOrGivenUp() {
        XCTAssertTrue(AnnouncementRetry.ends(said: true, attempt: 1))
        XCTAssertFalse(AnnouncementRetry.ends(said: false, attempt: 1))
        XCTAssertFalse(AnnouncementRetry.ends(said: false, attempt: AnnouncementRetry.maxAttempts - 1))
        XCTAssertTrue(AnnouncementRetry.ends(said: false, attempt: AnnouncementRetry.maxAttempts))
    }

    /// If the guidance's end never arrives, the reading starts anyway, one
    /// second after the reposts would have given up.
    func testTheReadingStartsAfterTheRepostsAtTheLatest() {
        XCTAssertEqual(PackageTextChoice.readingFallback,
                       Double(AnnouncementRetry.maxAttempts) * AnnouncementRetry.interval + 1, accuracy: 0.001)
    }
}

/// The torch carried into «Texto del producto».
final class PackageTextTorchTests: XCTestCase {
    func testTheTorchStartsAsItWasWhileScanning() {
        XCTAssertTrue(PackageTextChoice.torchStartsLit(wasLitWhileScanning: true, hasTorch: true))
        XCTAssertFalse(PackageTextChoice.torchStartsLit(wasLitWhileScanning: false, hasTorch: true))
        XCTAssertFalse(PackageTextChoice.torchStartsLit(wasLitWhileScanning: true, hasTorch: false))
    }

    func testTheSwitchShowsWhileTheCameraLooksForTextOnACameraWithATorch() {
        XCTAssertTrue(PackageTextChoice.showsTorchSwitch(.searching, hasTorch: true))
        XCTAssertFalse(PackageTextChoice.showsTorchSwitch(.searching, hasTorch: false))
        for phase in [PackageTextReader.Phase.asking, .list, .empty, .failed] {
            XCTAssertFalse(PackageTextChoice.showsTorchSwitch(phase, hasTorch: true))
        }
    }

    // The camera remembers the torch as it was when it stopped, which a result does at once.
    @MainActor
    /// The scanner starts with no torch remembered; TorchMemory keeps what a run stopped with.
    func testTheTorchMemoryRemembersTheTorchARunStoppedWith() {
        XCTAssertFalse(CameraScanner().torchLitAtStop)
        var memory = TorchMemory()
        memory.started()
        memory.stopped(torchOn: true)
        XCTAssertTrue(memory.litAtStop)
    }

    /// A second stop, with the camera already off, keeps what the last run ended with.
    func testASecondStopKeepsTheTorchOfTheLastRun() {
        var memory = TorchMemory()
        memory.started()
        memory.stopped(torchOn: true)
        memory.stopped(torchOn: false)
        XCTAssertTrue(memory.litAtStop)
    }

    func testANewRunWithoutTheTorchForgetsIt() {
        var memory = TorchMemory()
        memory.started()
        memory.stopped(torchOn: true)
        memory.started()
        memory.stopped(torchOn: false)
        XCTAssertFalse(memory.litAtStop)
    }
}

/// When the upright reading is poor, the picture is also
/// read turned, as Android's PackageTextRecognizer.readOriented with RotationAttemptPolicy.
final class PackageTextTurnTests: XCTestCase {
    private func line(_ text: String) -> RecognizedLine {
        RecognizedLine(text: text, height: 40, top: 100, left: 20, confidence: KotlinFloat(float: 0.9),
                       angle: KotlinFloat(float: 0))
    }

    private let allTurns: [TextOrientation] = [.quarterTurnRight, .upsideDown, .quarterTurnLeft]

    // -- when to try rotations, Android's RotationAttemptPolicy tests -----------------------

    func testTheFirstPoorFrameTriesEveryRotation() {
        var attempts = RotationAttempts(interval: 1.5)
        XCTAssertEqual(attempts.rotationsToTry(now: 10), allTurns)
    }

    func testAFullCycleIsNotRepeatedWithinTheInterval() {
        var attempts = RotationAttempts(interval: 1.5)
        _ = attempts.rotationsToTry(now: 10)
        attempts.record(.upright)
        XCTAssertEqual(attempts.rotationsToTry(now: 11.499), [])
        XCTAssertEqual(attempts.rotationsToTry(now: 11.5).count, 3)
    }

    func testAfterARotationWonOnlyThatRotationIsTriedOnTheNextFrames() {
        var attempts = RotationAttempts(interval: 1.5)
        _ = attempts.rotationsToTry(now: 10)
        attempts.record(.upsideDown)
        XCTAssertEqual(attempts.rotationsToTry(now: 10.2), [.upsideDown])
        XCTAssertEqual(attempts.rotationsToTry(now: 10.4), [.upsideDown])
    }

    func testWhenTheRememberedRotationStopsWinningTheSingleAttemptsEnd() {
        var attempts = RotationAttempts(interval: 1.5)
        _ = attempts.rotationsToTry(now: 10)
        attempts.record(.upsideDown)
        attempts.record(.upright)
        XCTAssertEqual(attempts.rotationsToTry(now: 10.2), [])
    }

    func testResetForgetsTheRememberedRotationAndTheInterval() {
        var attempts = RotationAttempts(interval: 1.5)
        _ = attempts.rotationsToTry(now: 10)
        attempts.record(.upsideDown)
        attempts.reset()
        XCTAssertEqual(attempts.rotationsToTry(now: 10.1).count, 3)
    }

    // -- which reading is shown ------------------------------------------------------------

    func testAGoodUprightReadingIsKeptWithoutTurning() {
        var turnsRead: [TextOrientation] = []
        let upright = [line("Jabón de tocador cremoso")]
        let reading = PackageTextVision.reading(upright: upright, turnsToTry: { self.allTurns }) { turn in
            turnsRead.append(turn)
            return []
        }
        XCTAssertEqual(turnsRead, [])
        XCTAssertEqual(reading.lines, upright)
        XCTAssertEqual(reading.orientation, .upright)
    }

    func testAPoorUprightReadingTakesTheTurnThatClearlyReads() {
        var turnsRead: [TextOrientation] = []
        let turned = [line("Jabón de tocador")]
        let reading = PackageTextVision.reading(upright: [line("lI t- Il1")], turnsToTry: { self.allTurns }) { turn in
            turnsRead.append(turn)
            return turn == .upsideDown ? turned : [self.line("Il")]
        }
        XCTAssertEqual(turnsRead, allTurns)
        XCTAssertEqual(reading.lines, turned)
        XCTAssertEqual(reading.orientation, .upsideDown)
    }

    func testAPoorUprightReadingWithNoTurnAllowedIsKept() {
        var turnsRead: [TextOrientation] = []
        let upright = [line("lI t- Il1")]
        let reading = PackageTextVision.reading(upright: upright, turnsToTry: { [.upright] }) { turn in
            turnsRead.append(turn)
            return []
        }
        XCTAssertEqual(turnsRead, [])
        XCTAssertEqual(reading.lines, upright)
        XCTAssertEqual(reading.orientation, .upright)
    }

    // -- how Vision is asked to read a turned frame ----------------------------------------

    /// The phone is held upright, so the sensor's landscape frame reads `.right`; each turn adds
    /// its clockwise quarter turns to it, and the picture's size follows.
    func testEachTurnReadsTheFrameTurnedFurtherClockwise() {
        XCTAssertEqual(PackageTextVision.visionOrientation(.upright), .right)
        XCTAssertEqual(PackageTextVision.visionOrientation(.quarterTurnRight), .down)
        XCTAssertEqual(PackageTextVision.visionOrientation(.upsideDown), .left)
        XCTAssertEqual(PackageTextVision.visionOrientation(.quarterTurnLeft), .up)

        // A chosen image is already upright, so a turn is the whole rotation.
        XCTAssertEqual(PackageTextVision.visionOrientation(.upright, sensorDegrees: 0), .up)
        XCTAssertEqual(PackageTextVision.visionOrientation(.quarterTurnRight, sensorDegrees: 0), .right)
        XCTAssertEqual(PackageTextVision.visionOrientation(.upsideDown, sensorDegrees: 0), .down)
        XCTAssertEqual(PackageTextVision.visionOrientation(.quarterTurnLeft, sensorDegrees: 0), .left)

        let buffer = CGSize(width: 1920, height: 1080)
        XCTAssertEqual(PackageTextVision.imageSize(buffer: buffer, orientation: .right), CGSize(width: 1080, height: 1920))
        XCTAssertEqual(PackageTextVision.imageSize(buffer: buffer, orientation: .left), CGSize(width: 1080, height: 1920))
        XCTAssertEqual(PackageTextVision.imageSize(buffer: buffer, orientation: .down), buffer)
        XCTAssertEqual(PackageTextVision.imageSize(buffer: buffer, orientation: .up), buffer)
    }
}

/// The text of the image the code came from, as Android's PackageTextActivity.intentForImage.
extension PackageTextTests {
    /// The scanner keeps the image of the result on screen, and drops it with that result: a
    /// document, a camera scan or an image that did not open leaves none, so the camera is used.
    @MainActor
    func testTheImageOfTheResultIsKeptUntilTheNextRead() {
        let scanner = CameraScanner()
        let image = Data([1, 2, 3])
        let code = GatheredCode(format: BarcodeFormat.ean13.ordinal, value: "7790001001054")
        scanner.showImageReading()
        scanner.showImageOutcome(.one(code), image: image)
        XCTAssertEqual(scanner.resultImage, image)
        scanner.showDocumentReading()
        XCTAssertNil(scanner.resultImage)
        scanner.showImageOutcome(.openFailed, image: image)
        XCTAssertNil(scanner.resultImage)
        scanner.showImageOutcome(.one(code), image: image)
        scanner.clearImageResult()
        XCTAssertNil(scanner.resultImage)
    }

    /// A camera that fails while it looks for text says so, instead of waiting without a word.
    @MainActor
    func testACameraThatFailsWhileReadingIsSaid() {
        let reader = PackageTextReader()
        reader.cameraFailed()
        XCTAssertEqual(reader.phase, .failed)
        XCTAssertEqual(reader.status, CoreWording.text(PackageTextKeys.shared.cameraError, language: reader.language))
    }

    /// A call or another app that takes the camera is told, and the guidance is back with the camera.
    @MainActor
    func testACameraTakenByACallIsSaidUntilItComesBack() {
        let reader = PackageTextReader()
        reader.cameraInterrupted(true)
        XCTAssertEqual(reader.phase, .searching)
        XCTAssertEqual(reader.status, ScreenText.of("package_text_interrupted"))
        reader.cameraInterrupted(false)
        XCTAssertEqual(reader.phase, .searching)
        XCTAssertEqual(reader.status, CoreWording.text(PackageTextKeys.shared.guidance, language: reader.language))
        reader.stop()
    }

    /// Said only while SenseScan is in front and looks for text, so also on coming back to it during
    /// a call that keeps the camera.
    @MainActor
    func testTheTakenCameraIsSaidOnlyInFrontWhileLookingForText() {
        XCTAssertTrue(PackageTextChoice.saysCameraTaken(.searching, taken: true, inFront: true))
        XCTAssertFalse(PackageTextChoice.saysCameraTaken(.searching, taken: true, inFront: false))
        XCTAssertFalse(PackageTextChoice.saysCameraTaken(.searching, taken: false, inFront: true))
        XCTAssertFalse(PackageTextChoice.saysCameraTaken(.list, taken: true, inFront: true))
    }

    /// Once there is an outcome, the camera's comings and goings change nothing on the screen.
    @MainActor
    func testACameraTakenAfterTheOutcomeChangesNothing() {
        let reader = PackageTextReader()
        reader.cameraFailed()
        let status = reader.status
        reader.cameraInterrupted(true)
        reader.cameraInterrupted(false)
        XCTAssertEqual(reader.phase, .failed)
        XCTAssertEqual(reader.status, status)
    }

    /// Data that is not an image is said as text that could not be read, never as «no text».
    func testAnImageThatDoesNotOpenHasNoReading() async {
        let reading = await PackageTextScanner.read(Data([1, 2, 3]))
        XCTAssertNil(reading)
    }

    /// A picture of a package's front, upright or upside down (review R3-image-text-success-unproved).
    private func package(upsideDown: Bool) throws -> Data {
        let size = CGSize(width: 1200, height: 800)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let picture = UIGraphicsImageRenderer(size: size, format: format).image { context in
            UIColor.white.setFill()
            context.fill(CGRect(origin: .zero, size: size))
            if upsideDown {
                context.cgContext.translateBy(x: size.width, y: size.height)
                context.cgContext.rotate(by: .pi)
            }
            let text = "TOMATE\nTRITURADO" as NSString
            text.draw(in: CGRect(x: 100, y: 150, width: 1000, height: 600),
                      withAttributes: [.font: UIFont.boldSystemFont(ofSize: 150), .foregroundColor: UIColor.black])
        }
        return try XCTUnwrap(picture.pngData())
    }

    func testTheTextOfAnImageIsReadUprightAndTurned() async throws {
        let upright = await PackageTextScanner.read(try package(upsideDown: false))
        XCTAssertEqual(Set(try XCTUnwrap(upright).lines.map { $0.text.uppercased() }), ["TOMATE", "TRITURADO"])
        XCTAssertEqual(upright?.orientation, .upright)

        let turned = await PackageTextScanner.read(try package(upsideDown: true))
        XCTAssertEqual(Set(try XCTUnwrap(turned).lines.map { $0.text.uppercased() }), ["TOMATE", "TRITURADO"])
        XCTAssertEqual(turned?.orientation, .upsideDown)
    }

    /// Closing the screen cancels the reading, which then gives nothing.
    func testACancelledReadingGivesNothing() async throws {
        let image = try package(upsideDown: false)
        let task = Task { () -> Bool in
            withUnsafeCurrentTask { $0?.cancel() }
            return await PackageTextScanner.read(image) == nil
        }
        let gaveNothing = await task.value
        XCTAssertTrue(gaveNothing)
    }
}
