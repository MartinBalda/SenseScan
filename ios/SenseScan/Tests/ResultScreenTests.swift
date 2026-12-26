@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanFeedback
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import SenseScanCore
import UIKit
import XCTest

/// The result's buttons and who reads the result.
@MainActor
final class ResultScreenTests: XCTestCase {
    /// button-hierarchy.md: the primary action comes right after the result; with no content
    /// action (iOS has none yet) it is «Escanear de nuevo». As Android's ScanActivity, «Leer
    /// detalles» follows the primary, then «Aceptar y volver».
    func testScanAgainIsThePrimaryActionRightAfterTheResult() {
        let order = ResultButton.order(hasDetails: true)
        XCTAssertEqual(order, [.scanAgain, .readDetails, .useThisCode, .copy])
        XCTAssertEqual(ResultButton.primary(of: order), .scanAgain)
    }

    /// FB2 on Android: «Leer detalles» shows only when the result has details to read.
    func testReadDetailsIsHiddenWithoutDetails() {
        XCTAssertEqual(ResultButton.order(hasDetails: false), [.scanAgain, .useThisCode, .copy])
    }

    /// With VoiceOver on, its focus moves to the result and reads it, so the app does not also
    /// announce it (read twice); without VoiceOver the app's voice says it.
    func testTheAppSpeaksTheResultOnlyWithoutVoiceOver() {
        XCTAssertFalse(CameraScanner.speaksResult(voiceOverRunning: true))
        XCTAssertTrue(CameraScanner.speaksResult(voiceOverRunning: false))
    }

    /// As Android's ScanActivity (H9): VoiceOver focus goes to the screen title the
    /// first time the screen opens and after «Escanear de nuevo», never on a later return.
    func testTitleFocusOnFirstOpenAndOnScanAgainOnly() {
        var plan = ScanFocusPlan()
        XCTAssertEqual(plan.titleRequests, 0)
        plan.onAppear()
        XCTAssertEqual(plan.titleRequests, 1)
        plan.onAppear()
        XCTAssertEqual(plan.titleRequests, 1)
        plan.onScanAgain()
        XCTAssertEqual(plan.titleRequests, 2)
    }

    /// After the low-battery notice VoiceOver landed on the
    /// back button. As Android's resumeAfterLowBatteryDialog, focus goes to the title.
    func testTitleFocusAfterTheLowBatteryNoticeCloses() {
        var plan = ScanFocusPlan()
        plan.onAppear()
        plan.onLowBatteryClosed()
        XCTAssertEqual(plan.titleRequests, 2)
    }

    /// Back from «Ayuda» or «Configuración», VoiceOver
    /// focus returns to the button that opened it, on every scan screen; a first open never asks
    /// for it, and a later return asks only once.
    func testFocusReturnsToTheButtonThatOpenedTheScreen() {
        var plan = ScanFocusPlan()
        plan.onAppear()
        XCTAssertEqual(plan.returnRequests, 0)
        plan.onOpened(.settings)
        plan.onAppear()
        XCTAssertEqual(plan.returnRequests, 1)
        XCTAssertEqual(plan.returnTarget, .settings)
        XCTAssertEqual(plan.titleRequests, 1)
        plan.onOpened(.help)
        plan.onAppear()
        XCTAssertEqual(plan.returnRequests, 2)
        XCTAssertEqual(plan.returnTarget, .help)
        plan.onAppear()
        XCTAssertEqual(plan.returnRequests, 2)
    }

    /// A `.task` restarts on every reappearance; only a request newer than the last one handled
    /// moves focus.
    func testOnlyAnUnhandledReturnMovesFocus() {
        var plan = ScanFocusPlan()
        plan.onAppear()
        XCTAssertFalse(plan.focusesOpener(handled: 0))
        plan.onOpened(.help)
        plan.onAppear()
        XCTAssertTrue(plan.focusesOpener(handled: 0))
        XCTAssertFalse(plan.focusesOpener(handled: 1))
    }

    /// At 0.3 s the return focus was lost on the iPhone; the wait now outlasts the pop
    /// transition and VoiceOver's own move to the heading.
    func testTheReturnFocusWaitsForThePopToEnd() {
        XCTAssertGreaterThanOrEqual(ScanView.returnFocusDelayNanos, 750_000_000)
    }

    /// «Sonidos» showed under the details. As Android's enterResultState, the
    /// switches belong to scanning only: the result hides them and «Escanear de nuevo» brings
    /// them back.
    func testTheScanSwitchesShowOnlyWhileScanning() {
        XCTAssertTrue(ScanView.showsScanSwitches(.scanning))
        XCTAssertFalse(ScanView.showsScanSwitches(.read))
        XCTAssertFalse(ScanView.showsScanSwitches(.denied))
    }

    /// The result reads as one element, «Escaneado: <result>.», with
    /// Android's wording (`OutcomeKeys.decodedValue`) and its closing period (`endSentence`).
    func testTheResultLineSaysScannedAndTheSentenceTogether() {
        XCTAssertEqual(ReadResult.shownText("Número de producto 779 código EAN-13", language: .spanish),
                       "Escaneado: Número de producto 779 código EAN-13.")
        XCTAssertEqual(ReadResult.shownText("Product number 779, EAN-13 code.", language: .english),
                       "Scanned: Product number 779, EAN-13 code.")
    }

    /// With VoiceOver on, its focus reads the whole result line, so «Escaneado» is not also
    /// announced on its own; without VoiceOver the app voice still says it. Other events are
    /// said either way.
    func testScannedIsAnnouncedAloneOnlyWithoutVoiceOver() {
        XCTAssertFalse(GuidanceSpeaker.speaksEvent(.codeDecoded, voiceOverRunning: true))
        XCTAssertTrue(GuidanceSpeaker.speaksEvent(.codeDecoded, voiceOverRunning: false))
        XCTAssertTrue(GuidanceSpeaker.speaksEvent(.codeSighted, voiceOverRunning: true))
    }

    /// The phrase line above the result stays empty once a code is read: the result line already
    /// says «Escaneado», and a stale direction would sit above it.
    func testNoPhraseIsShownAboveTheResult() {
        XCTAssertEqual(CameraScanner.phraseShown(for: .codeDecoded, text: "Escaneado"), "")
        XCTAssertEqual(CameraScanner.phraseShown(for: .codeSighted, text: "Código a la vista"),
                       "Código a la vista")
    }

    /// «Configuración», and the guide from the same toolbar, open without ending the scan,
    /// so the home screen hears no «Escaneo cancelado».
    func testLeavingForSettingsOrTheGuideReportsNoOutcome() {
        XCTAssertFalse(ScanView.reportsOutcome(leavingForPause: true))
        XCTAssertTrue(ScanView.reportsOutcome(leavingForPause: false))
    }

    /// The same capture session, stopped for «Ayuda» or «Configuración» and started on the
    /// return, took 9 s; a pause keeps it running, only leaving the scan screen for good stops it.
    func testAPauseKeepsTheCameraRunning() {
        XCTAssertTrue(ScanView.keepsCameraRunning(leavingForPause: true))
        XCTAssertFalse(ScanView.keepsCameraRunning(leavingForPause: false))
    }

    /// Each return from «Ayuda» or «Configuración» built a new preview and added a second
    /// layer to the running session, which stalled 9 s. One preview per scanner, bound to the
    /// session once, is moved into each new host instead.
    func testTheScannerKeepsOnePreviewBoundToItsSession() {
        let scanner = CameraScanner()
        let preview = scanner.preview
        XCTAssertTrue(preview === scanner.preview)
        XCTAssertTrue(preview.previewLayer.session === scanner.session)
        let first = CameraPreview.host(preview)
        let second = CameraPreview.host(preview)
        XCTAssertTrue(preview.superview === second)
        XCTAssertTrue(first.subviews.isEmpty)
        XCTAssertTrue(preview.previewLayer.session === scanner.session)
    }

    /// SwiftUI may show an older host again without updating it; the host takes the
    /// preview back as it enters a window, so the camera image is never left in a hidden host.
    func testAHostShownAgainTakesThePreviewBack() {
        let scanner = CameraScanner()
        let preview = scanner.preview
        let first = CameraPreview.host(preview)
        _ = CameraPreview.host(preview)
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 100, height: 100))
        window.addSubview(first)
        XCTAssertTrue(preview.superview === first)
        XCTAssertTrue(preview.previewLayer.session === scanner.session)
    }

    /// The camera records no sound, so it must not reconfigure the app's audio session.
    func testTheCameraLeavesTheAppAudioSessionAlone() {
        XCTAssertFalse(CodeScanner.configuresAppAudioSession)
    }

    /// Back from «Configuración» or the guide the scan starts again, with any new choices, unless a
    /// result is on screen: that stays until «Escanear de nuevo», as Android's onResume keeps it.
    func testBackFromAPauseTheScanRestartsUnlessAResultIsShown() {
        XCTAssertTrue(ScanView.startsScan(returningFromPause: false, availability: .unknown))
        XCTAssertTrue(ScanView.startsScan(returningFromPause: true, availability: .unknown))
        XCTAssertFalse(ScanView.startsScan(returningFromPause: true, availability: .read))
    }

    /// An image has no camera: it never starts, on arrival or back from «Configuración»; the camera screen keeps its rule.
    func testAnImageNeverStartsTheCamera() {
        XCTAssertFalse(ScanView.startsCamera(source: .image, returningFromPause: false, availability: .unknown))
        XCTAssertFalse(ScanView.startsCamera(source: .image, returningFromPause: true, availability: .unknown))
        XCTAssertTrue(ScanView.startsCamera(source: .camera, returningFromPause: false, availability: .unknown))
        XCTAssertFalse(ScanView.startsCamera(source: .camera, returningFromPause: true, availability: .read))
    }

    /// From an image's result the person chooses another image or file, as Android's
    /// «Elegir otra imagen o archivo»; the camera's result keeps «Escanear de nuevo».
    func testTheStartOverButtonFollowsTheSource() {
        XCTAssertEqual(ScanSource.camera.againKey(picked: nil), "scan_again")
        XCTAssertEqual(ScanSource.image.againKey(picked: nil), "choose_another_image_or_file")
    }

    /// «Elegir un archivo» reads a PDF as a document and any other file as an image.
    func testAPickedFileIsReadAsAPdfByItsType() {
        XCTAssertTrue(ScanView.isPdf(URL(fileURLWithPath: "/tmp/Factura.PDF")))
        XCTAssertFalse(ScanView.isPdf(URL(fileURLWithPath: "/tmp/foto.png")))
    }

    /// Scanning again remembers whether it was an image or a file. As Android's ImageScanActivity, the button names the picker last used and reopens it.
    func testTheStartOverButtonRemembersThePicker() {
        XCTAssertEqual(ScanSource.image.againKey(picked: .gallery), "choose_another_image")
        XCTAssertEqual(ScanSource.image.againKey(picked: .file), "choose_another_file")
        XCTAssertEqual(ScanSource.camera.againKey(picked: .gallery), "scan_again")
    }

    /// «Leer código del portapapeles» reads like a picked image: no camera, and its start-over
    /// button goes back to the two choices.
    func testTheClipboardReadsLikeAnImage() {
        XCTAssertFalse(ScanView.startsCamera(source: .clipboard, returningFromPause: false, availability: .unknown))
        XCTAssertEqual(ScanSource.clipboard.againKey(picked: nil), "choose_another_image_or_file")
        XCTAssertEqual(ScanSource.clipboard.againKey(picked: .file), "choose_another_file")
    }

    /// The image screen opens on the two choices; the clipboard screen on nothing, as it reads
    /// at once. Without a code the start-over button and «Pegar del portapapeles» show; a code
    /// shows its result instead.
    func testWhatShowsUnderTheSentenceWithoutAResult() {
        XCTAssertEqual(ImageStage.first(for: .image), .choosing)
        XCTAssertEqual(ImageStage.first(for: .clipboard), .nothing)
        XCTAssertEqual(ImageStage.afterRead(resultShown: false), .withoutCode)
        XCTAssertEqual(ImageStage.afterRead(resultShown: true), .choosing)
    }

    /// With no image copied, the clipboard screen offers nothing else, as Android's clipboard
    /// mode; the image screen keeps the start-over button and «Pegar del portapapeles».
    func testNoImageCopied() {
        XCTAssertEqual(ImageStage.withoutClipboardImage(source: .clipboard), .nothing)
        XCTAssertEqual(ImageStage.withoutClipboardImage(source: .image), .withoutCode)
    }

    /// An image's result ends with «Pegar del portapapeles», as Android's
    /// placeSingleResultActions; the camera's result has no paste.
    func testPasteEndsTheResultOfAnImageOnly() {
        let order = ResultButton.order(hasDetails: true)
        XCTAssertEqual(ScanView.resultButtons(order, source: .image), order + [.paste])
        XCTAssertEqual(ScanView.resultButtons(order, source: .clipboard), order + [.paste])
        XCTAssertEqual(ScanView.resultButtons(order, source: .camera), order)
        XCTAssertEqual(ResultButton.paste.titleKey(detailsSpeaking: false), "paste_from_clipboard")
    }

    /// The copied image's own bytes are read; text alone, or nothing, is no image.
    func testTheCopiedImageIsRead() throws {
        let board = try XCTUnwrap(UIPasteboard(name: UIPasteboard.Name("sensescan-test-\(UUID().uuidString)"), create: true))
        defer { UIPasteboard.remove(withName: board.name) }
        XCTAssertNil(ScanView.clipboardImageData(board))
        board.string = "hola"
        XCTAssertNil(ScanView.clipboardImageData(board))
        let png = UIGraphicsImageRenderer(size: CGSize(width: 4, height: 4)).pngData { context in
            UIColor.black.setFill()
            context.fill(CGRect(x: 0, y: 0, width: 4, height: 4))
        }
        board.setData(png, forPasteboardType: "public.png")
        XCTAssertEqual(ScanView.clipboardImageData(board), png)
    }
}
