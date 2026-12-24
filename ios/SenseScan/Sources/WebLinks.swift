import SafariServices
import SwiftUI
import UIKit

// Web pages open inside the app, as Android's Custom Tabs: Safari's
// own page view, with a button to close it and come back, so the person never loses their place.

/// A web page to show over the screen.
struct WebPage: Identifiable, Equatable {
    let url: URL
    var id: URL { url }
}

enum WebLinks {
    /// Opens [url]: a web address in the installed app it belongs to, or else as a page inside
    /// SenseScan; anything else goes to iOS.
    @MainActor
    static func open(_ url: URL,
                     openApp: @MainActor (URL, @escaping @MainActor (Bool) -> Void) -> Void = WebLinks.openInstalledApp,
                     appOpened: @escaping @MainActor () -> Void = {},
                     showPage: @escaping @MainActor (WebPage) -> Void,
                     openOther: @MainActor (URL) -> Void) {
        guard let web = webAddress(url) else {
            openOther(url)
            return
        }
        openApp(web) { opened in
            if opened { appOpened() } else { showPage(WebPage(url: web)) }
        }
    }

    /// [url] with its scheme in lower case when it is http or https, else nil:
    /// SFSafariViewController raises an exception for any other scheme.
    static func webAddress(_ url: URL) -> URL? {
        guard let scheme = url.scheme?.lowercased(), scheme == "http" || scheme == "https",
              var parts = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return nil }
        parts.scheme = scheme
        return parts.url
    }

    /// Opens the installed app a universal link names; false when there is none. An extension
    /// cannot open other apps, so the share sheet always shows the page.
    @MainActor
    static func openInstalledApp(_ url: URL, finished: @escaping @MainActor (Bool) -> Void) {
        #if SENSESCAN_EXTENSION
        finished(false)
        #else
        UIApplication.shared.open(url, options: [.universalLinksOnly: true]) { opened in
            Task { @MainActor in finished(opened) }
        }
        #endif
    }
}

/// The result control a page was opened from, which gets VoiceOver back once it closes.
enum LinkOpener: Equatable {
    case openLink, leaflet
}

/// Opening a result's link, from the confirmation until its page closes. VoiceOver goes back to
/// the control only when nothing is opening or shown.
struct LinkVisit {
    enum Check { case done, tryAgain, giveUp }

    private(set) var opener: LinkOpener = .openLink
    /// Which opening this is, so a check left from an earlier one does nothing.
    private(set) var number = 0
    private var opening = false
    private var retried = false
    var page: WebPage?

    var returnsFocus: Bool { !opening && page == nil }

    mutating func confirm(from opener: LinkOpener) { self.opener = opener }

    mutating func begin() {
        number += 1
        opening = true
        retried = false
    }

    /// The page is on the screen, or the link went to another app.
    mutating func end() { opening = false }

    /// Some time after the page was asked for: iOS drops one shown while the alert is still
    /// closing, so it is tried once more, then left to iOS.
    mutating func checkShown(_ asked: Int) -> Check {
        guard opening, asked == number else { return .done }
        page = nil
        guard !retried else { return .giveUp }
        retried = true
        return .tryAgain
    }
}

/// Safari's page view. Its close button, address, share and «open in Safari» are Apple's own.
private struct WebPageView: UIViewControllerRepresentable {
    let page: WebPage
    let close: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(close: close) }

    func makeUIViewController(context: Context) -> SFSafariViewController {
        let controller = SFSafariViewController(url: page.url)
        controller.delegate = context.coordinator
        return controller
    }

    func updateUIViewController(_ controller: SFSafariViewController, context: Context) {}

    final class Coordinator: NSObject, SFSafariViewControllerDelegate {
        private let close: () -> Void

        init(close: @escaping () -> Void) { self.close = close }

        func safariViewControllerDidFinish(_ controller: SFSafariViewController) { close() }
    }
}

extension View {
    /// Shows [page] over the screen; [onShown] runs once it is there and [onClose] once it is gone. A sheet, not a full screen
    /// cover, so the scan screen under it is never taken as left.
    func webPageSheet(_ page: Binding<WebPage?>, onShown: @escaping () -> Void = {},
                      onClose: @escaping () -> Void) -> some View {
        sheet(item: page, onDismiss: onClose) { shown in
            WebPageView(page: shown) { page.wrappedValue = nil }
                .ignoresSafeArea()
                .onAppear(perform: onShown)
        }
    }
}
