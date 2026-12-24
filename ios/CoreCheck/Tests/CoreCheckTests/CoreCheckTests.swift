import XCTest
import SenseScanCore

/// The iOS app reads its spoken wording from the shared catalog; these checks pin how Swift sees it.
final class CoreCheckTests: XCTestCase {
    private let catalog = SenseScanWording.shared.catalog
    private let noArgs = KotlinArray<AnyObject>(size: 0) { _ in nil }

    func testAGuideCueReadsInBothLanguages() {
        XCTAssertEqual(catalog.text(key: GuideKeys.shared.codeFound, language: .english, args: noArgs), "Code found")
        XCTAssertEqual(catalog.text(key: GuideKeys.shared.codeFound, language: .spanish, args: noArgs), "Código encontrado")
    }

    func testAPluralPicksItsFormAndFormatsTheCount() {
        let three = KotlinArray<AnyObject>(size: 1) { _ in KotlinInt(int: 3) }
        XCTAssertEqual(
            catalog.quantityText(key: DocumentKeys.shared.skippedPages, language: .spanish, count: 3, args: three),
            "No se pudieron leer 3 páginas."
        )
    }

    func testTheCatalogReportsNoProblems() {
        XCTAssertEqual(catalog.problems(), [])
    }
}
