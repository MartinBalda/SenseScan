@_spi(SenseScanApp) import SenseScanKit
import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// SenseScan in the share sheet. The image or file another app
/// shares is read on SenseScan's image screen, shown over that app; Apple lets this screen close,
/// never open the app, so «Aceptar y volver» and «Cerrar» return to the app the person came from.
final class ShareViewController: UIViewController {
    override func viewDidLoad() {
        super.viewDidLoad()
        AppCodeReader.install()
        ScanStorage.current = .app
        HostApp.current.setUpSenseScan()
        let attachments = (extensionContext?.inputItems ?? []).compactMap { $0 as? NSExtensionItem }
            .flatMap { $0.attachments ?? [] }
        let provider = ShareViewController.firstReadable(attachments)
        let screen = ShareScreen(load: { await ShareViewController.load(provider) },
                                 images: SharedInput.imageCount(attachments.map(\.registeredTypeIdentifiers)),
                                 close: { [weak self] in self?.finish() })
        let host = UIHostingController(rootView: screen)
        addChild(host)
        host.view.frame = view.bounds
        host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(host.view)
        host.didMove(toParent: self)
    }

    private func finish() {
        extensionContext?.completeRequest(returningItems: nil)
    }

    /// The first attachment SenseScan can read, with the type to load it as.
    private static func firstReadable(_ attachments: [NSItemProvider]) -> (NSItemProvider, String)? {
        for provider in attachments {
            if let type = SharedInput.typeToLoad(provider.registeredTypeIdentifiers) {
                return (provider, type)
            }
        }
        return nil
    }

    /// The attachment's bytes, copied before iOS removes the file it lent; nil when none loads.
    private static func load(_ found: (NSItemProvider, String)?) async -> (data: Data, type: UTType?, fileName: String?)? {
        guard let found else { return nil }
        let (provider, identifier) = found
        return await withCheckedContinuation { continuation in
            _ = provider.loadFileRepresentation(forTypeIdentifier: identifier) { url, error in
                let size = (try? url?.resourceValues(forKeys: [.fileSizeKey]))?.fileSize ?? 0
                guard let url, SharedInput.fits(byteCount: size), let data = try? Data(contentsOf: url) else {
                    NSLog("SenseScanShare: %@ not loaded, %d bytes, %@", identifier, size,
                          error.map { String(describing: $0) } ?? "no error")
                    continuation.resume(returning: nil)
                    return
                }
                continuation.resume(returning: (data, UTType(identifier), url.lastPathComponent))
            }
        }
    }
}

/// The image screen in the share sheet, with «Cerrar» to go back to the other app. Its settings
/// are the extension's own defaults: the app's choices would need an App Group, left for later.
private struct ShareScreen: View {
    let load: SharedInput.Loader
    /// How many images were shared; only the first is read, and the outcome says so.
    let images: Int
    let close: () -> Void

    var body: some View {
        NavigationStack {
            ScanView(source: .shared, shared: load, sharedImages: images, close: close)
                .closesOnEscape(close)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(ScreenText.of("close"), action: close)
                    }
                }
        }
        .closesOnEscape(close)
    }
}
