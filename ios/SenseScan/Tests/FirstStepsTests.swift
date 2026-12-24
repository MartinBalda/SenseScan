@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// «Primeros pasos», as Android's FirstStepsActivity and FirstStepsStore.
final class FirstStepsTests: XCTestCase {
    private func freshDefaults() -> UserDefaults {
        let name = "FirstStepsTests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defaults.removePersistentDomain(forName: name)
        return defaults
    }

    func testAFreshInstallClaimsTheFirstLaunchOnce() {
        let store = FirstStepsStore(defaults: freshDefaults())
        XCTAssertTrue(store.claimFirstLaunch())
        XCTAssertFalse(store.claimFirstLaunch())
    }

    func testTheClaimSurvivesANewStoreOnTheSameDefaults() {
        let defaults = freshDefaults()
        XCTAssertTrue(FirstStepsStore(defaults: defaults).claimFirstLaunch())
        XCTAssertFalse(FirstStepsStore(defaults: defaults).claimFirstLaunch())
    }

    func testThereAreSixStepsAndOnlyTheSecondOffersPractice() {
        let steps = FirstSteps.steps
        XCTAssertEqual(steps.count, 6)
        XCTAssertEqual(steps.map(\.practiceButton), [false, true, false, false, false, false])
    }

    // Every label a step quotes is the app's own, in the language the guide is shown in.
    func testTheStepsQuoteTheAppsOwnLabelsInSpanish() {
        let texts = FirstSteps.steps.map { $0.text(.spanish) }
        XCTAssertTrue(texts[0].contains("«Escanear con la cámara»"), texts[0])
        XCTAssertTrue(texts[0].contains(CoreWording.text(GuideKeys.shared.holdStill, language: .spanish)), texts[0])
        XCTAssertTrue(texts[2].contains("«Leer código de una imagen o archivo»"), texts[2])
        XCTAssertTrue(texts[2].contains("«SenseScan»"), texts[2])
        XCTAssertTrue(texts[3].contains("Enlace a example.com, código QR"), texts[3])
        XCTAssertTrue(texts[4].contains("«Abrir enlace»"), texts[4])
        XCTAssertTrue(texts[5].contains("«Configuración»"), texts[5])
        XCTAssertTrue(texts[5].contains("«Cómo usar SenseScan»"), texts[5])
    }

    func testTheHeadingsAreNumbered() {
        XCTAssertEqual(FirstSteps.steps[0].heading(.english), "1. Scan with the camera")
        XCTAssertEqual(FirstSteps.steps[5].heading(.spanish), "6. Configuración y ayuda")
    }
}
