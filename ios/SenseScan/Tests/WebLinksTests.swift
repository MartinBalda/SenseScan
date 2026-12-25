@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
import XCTest

/// A web page opens inside the app, as Android's Custom Tab.
@MainActor
final class WebLinksTests: XCTestCase {
    /// What one opening did, in order: "app", "page <url>", "other <url>".
    private func opened(_ address: String, inApp: Bool = false) throws -> [String] {
        var done: [String] = []
        WebLinks.open(try XCTUnwrap(URL(string: address)),
                      openApp: { _, finished in done.append("app"); finished(inApp) },
                      appOpened: { done.append("opened") },
                      showPage: { done.append("page \($0.url.absoluteString)") },
                      openOther: { done.append("other \($0.absoluteString)") })
        return done
    }

    func testAWebPageShowsInsideTheApp() throws {
        XCTAssertEqual(try opened("https://example.com/a?b=c#d"), ["app", "page https://example.com/a?b=c#d"])
        XCTAssertEqual(try opened("http://example.com/"), ["app", "page http://example.com/"])
    }

    /// As on Android, a link that belongs to an installed app opens that app and no page.
    func testALinkOfAnInstalledAppOpensThatApp() throws {
        XCTAssertEqual(try opened("https://www.youtube.com/watch?v=1", inApp: true), ["app", "opened"])
    }

    /// QR codes often carry the scheme in capitals; the page screen takes only http and https.
    func testTheSchemeIsReadInAnyCase() throws {
        XCTAssertEqual(try opened("HTTPS://EXAMPLE.COM/A"), ["app", "page https://EXAMPLE.COM/A"])
    }

    /// Mail, phone and other addresses go to iOS, which picks their app.
    func testAnythingElseGoesToIOS() throws {
        XCTAssertEqual(try opened("mailto:a@example.com"), ["other mailto:a@example.com"])
        XCTAssertEqual(try opened("tel:+541112345678"), ["other tel:+541112345678"])
    }

    /// Closing the page returns VoiceOver to the control that opened it, even when both hold the
    /// same address.
    func testThePageReturnsToWhatOpenedIt() {
        var visit = LinkVisit()
        visit.confirm(from: .leaflet)
        XCTAssertEqual(visit.opener, .leaflet)
        visit.confirm(from: .openLink)
        XCTAssertEqual(visit.opener, .openLink)
    }

    /// VoiceOver stays put from the tap until the page has closed, however long iOS takes to
    /// answer.
    func testFocusWaitsWhileThePageOpens() throws {
        let page = WebPage(url: try XCTUnwrap(URL(string: "https://example.com/")))
        var visit = LinkVisit()
        XCTAssertTrue(visit.returnsFocus)
        visit.begin()
        XCTAssertFalse(visit.returnsFocus)
        visit.page = page
        visit.end()
        XCTAssertFalse(visit.returnsFocus)
        visit.page = nil
        XCTAssertTrue(visit.returnsFocus)
    }

    /// A page iOS dropped is shown once more, then handed to iOS.
    func testADroppedPageIsTriedAgainOnce() throws {
        let page = WebPage(url: try XCTUnwrap(URL(string: "https://example.com/")))
        var visit = LinkVisit()
        visit.begin()
        visit.page = page
        XCTAssertEqual(visit.checkShown(visit.number), .tryAgain)
        XCTAssertNil(visit.page)
        XCTAssertFalse(visit.returnsFocus)
        visit.page = page
        XCTAssertEqual(visit.checkShown(visit.number), .giveUp)
        XCTAssertNil(visit.page)

        visit.begin()
        visit.page = page
        visit.end()
        XCTAssertEqual(visit.checkShown(visit.number), .done)
        XCTAssertEqual(visit.page, page)
    }

    /// A check left over from an earlier link never touches the next one.
    func testAnOldCheckLeavesTheNextLinkAlone() throws {
        let page = WebPage(url: try XCTUnwrap(URL(string: "https://example.com/")))
        var visit = LinkVisit()
        visit.begin()
        let first = visit.number
        visit.end()
        visit.begin()
        visit.page = page
        XCTAssertEqual(visit.checkShown(first), .done)
        XCTAssertEqual(visit.page, page)
        XCTAssertEqual(visit.checkShown(visit.number), .tryAgain)
    }
}
