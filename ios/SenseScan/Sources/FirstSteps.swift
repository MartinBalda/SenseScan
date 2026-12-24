import SenseScanCore
import SwiftUI

/// Remembers that «Primeros pasos» opened by itself, as Android's FirstStepsStore, so a fresh
/// install gets it once and never again.
struct FirstStepsStore {
    static let shownKey = "first_steps_shown"
    let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    /// True only the first time: marked as soon as it is claimed, so closing the app never opens
    /// it twice.
    func claimFirstLaunch() -> Bool {
        guard !defaults.bool(forKey: FirstStepsStore.shownKey) else { return false }
        defaults.set(true, forKey: FirstStepsStore.shownKey)
        return true
    }
}

/// The guide's wording, filled in the language it is shown in: every label it quotes is read
/// from the app's own strings and every phrase from the core's catalog, so it never quotes a label
/// the app does not have.
enum GuideText {
    static func bundle(_ language: WordingLanguage) -> Bundle {
        let code = language == .spanish ? "es" : "en"
        let main = Bundle(for: CameraScanner.self)
        return main.path(forResource: code, ofType: "lproj").flatMap(Bundle.init(path:)) ?? main
    }

    /// An app string, as is.
    static func label(_ key: String, _ language: WordingLanguage) -> String {
        bundle(language).localizedString(forKey: key, value: nil, table: nil)
    }

    /// An app string quoted, as the guide quotes a button: «Configuración», "Settings".
    static func quoted(_ text: String, _ language: WordingLanguage) -> String {
        language == .spanish ? "«\(text)»" : "\"\(text)\""
    }

    static func quotedLabel(_ key: String, _ language: WordingLanguage) -> String {
        quoted(label(key, language), language)
    }

    static func quotedPhrase(_ key: PhraseKey, _ language: WordingLanguage) -> String {
        quoted(CoreWording.text(key, language: language), language)
    }

    /// A guide paragraph with its `%n$@` placeholders filled.
    static func paragraph(_ key: String, _ language: WordingLanguage, _ args: [String] = []) -> String {
        let format = label(key, language)
        return args.isEmpty ? format : String(format: format, arguments: args.map { $0 as CVarArg })
    }

    /// The result as it is announced, «Enlace a example.com, código QR».
    static func announced(_ sentence: String, _ language: WordingLanguage) -> String {
        let format = FormatWordingKt.midSentence(name: CoreWording.text(FormatKeys.shared.qrCode, language: language))
        return CoreWording.text(ResultKeys.shared.withFormat, strings: [sentence, format], language: language)
    }

    static func linkExample(_ language: WordingLanguage) -> String {
        announced(CoreWording.text(ResultKeys.shared.linkSecure, "example.com", language: language), language)
    }
}

/// One numbered step: a heading and a paragraph, and after step 2 the practice button.
struct FirstStep {
    let headingKey: String
    let textKey: String
    let args: (WordingLanguage) -> [String]
    let number: Int
    var practiceButton: Bool { number == 2 }

    func heading(_ language: WordingLanguage) -> String {
        "\(number). \(GuideText.label(headingKey, language))"
    }

    func text(_ language: WordingLanguage) -> String {
        GuideText.paragraph(textKey, language, args(language))
    }
}

/// Android's six first steps (HelpContent.kt `firstStepsContent`), for the iPhone.
enum FirstSteps {
    static let steps: [FirstStep] = [
        FirstStep(headingKey: "first_steps_s1_heading", textKey: "first_steps_s1_p1", args: { language in
            [GuideText.quotedLabel("scan_with_camera", language), GuideText.quotedPhrase(GuideKeys.shared.holdStill, language)]
        }, number: 1),
        FirstStep(headingKey: "first_steps_s2_heading", textKey: "first_steps_s2_p1", args: { _ in [] }, number: 2),
        FirstStep(headingKey: "first_steps_s3_heading", textKey: "first_steps_s3_p1", args: { language in
            [GuideText.quotedLabel("read_from_image", language), GuideText.quotedLabel("app_name", language)]
        }, number: 3),
        FirstStep(headingKey: "first_steps_s4_heading", textKey: "first_steps_s4_p1", args: { language in
            [GuideText.quoted(GuideText.linkExample(language), language)]
        }, number: 4),
        FirstStep(headingKey: "first_steps_s5_heading", textKey: "first_steps_s5_p1", args: { language in
            [GuideText.quotedLabel("open_link", language), GuideText.quotedLabel("add_contact", language)]
        }, number: 5),
        FirstStep(headingKey: "first_steps_s6_heading", textKey: "first_steps_s6_p1", args: { language in
            [GuideText.quotedLabel("settings", language), GuideText.quotedLabel("help", language)]
        }, number: 6),
    ]
}

/// «Primeros pasos en SenseScan», Android's FirstStepsActivity. On the first launch it opens by
/// itself, with «Omitir» in the toolbar and «Empezar» at the end, both back to the home screen;
/// from the guide it has neither.
struct FirstStepsView: View {
    var firstLaunch = false
    var close: () -> Void = {}
    @AccessibilityFocusState private var titleFocused: Bool
    @State private var focusedOnce = false

    var body: some View {
        let language = CoreWording.currentLanguage
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                ScreenTitle("first_steps_screen_title")
                    .accessibilityFocused($titleFocused)
                ForEach(FirstSteps.steps, id: \.number) { step in
                    Text(verbatim: step.heading(language))
                        .font(.title3.weight(.semibold))
                        .accessibilityAddTraits(.isHeader)
                        .padding(.top, 8)
                    Text(verbatim: step.text(language))
                        .fixedSize(horizontal: false, vertical: true)
                    if step.practiceButton {
                        NavigationLink("practice") { PracticeView() }
                            .buttonStyle(.bordered)
                    }
                }
                if firstLaunch {
                    Button("first_steps_start", action: close)
                        .buttonStyle(.borderedProminent)
                        .padding(.top, 16)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .brandToolbar()
        .toolbar {
            if firstLaunch {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("first_steps_skip", action: close)
                }
            }
        }
        .onAppear {
            guard !focusedOnce else { return }
            focusedOnce = true
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { titleFocused = true }
        }
    }
}
