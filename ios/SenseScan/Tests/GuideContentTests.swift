@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import SenseScanCore
import XCTest

/// The guide's paragraphs for the iPhone: every topic filled in both
/// languages, quoting the app's own labels, and never describing Android.
final class GuideContentTests: XCTestCase {
    private let languages: [WordingLanguage] = [.spanish, .english]

    private func texts(_ topic: GuideTopic, _ language: WordingLanguage) -> [String] {
        topic.items.compactMap { $0.text(language) }
    }

    func testEveryParagraphIsFilledInBothLanguages() {
        for language in languages {
            for topic in GuideTopic.allCases {
                let paragraphs = texts(topic, language)
                XCTAssertFalse(paragraphs.isEmpty, "\(topic)")
                for text in paragraphs {
                    XCTAssertFalse(text.hasPrefix("help_"), "raw key: \(text)")
                    XCTAssertFalse(text.contains("%"), "unfilled: \(text)")
                    XCTAssertFalse(text.contains("«»") || text.contains("\"\""), "empty quote: \(text)")
                }
            }
        }
    }

    /// The core phrases the guide quotes as the app says them; two of them say «teléfono».
    private func quotedCorePhrases(_ language: WordingLanguage) -> [String] {
        [NoticeKeys.shared.firstTime, NoticeKeys.shared.zoomIn].map { CoreWording.text($0, language: language) }
    }

    /// Every filled paragraph and every topic heading, without those quoted core phrases.
    private func guideWording(_ language: WordingLanguage) -> [String] {
        let quoted = quotedCorePhrases(language)
        let paragraphs = GuideTopic.allCases.flatMap { texts($0, language) }.map { text in
            quoted.reduce(text) { $0.replacingOccurrences(of: $1, with: "") }
        }
        return paragraphs + GuideTopic.allCases.map { GuideText.label($0.headingKey, language) }
    }

    func testTheGuideNeverDescribesAndroid() {
        for language in languages {
            for text in guideWording(language) {
                XCTAssertFalse(text.contains("TalkBack"), text)
                XCTAssertFalse(text.contains("Android"), text)
            }
        }
        for text in guideWording(.spanish) {
            XCTAssertFalse(text.replacingOccurrences(of: "número de teléfono", with: "").contains("teléfono"), text)
        }
    }

    /// The phrases the wording check leaves out are really quoted by the guide and really say
    /// «teléfono»; otherwise leaving them out would hide nothing, or hide the wrong text.
    func testTheExcludedCorePhrasesAreQuotedAndSayTelefono() {
        let paragraphs = GuideTopic.allCases.flatMap { texts($0, .spanish) }
        for phrase in quotedCorePhrases(.spanish) {
            XCTAssertTrue(phrase.contains("teléfono"), phrase)
            XCTAssertTrue(paragraphs.contains { $0.contains("«\(phrase)»") }, phrase)
        }
    }

    func testTheCameraTopicQuotesTheAppsOwnWordsAndEndsWithPractice() {
        let camera = texts(.camera, .spanish)
        XCTAssertTrue(camera[0].contains("«Escanear con la cámara»"), camera[0])
        let holdStill = CoreWording.text(GuideKeys.shared.holdStill, language: .spanish)
        XCTAssertTrue(camera.contains { $0.contains("«\(holdStill)»") })
        guard case .practiceButton = GuideTopic.camera.items.last! else { return XCTFail("no practice button") }
    }

    /// Android's help_s4_p9: the home screen's «Aviso» line per warning is explained.
    func testTheResultTopicNamesTheWarningLines() {
        XCTAssertTrue(texts(.result, .spanish).contains { $0.contains("con una línea «Aviso» por cada aviso") })
        XCTAssertTrue(texts(.result, .english).contains { $0.contains("one \"Warning\" line for each warning") })
    }

    /// The package's text is read from the chosen image, as on Android.
    func testTheProductsTopicSaysTheTextIsReadFromTheChosenImage() {
        XCTAssertTrue(texts(.products, .spanish).contains { $0.contains("desde la misma imagen si elegiste una") })
        XCTAssertTrue(texts(.products, .english).contains { $0.contains("from the same picture when you chose one") })
    }

    /// «Conectarse» is explained, with iOS asking first.
    func testTheActionsTopicExplainsConnecting() {
        XCTAssertTrue(texts(.actions, .spanish).contains { $0.contains("«Conectarse»") && $0.contains("nunca se une a una red por su cuenta") })
        XCTAssertTrue(texts(.actions, .english).contains { $0.contains("\"Connect\"") && $0.contains("never joins a network by itself") })
    }

    // The share sheet shows the extension as «SenseScan», and the tips name VoiceOver.
    func testTheIPhoneWordingIsUsed() {
        XCTAssertTrue(texts(.imageOrFile, .spanish).contains { $0.contains("Compartir") && $0.contains("«SenseScan»") })
        XCTAssertTrue(texts(.accessibilityTips, .spanish)[0].hasPrefix("VoiceOver:"))
        XCTAssertTrue(texts(.result, .spanish)[0].contains("Enlace a example.com, código QR"))
    }
}
