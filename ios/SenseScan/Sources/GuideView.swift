@_spi(SenseScanApp) import SenseScanKit
import SwiftUI
import SenseScanCore

/// The guide's topics, in Android's order (HelpContent.kt `GuideTopic`).
enum GuideTopic: CaseIterable, Hashable {
    case camera, multipleCodes, imageOrFile, result, linkWarnings, products, codeTypesAndPayments,
         actions, settings, accessibilityTips

    /// The topic's heading, Android's key.
    var headingKey: String {
        switch self {
        case .camera: return "help_s1_heading"
        case .multipleCodes: return "help_s2_heading"
        case .imageOrFile: return "help_s3_heading"
        case .result: return "help_s4_heading"
        case .linkWarnings: return "help_s4_link_warnings_heading"
        case .products: return "help_s4_products_heading"
        case .codeTypesAndPayments: return "help_s4_code_types_heading"
        case .actions: return "help_s5_heading"
        case .settings: return "help_s6_heading"
        case .accessibilityTips: return "help_s7_heading"
        }
    }

    /// The topic «Siguiente» opens; nil on the last one.
    var next: GuideTopic? {
        let all = GuideTopic.allCases
        let index = all.firstIndex(of: self)!
        return index + 1 < all.count ? all[index + 1] : nil
    }

    var heading: String { AppText.of(headingKey) }
}

/// «Cómo usar SenseScan», Android's HelpActivity: the title, «Primeros pasos» with its line, the
/// «Temas» heading and one button per topic, each opening that topic on its own screen.
struct GuideView: View {
    /// The buttons that open another screen.
    private enum Opener: Hashable {
        case firstSteps, topic(GuideTopic)
    }

    @AccessibilityFocusState private var titleFocused: Bool
    @AccessibilityFocusState private var openerFocused: Opener?
    @State private var returnFocus = ReturnFocus<Opener>()
    @State private var focusedOnce = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                ScreenTitle(Text(AppText.of("help_title")))
                    .accessibilityFocused($titleFocused)

                VStack(alignment: .leading, spacing: 4) {
                    NavigationLink(AppText.of("first_steps_title")) {
                        FirstStepsView().onAppear { returnFocus.onOpened(.firstSteps) }
                    }
                    .buttonStyle(.bordered)
                    .accessibilityFocused($openerFocused, equals: .firstSteps)
                    Text(AppText.of("first_steps_index_line")).foregroundStyle(.secondary)
                }

                Text(AppText.of("help_topics_heading"))
                    .font(.title3.weight(.semibold))
                    .accessibilityAddTraits(.isHeader)
                    .padding(.top, 8)

                VStack(spacing: 0) {
                    ForEach(GuideTopic.allCases, id: \.self) { topic in
                        NavigationLink {
                            GuideTopicView(topic: topic).onAppear { returnFocus.onOpened(.topic(topic)) }
                        } label: {
                            Text(verbatim: topic.heading)
                                .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                                .padding(.horizontal)
                                .contentShape(Rectangle())
                        }
                        .accessibilityFocused($openerFocused, equals: .topic(topic))
                        if topic.next != nil { Divider() }
                    }
                }
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(Color(uiColor: .secondarySystemGroupedBackground)))
            }
            .padding()
        }
        .brandToolbar()
        .onAppear {
            guard !focusedOnce else { return }
            focusedOnce = true
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { titleFocused = true }
        }
        .returnsFocus($returnFocus, to: $openerFocused)
    }
}

/// One topic on its own screen, Android's GuideTopicActivity: the heading, the paragraphs and
/// «Siguiente: <tema>». «Siguiente» replaces this topic with the next one, as Android finishes the
/// screen and opens the next, so going back returns to the index.
struct GuideTopicView: View {
    @State var topic: GuideTopic
    @AccessibilityFocusState private var headingFocused: Bool
    @State private var focusedOnce = false
    /// The practice button, by its place in the topic.
    @AccessibilityFocusState private var practiceFocused: Int?
    @State private var returnFocus = ReturnFocus<Int>()

    var body: some View {
        ScrollViewReader { scroller in
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(verbatim: topic.heading)
                        .font(.title2.weight(.bold))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .accessibilityAddTraits(.isHeader)
                        .accessibilityFocused($headingFocused)
                        .id("top")

                    let language = CoreWording.currentLanguage
                    ForEach(Array(topic.items.enumerated()), id: \.offset) { index, item in
                        if let text = item.text(language) {
                            Text(verbatim: text)
                                .fixedSize(horizontal: false, vertical: true)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        } else {
                            NavigationLink(AppText.of("practice")) {
                                PracticeView().onAppear { returnFocus.onOpened(index) }
                            }
                            .buttonStyle(.bordered)
                            .accessibilityFocused($practiceFocused, equals: index)
                        }
                    }

                    if let next = topic.next {
                        Button(AppText.of("help_next_topic %@", next.heading)) {
                            topic = next
                            scroller.scrollTo("top", anchor: .top)
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { headingFocused = true }
                        }
                        .buttonStyle(.bordered)
                        .padding(.top, 8)
                    }
                }
                .padding()
            }
        }
        .brandToolbar()
        .onAppear {
            // Only on arrival: back from practice, the focus goes to its button.
            guard !focusedOnce else { return }
            focusedOnce = true
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { headingFocused = true }
        }
        .returnsFocus($returnFocus, to: $practiceFocused)
    }
}
