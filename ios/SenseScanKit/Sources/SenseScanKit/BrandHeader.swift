import SwiftUI

// The app icon and the name «SenseScan» at the start of the navigation bar on every screen, as Android's toolbar_brand:
// on the home screen the name is the screen's heading; everywhere else the brand is decorative
// and hidden from VoiceOver, and the screen's own title is the first heading of its content, so
// VoiceOver never hears «SenseScan» again before every title.

/// The icon and the name. The icon is always decorative.
struct BrandMark: View {
    /// True on the home screen only, where «SenseScan» is the screen's heading.
    var nameIsHeading = false
    @ScaledMetric(relativeTo: .headline) private var iconSize: CGFloat = 24

    var body: some View {
        HStack(spacing: 8) {
            // Decorative at the image level: inside a toolbar item VoiceOver ignored
            // .accessibilityHidden on the icon and read «BrandIcon» plus an image description.
            Image(decorative: "BrandIcon", bundle: ScreenText.bundle)
                .resizable()
                .frame(width: iconSize, height: iconSize)
                // About the corner ratio iOS gives app icons on the home screen.
                .clipShape(RoundedRectangle(cornerRadius: iconSize * 0.22, style: .continuous))
                .accessibilityHidden(true)
            Text(ScreenText.of("app_name"))
                .font(.headline)
                .lineLimit(1)
                .fixedSize()
        }
        // One element, the name only: VoiceOver never reaches the icon on its own.
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(ScreenText.of("app_name")))
        .accessibilityAddTraits(nameIsHeading ? .isHeader : [])
        .accessibilityHidden(!nameIsHeading)
    }
}

/// A screen's title as the first heading of its content, where Android shows it.
@_spi(SenseScanApp) public struct ScreenTitle: View {
    let title: Text

    public init(_ title: Text) {
        self.title = title
    }

    public var body: some View {
        title
            .font(.title2.weight(.bold))
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityAddTraits(.isHeader)
    }
}

extension View {
    /// The decorative brand right after the back arrow (or «Cancelar» on a sheet), and no title
    /// in the bar. The back button shows only its arrow, so the brand fits on an iPhone SE; its
    /// label is the system's «Atrás».
    /// At the root of a screen another app opens, the bar has its own button to leave: with the
    /// editor's role iOS was found to add a second one.
    @_spi(SenseScanApp) public func brandToolbar(atRoot: Bool = false) -> some View {
        toolbar {
            BrandToolbarItem()
        }
        .toolbarRole(atRoot ? .automatic : .editor)
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// The brand as the bar's leading item. From iOS 26 the system draws a glass capsule behind
/// toolbar items, which made the brand read as a button and squeezed the icon and the name;
/// the capsule is hidden so the brand reads as a title, as Android's.
@_spi(SenseScanApp) public struct BrandToolbarItem: ToolbarContent {
    let nameIsHeading: Bool

    public init(nameIsHeading: Bool = false) { self.nameIsHeading = nameIsHeading }

    public var body: some ToolbarContent {
        if #available(iOS 26.0, *) {
            ToolbarItem(placement: .navigationBarLeading) {
                BrandMark(nameIsHeading: nameIsHeading)
            }
            .sharedBackgroundVisibility(.hidden)
        } else {
            ToolbarItem(placement: .navigationBarLeading) {
                BrandMark(nameIsHeading: nameIsHeading)
            }
        }
    }
}
