import SenseScanCore
import UniformTypeIdentifiers
import XCTest
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner

/// An image or file shared from another app is read as a
/// picked one, in SenseScan's share sheet screen.
final class SharedInputTests: XCTestCase {
    func testTheFirstReadableTypeIsLoadedInTheSharingAppsOrder() {
        XCTAssertEqual(SharedInput.typeToLoad(["public.plain-text", "public.jpeg"]), "public.jpeg")
        XCTAssertEqual(SharedInput.typeToLoad(["com.adobe.pdf", "public.png"]), "com.adobe.pdf")
        XCTAssertEqual(SharedInput.typeToLoad(["public.heic"]), "public.heic")
        let docx = UTType(filenameExtension: "docx")!.identifier
        XCTAssertEqual(SharedInput.typeToLoad(["public.url", docx]), docx)
    }

    /// Only a share of several images, read from its first one, is counted.
    func testSeveralSharedImagesAreCounted() {
        XCTAssertEqual(SharedInput.imageCount([["public.jpeg"], ["public.heic"], ["public.png"]]), 3)
        XCTAssertEqual(SharedInput.imageCount([["public.jpeg"], ["com.adobe.pdf"], ["public.plain-text"]]), 1)
        XCTAssertEqual(SharedInput.imageCount([["com.adobe.pdf"], ["public.jpeg"], ["public.jpeg"]]), 0)
        XCTAssertEqual(SharedInput.imageCount([]), 0)
    }

    func testTheNoteSaysHowManyImagesWereShared() {
        XCTAssertEqual(SharedInput.note(images: 3, language: .spanish),
                       "Se compartieron 3 imágenes; se leyó la primera.")
        XCTAssertNil(SharedInput.note(images: 1, language: .spanish))
        XCTAssertNil(SharedInput.note(images: 0, language: .spanish))
    }

    /// The first outcome starts with the note; the next image does not repeat it, and the result
    /// itself, which «Copiar» and the home screen use, never holds it.
    @MainActor
    func testOnlyTheFirstOutcomeStartsWithTheNote() throws {
        let scanner = CameraScanner()
        let note = try XCTUnwrap(SharedInput.note(images: 2, language: scanner.language))
        let failed = try XCTUnwrap(ImageReads.message(.openFailed, language: scanner.language))
        scanner.showImageReading(sharedImages: 2)
        scanner.showImageOutcome(.openFailed)
        XCTAssertEqual(scanner.lastPhrase, note + " " + failed)
        scanner.showImageReading()
        scanner.showImageOutcome(.openFailed)
        XCTAssertEqual(scanner.lastPhrase, failed)

        scanner.showImageReading(sharedImages: 2)
        scanner.showImageOutcome(.one(GatheredCode(format: BarcodeFormat.qrCode.ordinal, value: "hola")))
        XCTAssertFalse(scanner.result.contains(note))
        XCTAssertEqual(scanner.withSharedNote("x"), note + " x")
    }

    func testNothingIsLoadedWhenNoTypeCanBeRead() {
        XCTAssertNil(SharedInput.typeToLoad(["public.url", "public.plain-text"]))
        XCTAssertNil(SharedInput.typeToLoad([]))
        XCTAssertNil(SharedInput.typeToLoad(["not a type"]))
    }

    func testAPdfAnOfficeFileOrAnImageIsReadByItsType() {
        XCTAssertEqual(PickedKind.of(type: .pdf), .document(.pdf))
        XCTAssertEqual(PickedKind.of(type: UTType(filenameExtension: "xlsx")), .document(.office(.xlsx)))
        XCTAssertEqual(PickedKind.of(type: UTType(filenameExtension: "odp")), .document(.office(.odp)))
        XCTAssertEqual(PickedKind.of(type: .jpeg), .image)
        XCTAssertEqual(PickedKind.of(type: nil), .image)
    }

    // The picker in «Elegir un archivo» keeps choosing by the file's extension, as before.
    func testAPickedFileIsStillReadByItsExtension() {
        XCTAssertEqual(PickedKind.of(URL(fileURLWithPath: "/tmp/a.PDF")), .document(.pdf))
        XCTAssertEqual(PickedKind.of(URL(fileURLWithPath: "/tmp/b.docx")), .document(.office(.docx)))
        XCTAssertEqual(PickedKind.of(URL(fileURLWithPath: "/tmp/c.png")), .image)
        XCTAssertEqual(PickedKind.of(URL(fileURLWithPath: "/tmp/d")), .image)
    }

    func testTheShareScreenIsTheImageScreenThatReadsAtOnce() {
        XCTAssertEqual(ScanSource.shared.titleKey, ScanSource.image.titleKey)
        XCTAssertTrue(ScanSource.shared.readsImages)
        XCTAssertEqual(ImageStage.first(for: .shared), .nothing)
        XCTAssertEqual(ScanSource.shared.againKey(picked: nil), "choose_another_image_or_file")
    }
}

extension SharedInputTests {
    // An OpenDocument file whose type iOS does not know is still read by its name.
    func testASharedFileNameNamingAnOfficeFileOrPdfWins() {
        XCTAssertEqual(PickedKind.of(type: .data, fileName: "Inventario.ods"), .document(.office(.ods)))
        XCTAssertEqual(PickedKind.of(type: .data, fileName: "factura.pdf"), .document(.pdf))
        XCTAssertEqual(PickedKind.of(type: .pdf, fileName: "sin nombre"), .document(.pdf))
        XCTAssertEqual(PickedKind.of(type: .jpeg, fileName: nil), .image)
    }
}

extension SharedInputTests {
    // The OpenDocument types the share sheet offers SenseScan for are loaded even when iOS
    // does not declare them, so the file name can then say what they are.
    func testOpenDocumentTypesAreLoadedEvenWhenIOSDoesNotKnowThem() {
        for identifier in ["org.oasis-open.opendocument.text", "org.oasis-open.opendocument.spreadsheet",
                           "org.oasis-open.opendocument.presentation"] {
            XCTAssertEqual(SharedInput.typeToLoad(["public.url", identifier]), identifier)
        }
    }

    // A share extension has little memory, so a very large file is said as not opened
    // instead of the screen closing on its own.
    func testAFileTooLargeForTheShareScreenIsNotLoaded() {
        XCTAssertTrue(SharedInput.fits(byteCount: 1))
        XCTAssertTrue(SharedInput.fits(byteCount: SharedInput.maxBytes))
        XCTAssertFalse(SharedInput.fits(byteCount: SharedInput.maxBytes + 1))
    }
}
