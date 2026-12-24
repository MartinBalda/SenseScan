@_spi(SenseScanApp) import SenseScanKit
import SwiftUI
import SenseScanCore

/// «Acerca de», as Android's AboutActivity: the version, the
/// licence, the third-party components, a privacy summary and a way to write. Nothing here starts
/// by itself: each link opens on a tap, and «Enviar comentarios» only opens a mail draft.
struct AboutScreen: View {
    static let contactEmail = "sensescan.app@gmail.com"
    static let licenseURL = URL(string: "https://www.apache.org/licenses/LICENSE-2.0")!
    static let feedbackURL = URL(string: "mailto:\(contactEmail)?subject=SenseScan")!
    /// The sections under the title, in Android's order; the screen draws them from this list.
    enum Section: CaseIterable {
        case license, thirdParty, privacy, contact

        var headingKey: String {
            switch self {
            case .license: return "about_license_heading"
            case .thirdParty: return "about_third_party_heading"
            case .privacy: return "about_privacy_heading"
            case .contact: return "about_contact_heading"
            }
        }
    }

    /// Every VoiceOver heading on the screen: the title, then each section's.
    static let headingKeys = ["about_heading"] + Section.allCases.map(\.headingKey)

    /// The published policy, in Spanish or English as the app speaks.
    static func privacyPolicyURL(spanish: Bool) -> URL {
        URL(string: "https://martinbalda.github.io/sensescan-privacy/" + (spanish ? "es.html" : ""))!
    }

    /// The third-party components, as Android's; the Public Suffix List is inside the core.
    static let thirdPartyKeys = ["about_third_party_mlkit", "about_third_party_psl", "about_third_party_off",
                                 "about_third_party_note"]

    /// «0.1.0 (1012)»: the version and the TestFlight build, so a tester can say which one they have.
    static func version(short: String?, build: String?) -> String {
        guard let short else { return "" }
        guard let build else { return short }
        return "\(short) (\(build))"
    }

    @Environment(\.openURL) private var openURL
    /// «No se pudo abrir el enlace.» or «No se encontró ninguna app de correo…», shown and said.
    @State private var notice: String?
    @AccessibilityFocusState private var titleFocused: Bool
    /// The page open over the screen, and the link it was opened from, which gets VoiceOver back.
    @State private var webPage: WebPage?
    @State private var openedLink: String?
    @AccessibilityFocusState private var focusedLink: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                ScreenTitle(Text(LocalizedStringKey(AboutScreen.headingKeys[0])))
                    .accessibilityFocused($titleFocused)
                Text("about_version \(AboutScreen.version(short: info("CFBundleShortVersionString"), build: info("CFBundleVersion")))")
                Text("about_description")

                ForEach(Section.allCases, id: \.self) { section in
                    heading(section.headingKey)
                    content(of: section)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .brandToolbar()
        .webPageSheet($webPage, onClose: {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { focusedLink = openedLink }
        })
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { titleFocused = true }
        }
    }

    private func info(_ key: String) -> String? {
        Bundle.main.object(forInfoDictionaryKey: key) as? String
    }

    @ViewBuilder
    private func content(of section: Section) -> some View {
        switch section {
        case .license:
            Text(verbatim: "Copyright 2026 Martín Baldassarre")
            Text("about_license_text")
            link("about_license_button", AboutScreen.licenseURL)
        case .thirdParty:
            ForEach(AboutScreen.thirdPartyKeys, id: \.self) { Text(LocalizedStringKey($0)) }
        case .privacy:
            Text("about_privacy_p1")
            Text("about_privacy_p2")
            link("about_privacy_policy_button",
                 AboutScreen.privacyPolicyURL(spanish: CoreWording.currentLanguage == .spanish))
        case .contact:
            Text("about_contact_text \(AboutScreen.contactEmail)")
            Button("about_feedback_button") {
                open(AboutScreen.feedbackURL,
                     failure: String(format: String(localized: "about_no_mail_app %@"), AboutScreen.contactEmail))
            }
            .buttonStyle(.bordered)
            Text("about_feedback_note").foregroundStyle(.secondary)
            if let notice {
                Text(verbatim: notice)
            }
        }
    }

    private func heading(_ key: String) -> some View {
        Text(LocalizedStringKey(key))
            .font(.title3.weight(.semibold))
            .accessibilityAddTraits(.isHeader)
            .padding(.top, 12)
    }

    /// A link, as Android's asLink and the result's leaflet link: underlined, read as a link.
    /// The page opens inside the app; a link of an installed app opens that app.
    private func link(_ key: String, _ url: URL) -> some View {
        Button {
            notice = nil
            openedLink = key
            WebLinks.open(url, showPage: { webPage = $0 },
                          openOther: { open($0, failure: String(localized: "about_link_failed")) })
        } label: {
            Text(LocalizedStringKey(key)).underline()
        }
        .accessibilityFocused($focusedLink, equals: key)
        .accessibilityRemoveTraits(.isButton)
        .accessibilityAddTraits(.isLink)
    }

    /// Opens on the tap; when iOS has nothing to open it with, the reason is shown and said.
    private func open(_ url: URL, failure: String) {
        notice = nil
        openURL(url) { accepted in
            guard !accepted else { return }
            notice = failure
            UIAccessibility.post(notification: .announcement, argument: failure)
        }
    }
}
