import AVFoundation
import Contacts
import EventKit
import PhotosUI
import SenseScanCore
import SenseScanScanner
import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// «Scan with the camera»: the live preview with the phrase the
/// guidance last spoke shown below it, so every spoken hint is also visible text.
/// Where the code comes from. An image has no camera: its screen offers the two pickers, and
/// «Elegir otra imagen» or «Elegir otro archivo» takes the place of «Escanear de nuevo».
@_spi(SenseScanApp) public enum ScanSource {
    /// `clipboard` is the home's «Leer código del portapapeles»: an image read at once from
    /// the clipboard, then the same screen as a picked image.
    /// `shared` is SenseScan's share sheet screen: an image or file another app shared,
    /// read at once, then the same screen as a picked one.
    case camera, image, clipboard, shared

    /// The screen's title, its first heading.
    var titleKey: String {
        switch self {
        case .camera: return "scan_with_camera"
        case .image, .shared: return "read_from_image"
        case .clipboard: return "read_from_clipboard"
        }
    }

    /// Whether the screen checks the volume as it appears. The camera checks
    /// once its audio runs, and the share screen once its item is being read.
    var checksVolumeOnArrival: Bool { self == .image || self == .clipboard }

    /// Whether the code comes from an image rather than the live camera.
    var readsImages: Bool { self != .camera }

    /// The Localizable.strings key of the button that starts over from a result: for an image it
    /// names the picker last used, which it reopens, as Android's ImageScanActivity.
    func againKey(picked: ImagePicker?) -> String {
        guard readsImages else { return "scan_again" }
        switch picked {
        case .gallery: return "choose_another_image"
        case .file: return "choose_another_file"
        case nil: return "choose_another_image_or_file"
        }
    }
}

/// The picker an image came from: the photo library or Files.
enum ImagePicker {
    case gallery, file
}

/// What an image screen shows under its sentence while no result is shown, as Android's
/// ImageScanActivity outcomes: the two pickers, the start-over button with «Pegar del
/// portapapeles», or nothing (the clipboard screen, which reads at once or had no image).
enum ImageStage: Equatable {
    case choosing, withoutCode, nothing

    /// The image screen opens on its two choices; the clipboard and share screens read straight away.
    static func first(for source: ScanSource) -> ImageStage {
        source == .clipboard || source == .shared ? .nothing : .choosing
    }

    /// After a read: with no code, or an image or PDF that did not open, the way to start over.
    /// With a result the stage is not shown; the two choices are what «Elegir otra…» goes back to.
    static func afterRead(resultShown: Bool) -> ImageStage {
        resultShown ? .choosing : .withoutCode
    }

    /// «No hay ninguna imagen en el portapapeles.»: nothing more in clipboard mode, as Android,
    /// where the back button is the way out; on the image screen the start-over and paste buttons.
    static func withoutClipboardImage(source: ScanSource) -> ImageStage {
        source == .clipboard ? .nothing : .withoutCode
    }
}

@_spi(SenseScanApp) public struct ScanView: View {
    var source: ScanSource
    /// Told how the screen ended when it closes, by «Aceptar y volver» or by going back.
    var onFinish: (ScanOutcome) -> Void

    /// The item another app shared, read as the screen opens.
    var shared: SharedInput.Loader?
    /// How many images that app shared; the first outcome says it when there are several.
    var sharedImages: Int
    /// How «Aceptar y volver» closes the share sheet screen, which has no screen to go back to.
    var close: (() -> Void)?

    public init(source: ScanSource = .camera, shared: SharedInput.Loader? = nil, sharedImages: Int = 1,
         close: (() -> Void)? = nil, onFinish: @escaping (ScanOutcome) -> Void = { _ in }) {
        self.source = source
        self.shared = shared
        self.sharedImages = sharedImages
        self.close = close
        self.onFinish = onFinish
        _imageStage = State(initialValue: ImageStage.first(for: source))
    }

    @StateObject private var scanner = CameraScanner()
    @State private var accepted = false
    /// The link «Abrir enlace» asks about; nil when no confirmation is shown.
    @State private var confirmingLink: ScannedContentWebLink?
    /// The page open over the result, and the control it was opened from.
    @State private var linkVisit = LinkVisit()
    @AccessibilityFocusState private var leafletFocused: Bool
    /// The Wi-Fi network and password «Mostrar contraseña» shows; nil when the alert is closed.
    @State private var shownSecret: ResultSecret.Shown?
    /// The contact «Agregar a contactos» offers to iOS's new-contact screen; nil when closed.
    @State private var newContact: CNMutableContact?
    /// The name sheet's starting text; nil when it is closed.
    @State private var nameDraft: String?
    @State private var confirmingNameDelete = false
    /// The button that opened the name sheet, and whether that sheet saved, for the focus return.
    @State private var nameOpener: ResultButton = .saveName
    @State private var nameSaved = false
    /// «Escanear el texto del producto» is open.
    @State private var readingPackageText = false
    /// The event «Agregar al calendario» offers to iOS's new-event screen; nil when closed.
    @State private var newEvent: (event: EKEvent, store: EKEventStore)?
    /// The result button VoiceOver focus returns to after an alert it opened (CVS Alerts.md).
    @AccessibilityFocusState private var focusedButton: ResultButton?
    /// VoiceOver focus on «Conectado a…», which takes the place of the «Conectarse» just used.
    @AccessibilityFocusState private var wifiJoinedFocused: Bool
    @State private var showingSettings = false
    /// The section «Configuración» opens at: none from the toolbar, product lookup from
    /// «Activar en Configuración».
    @State private var settingsStart: SettingsSection?
    /// True while «Configuración» or «Cómo usar SenseScan» covers this screen: leaving for
    /// either pauses the scan instead of ending it, and coming back starts it again, with the new
    /// choices after «Configuración».
    @State private var paused = false
    /// «Cómo usar SenseScan» over this screen; a pause, like «Configuración».
    @State private var showingGuide = false
    /// VoiceOver focus on the result, moved there once a code is read, as Android's
    /// `focusDecodedValue` does; otherwise VoiceOver falls back to the top of the screen.
    @AccessibilityFocusState private var resultFocused: Bool
    /// VoiceOver focus on the title, as Android's ScanActivity gives it on first open (so
    /// VoiceOver does not start on the preview) and after «Escanear de nuevo» (so the user
    /// hears the search restart instead of staying on a vanished button).
    @AccessibilityFocusState private var titleFocused: Bool
    @State private var focusPlan = ScanFocusPlan()
    /// The last title request and result already focused. A `.task` restarts when the view
    /// reappears, so without these a return to this screen would move focus again.
    @State private var handledTitleRequest = 0
    @State private var focusedResult = ""
    /// VoiceOver focus on the button that opened «Ayuda» or «Configuración» once the screen it opened closes, with
    /// the last return already handled, for the same reason as `handledTitleRequest`.
    @AccessibilityFocusState private var openerFocused: ScanOpener?
    @State private var handledReturnRequest = 0
    /// «Detalles» expanded or collapsed, the person's last choice (Android's DetailsExpandedStore).
    @State private var detailsExpanded = DetailsExpandedStore().isExpanded
    /// The image pickers: the photo library or Files.
    @State private var pickingPhoto = false
    @State private var pickingFile = false
    @State private var photoItem: PhotosPickerItem?
    /// The picker the last image came from, which the start-over button reopens.
    @State private var picked: ImagePicker?
    /// VoiceOver focus on «No se encontró ningún código…» or «No se pudo abrir la imagen»: the
    /// pickers' buttons come back with it, and without a target VoiceOver went to «Atrás».
    @AccessibilityFocusState private var phraseFocused: Bool
    /// What shows under the sentence while an image screen has no result.
    @State private var imageStage: ImageStage
    /// The clipboard screen reads once, on arrival; not again back from «Configuración».
    @State private var clipboardRead = false
    /// The share screen reads the shared item once, on arrival.
    @State private var sharedRead = false
    /// True while a picked image is read; the choices hide until its outcome is shown.
    @State private var readingImage = false
    /// True while a PDF is read: «Cancelar» shows under its progress.
    @State private var readingDocument = false
    /// The read in progress, cancelled when the screen closes so its outcome is never said after.
    @State private var imageTask: Task<Void, Never>?
    @Environment(\.openURL) private var openURL
    @Environment(\.dismiss) private var dismiss

    public var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            // The title as the first heading of the content, as Android's ScanActivity; the bar
            // holds only the back arrow, the brand and the actions.
            ScreenTitle(Text(ScreenText.of(source.titleKey)))
                .accessibilityFocused($titleFocused)
            // As Android's volumeNoticeLine, first under the title, while the volume is low.
            if let line = scanner.volumeLine {
                Text(verbatim: line)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if scanner.availability == .scanning {
                CameraPreview(preview: scanner.preview)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .accessibilityElement()
                    .accessibilityLabel(Text(ScreenText.of("live_preview")))
            }
            if !scanner.lastPhrase.isEmpty {
                Text(scanner.lastPhrase)
                    .font(.title3)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityFocused($phraseFocused)
            }
            if source.readsImages && scanner.result.isEmpty && !readingImage {
                switch imageStage {
                case .choosing: imageChoices
                case .withoutCode: startOverChoices
                case .nothing: EmptyView()
                }
            }
            if readingDocument {
                Button(ScreenText.of("cancel"), role: .cancel) { cancelDocument() }
                    .buttonStyle(.bordered)
                    .controlSize(.large)
            }
            if !scanner.result.isEmpty {
                // Scrolls, so long details and large text sizes are never cut off.
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        Text(scanner.withSharedNote(scanner.severalChoices.isEmpty
                             ? ReadResult.shownText(scanner.result, content: scanner.resultContent, language: scanner.language)
                             : scanner.result))
                            .font(.title2)
                            .copiedByLongPress(resultSelectable)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .accessibilityFocused($resultFocused)
                        if let joined = scanner.wifiJoined {
                            Text(verbatim: joined)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .accessibilityFocused($wifiJoinedFocused)
                        }
                        if scanner.severalChoices.isEmpty {
                            ForEach(ScanView.resultButtons(resultOrder, source: source), id: \.self) { kind in
                                resultButton(kind)
                            }
                        } else {
                            // One button per code, then «Escanear de nuevo», as Android's list.
                            ForEach(scanner.severalChoices) { choice in
                                Button(choice.description) { scanner.pick(choice) }
                                    .buttonStyle(.bordered)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            resultButton(.scanAgain)
                            resultButton(.paste)
                        }
                        // A link, as Android's link button: it opens the same confirmation as
                        // «Abrir enlace». CVS Links.md: link role, no button role, underlined.
                        if let leaflet = scanner.leaflet {
                            Button { confirm(leaflet, from: .leaflet) } label: {
                                Text(ScreenText.of("leaflet_link")).underline()
                            }
                            .accessibilityFocused($leafletFocused)
                            .accessibilityRemoveTraits(.isButton)
                            .accessibilityAddTraits(.isLink)
                        }
                        if !scanner.details.isEmpty {
                            detailsSection
                        }
                        // Shown, not spoken, as Android's lookup-off hint.
                        if scanner.offersLookupSettings {
                            Text(ScreenText.of("lookup_off_hint"))
                                .frame(maxWidth: .infinity, alignment: .leading)
                            Button(ScreenText.of("lookup_off_settings_button")) {
                                settingsStart = .lookup
                                paused = true
                                focusPlan.onOpened(.lookup)
                                showingSettings = true
                            }
                            .buttonStyle(.bordered)
                            .accessibilityFocused($openerFocused, equals: .lookup)
                        }
                    }
                }
            }
            if !scanner.hint.isEmpty {
                Text(scanner.hint)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if ScanView.showsScanSwitches(scanner.availability) {
                // Android's switches below the content, while scanning only (enterResultState
                // hides both on the result): «Linterna» when the camera has one, then «Sonidos».
                if scanner.hasTorch {
                    Toggle(ScreenText.of("torch_switch"), isOn: Binding(get: { scanner.torchOn },
                                                         set: { scanner.toggleTorch($0) }))
                    if let line = scanner.torchBatteryLine {
                        Text(verbatim: line)
                    }
                }
                Toggle(ScreenText.of("sounds_switch"), isOn: Binding(get: { scanner.soundsOn },
                                                      set: { scanner.setSounds($0) }))
            }
            if scanner.availability == .denied {
                if let url = HostApp.current.settingsURL {
                    Button(ScreenText.of("open_settings")) { openURL(url) }
                        .buttonStyle(.borderedProminent)
                }
            }
            if scanner.availability != .scanning {
                Spacer()
            }
        }
        .padding()
        .brandToolbar()
        .toolbar {
            // Android's camera toolbar ends with Help and Settings. Help opens the app's own,
            // as Android's ACTION_HELP; like «Configuración», it pauses the scan.
            ToolbarItemGroup(placement: .navigationBarTrailing) {
                if HostApp.current.help != nil {
                    Button {
                        paused = true
                        focusPlan.onOpened(.help)
                        showingGuide = true
                    } label: { Label(ScreenText.of("help_button"), systemImage: "questionmark.circle") }
                    .accessibilityFocused($openerFocused, equals: .help)
                }
                Button {
                    settingsStart = nil
                    paused = true
                    focusPlan.onOpened(.settings)
                    showingSettings = true
                } label: { Label(ScreenText.of("settings"), systemImage: "gearshape") }
                .accessibilityFocused($openerFocused, equals: .settings)
            }
        }
        // Android's showOpenLinkDialog: nothing opens without the person confirming. CVS Alerts.md:
        // the native alert takes focus; focus goes back to the button once it closes.
        .alert(Text(confirmingLink.map { ResultLink.message($0, language: scanner.language) } ?? ""),
               isPresented: Binding(get: { confirmingLink != nil },
                                    set: { if !$0 { closeLinkConfirmation() } }),
               presenting: confirmingLink) { link in
            // The link the alert was shown for: dismissing may clear the state before this runs.
            Button(ScreenText.of("open_link_dialog_open")) {
                if let url = URL(string: link.url) { openConfirmed(url) }
            }
            Button(ScreenText.of("cancel"), role: .cancel) {}
        }
        .webPageSheet($linkVisit.page, onShown: { linkVisit.end() }, onClose: focusLinkOpener)
        // Android's showSecretDialog: titled with the network or the service, the secret as it is,
        // its copy button and «Cerrar»; the app voice says nothing. Focus returns to the button.
        .alert(Text(verbatim: shownSecret?.title ?? ""),
               isPresented: Binding(get: { shownSecret != nil }, set: { if !$0 { closeSecret() } }),
               presenting: shownSecret) { shown in
            Button(ScreenText.of(shown.copyKey)) {
                ResultCopy.copy(shown.secret, sensitive: true)
                scanner.announceCopied()
            }
            Button(ScreenText.of("close"), role: .cancel) {}
        } message: { shown in
            Text(verbatim: shown.secret)
        }
        .sheet(isPresented: Binding(get: { newContact != nil }, set: { if !$0 { closeNewContact() } })) {
            if let newContact {
                NewContactSheet(contact: newContact) { closeNewContact() }
            }
        }
        .sheet(isPresented: Binding(get: { newEvent != nil }, set: { if !$0 { closeNewEvent() } })) {
            if let newEvent {
                NewEventSheet(event: newEvent.event, store: newEvent.store) { closeNewEvent() }
            }
        }
        // Android's low-battery dialog: VoiceOver reads the alert by itself, so nothing is
        // spoken on top of it; closing it resumes the search, focuses the title and says the
        // opening hint if it was held.
        .alert(Text(ScreenText.of("low_battery_dialog_title")),
               isPresented: Binding(get: { scanner.lowBatteryMessage != nil },
                                    set: { if !$0 {
                                        scanner.closeLowBatteryDialog()
                                        focusPlan.onLowBatteryClosed()
                                    } })) {
            Button(ScreenText.of("low_battery_dialog_ok"), role: .cancel) {}
        } message: {
            Text(verbatim: scanner.lowBatteryMessage ?? "")
        }
        .sheet(isPresented: Binding(get: { nameDraft != nil }, set: { if !$0 { closeNameSheet() } })) {
            NameSheet(text: nameDraft ?? "", save: { name in
                let refusal = scanner.saveName(name)
                if refusal == nil {
                    nameSaved = true
                    closeNameSheet()
                }
                return refusal
            }, cancel: { closeNameSheet() })
        }
        // «Texto del producto»: a save closes it and focuses the result, which now says the name;
        // closing it otherwise returns focus to «Escanear el texto del producto».
        .sheet(isPresented: $readingPackageText, onDismiss: closeNameSheet) { // focus as for the name sheet
            PackageTextView(context: scanner.result, image: scanner.resultImage, torchLit: scanner.torchLitAtStop, save: { name in
                let refusal = scanner.saveName(name)
                if refusal == nil {
                    nameSaved = true
                    readingPackageText = false
                }
                return refusal
            }, close: { readingPackageText = false })
        }
        // Android's delete confirmation; focus returns as NameFocus.afterDelete says.
        .alert(Text(ScreenText.of("label_delete_title")), isPresented: $confirmingNameDelete) {
            Button(ScreenText.of("label_delete_confirm"), role: .destructive) {
                scanner.deleteName()
                focusAfterNameDelete()
            }
            Button(ScreenText.of("cancel"), role: .cancel) { focusAfterNameDelete() }
        } message: {
            Text(ScreenText.of("label_delete_message"))
        }
        .navigationDestination(isPresented: $showingSettings) {
            SettingsView(startSection: settingsStart)
        }
        .navigationDestination(isPresented: $showingGuide) {
            HostApp.current.help?()
        }
        .photosPicker(isPresented: $pickingPhoto, selection: $photoItem, matching: .images)
        // Not a `.task`, which would move the focus again on the return from «Configuración».
        .onChange(of: scanner.wifiJoined) { joined in
            if joined != nil { focusWifiJoined() }
        }
        .onChange(of: photoItem) { item in
            guard let item else { return }
            photoItem = nil
            picked = .gallery
            readImage { try? await item.loadTransferable(type: Data.self) }
        }
        // Backing out of either picker leaves the two choices on screen.
        // Files does not call back when the person cancels; a failure to hand over the file is
        // said as an image that did not open.
        .fileImporter(isPresented: $pickingFile,
                      allowedContentTypes: [.image, .pdf] + OfficeKind.contentTypes) { result in
            picked = .file
            switch result {
            case .success(let url): readFile(PickedKind.of(url)) { await ScanView.contents(of: url) }
            case .failure: readImage { nil }
            }
        }
        .onAppear {
            let returning = paused
            paused = false
            // «Configuración» may have changed the Guía channels or the torch mode meanwhile.
            scanner.reloadSettings()
            if ScanView.startsCamera(source: source, returningFromPause: returning,
                                     availability: scanner.availability) {
                scanner.start()
            } else if returning {
                // A result kept under «Configuración» is looked up again if lookup was turned on.
                scanner.resumeResultAfterSettings()
            }
            focusPlan.onAppear()
            // The clipboard screen reads the copied image as it first opens.
            if source == .clipboard && !clipboardRead {
                clipboardRead = true
                readFromClipboard()
            }
            // The share screen reads what the other app shared as it first opens.
            if let shared, !sharedRead {
                sharedRead = true
                readShared(shared)
            }
            // After any read starts, since that cuts what is being said; as Android's onResume.
            if source.checksVolumeOnArrival || (returning && source.readsImages) {
                scanner.checkVolumeWithoutCamera()
            }
        }
        .task(id: focusPlan.returnRequests) {
            guard focusPlan.focusesOpener(handled: handledReturnRequest),
                  let target = focusPlan.returnTarget else { return }
            try? await Task.sleep(nanoseconds: ScanView.returnFocusDelayNanos)
            // Handled only once focus moves: a task restarted during the pop retries.
            guard !Task.isCancelled else { return }
            handledReturnRequest = focusPlan.returnRequests
            if ScanView.focusesResultOnReturn(from: target, offersLookupSettings: scanner.offersLookupSettings) {
                resultFocused = true
            } else {
                // Cleared first: the same button twice in a row is a change SwiftUI acts on.
                openerFocused = nil
                openerFocused = target
            }
            Diagnostics.log.notice("return focus \(String(describing: target), privacy: .public)")
        }
        .task(id: focusPlan.titleRequests) {
            guard focusPlan.titleRequests > handledTitleRequest else { return }
            try? await Task.sleep(nanoseconds: ScanView.resultFocusDelayNanos)
            guard !Task.isCancelled else { return }
            handledTitleRequest = focusPlan.titleRequests
            // A code read during the wait takes the focus instead; the title would only cut it.
            guard scanner.result.isEmpty else { return }
            titleFocused = true
        }
        .task(id: scanner.announcedResult) {
            // Tied to the announced result: it is released once the lookup answers or after 2 s, so VoiceOver reads the sentence with the product name when there is one. A new
            // scan cancels the wait. An empty one is a new scan: the next read is focused.
            guard !scanner.announcedResult.isEmpty else {
                focusedResult = ""
                return
            }
            guard scanner.announcedResult != focusedResult else { return }
            try? await Task.sleep(nanoseconds: ScanView.resultFocusDelayNanos)
            guard !Task.isCancelled else { return }
            focusedResult = scanner.announcedResult
            // With the automatic details, VoiceOver says the result and the details first
            // and the focus lands on the result afterwards, unless a new scan came in between.
            if scanner.announcesBeforeFocus {
                let announced = scanner.announcedResult
                scanner.announceResultBeforeFocus {
                    guard scanner.announcedResult == announced else { return }
                    resultFocused = true
                }
                return
            }
            resultFocused = true
            // The details follow, queued behind VoiceOver reading the focused result.
            if UIAccessibility.isVoiceOverRunning { scanner.afterResultFocused() }
        }
        .onDisappear {
            // A return still waiting when the screen is left any other way is dropped.
            handledReturnRequest = focusPlan.returnRequests
            // Read before stop(), which ends the scanning state the outcome is decided from.
            let ended = outcome
            // «Configuración» or the guide over the screen is a pause; a read still in progress shows on return.
            if !paused {
                imageTask?.cancel()
                imageTask = nil
            }
            scanner.stop(keepingCamera: ScanView.keepsCameraRunning(leavingForPause: paused))
            if ScanView.reportsOutcome(leavingForPause: paused) { onFinish(ended) }
        }
    }

    /// Android's details card: the «Detalles» heading toggles the lines under it and says whether
    /// they are expanded; each line is its own VoiceOver stop, read one at a time by swiping.
    @ViewBuilder private var detailsSection: some View {
        Button {
            detailsExpanded.toggle()
            DetailsExpandedStore().isExpanded = detailsExpanded
        } label: {
            HStack {
                Image(systemName: "info.circle")
                Text(ScreenText.of("details_heading"))
                    .font(.headline)
                Spacer()
                Image(systemName: detailsExpanded ? "chevron.up" : "chevron.down")
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(ScreenText.of("details_heading")))
        .accessibilityValue(Text(ScreenText.of(detailsExpanded ? "details_expanded" : "details_collapsed")))
        .accessibilityAddTraits(.isHeader)
        if detailsExpanded {
            ForEach(Array(scanner.details.enumerated()), id: \.offset) { _, line in
                Text(line)
                    .copiedByLongPress(resultSelectable)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }

    private var resultSelectable: Bool {
        ResultSelection.allowed(severalCodes: !scanner.severalChoices.isEmpty, content: scanner.resultContent)
    }

    /// «Elegir de la galería» and «Elegir un archivo», as Android's choices (S11: no paste here).
    @ViewBuilder private var imageChoices: some View {
        Button { pickingPhoto = true } label: {
            Label(ScreenText.of("choose_from_gallery"), systemImage: "photo.on.rectangle")
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.borderedProminent)
        .controlSize(.large)
        Button { pickingFile = true } label: {
            Label(ScreenText.of("choose_a_file"), systemImage: "folder")
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        .controlSize(.large)
    }

    /// Without a code, as Android's addChooseAnotherButtons: «Elegir otra imagen», «Elegir
    /// otro archivo» or «Elegir otra imagen o archivo» as the primary, then «Pegar del portapapeles».
    @ViewBuilder private var startOverChoices: some View {
        Button { perform(.scanAgain) } label: {
            Text(ScreenText.of(source.againKey(picked: picked)))
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.borderedProminent)
        .controlSize(.large)
        Button { perform(.paste) } label: {
            Label(ScreenText.of("paste_from_clipboard"), systemImage: "doc.on.clipboard")
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        .controlSize(.large)
    }

    /// «Pegar del portapapeles» and the clipboard screen, as Android's readFromClipboard: the
    /// copied image is read as a picked one; reading it shows iOS's «Permitir pegar» prompt, and
    /// asking whether there is one does not. With none, the sentence says so.
    private func readFromClipboard() {
        let board = UIPasteboard.general
        guard board.hasImages else {
            let resultShown = !scanner.result.isEmpty
            scanner.showNoClipboardImage()
            if !resultShown {
                imageStage = ImageStage.withoutClipboardImage(source: source)
                Task { await focusPhraseWithoutCode() }
            }
            return
        }
        // The code now comes from the clipboard: «Elegir otra…» names no picker.
        picked = nil
        let data = ScanView.clipboardImageData(board)
        readImage { data }
    }

    /// The first image on the board in its own format, so its orientation and size stay as copied;
    /// nil when it holds none, or iOS's paste prompt was declined.
    static func clipboardImageData(_ board: UIPasteboard) -> Data? {
        for type in board.types where UTType(type)?.conforms(to: .image) == true {
            if let data = board.data(forPasteboardType: type) { return data }
        }
        return nil
    }

    /// Reads a picked file as its kind says: a PDF, the images inside a Word, Excel, PowerPoint or
    /// OpenDocument file, or an image.
    private func readFile(_ kind: PickedKind, sharedImages: Int = 1, load: @escaping () async -> Data?) {
        switch kind {
        case .pdf:
            readDocument(load: load)
        case .office(let office):
            readDocument(place: office.hasSlides ? .slide : .image, load: load) { data, progress in
                await OfficeReader.read(data, kind: office, progress: progress)
            }
        case .image:
            readImage(sharedImages: sharedImages, load)
        }
    }

    /// The shared item, loaded once to learn its type, then read as a picked file. One that
    /// cannot be loaded is said as an image that did not open.
    private func readShared(_ load: @escaping SharedInput.Loader) {
        Task {
            defer { scanner.checkVolumeWithoutCamera() }
            guard let item = await load() else {
                readImage(sharedImages: sharedImages) { nil }
                return
            }
            readFile(PickedKind.of(type: item.type, fileName: item.fileName), sharedImages: sharedImages) { item.data }
        }
    }

    /// Reads the picked image: «Leyendo la imagen…», then its outcome.
    private func readImage(sharedImages: Int = 1, _ load: @escaping () async -> Data?) {
        readingImage = true
        scanner.showImageReading(sharedImages: sharedImages)
        imageTask?.cancel()
        imageTask = Task {
            let data = await load()
            let codes = await StillImageReader.read(data)
            guard !Task.isCancelled else { return }
            scanner.showImageOutcome(ImageReads.outcome(codes), image: data)
            imageStage = ImageStage.afterRead(resultShown: !scanner.result.isEmpty)
            readingImage = false
            await focusPhraseWithoutCode()
        }
    }

    /// Reads a picked PDF or Office document: «Abriendo el documento…», «Leyendo página
    /// N de M» (or diapositiva, or imagen), then its outcome.
    private func readDocument(place: DocumentPlace = .page, load: @escaping () async -> Data?,
                              reader: @escaping (Data, @escaping @Sendable (Int, Int) -> Void) async
                                  -> Result<DocumentScan, DocumentFailure> = { data, progress in
                                      await PdfReader.read(data, progress: progress)
                                  }) {
        readingImage = true
        readingDocument = true
        scanner.showDocumentReading(place: place)
        imageTask?.cancel()
        let scanner = scanner
        imageTask = Task {
            let read: Result<DocumentScan, DocumentFailure>
            if let data = await load() {
                read = await reader(data) { page, total in
                    Task { @MainActor in scanner.showDocumentProgress(page: page, total: total) }
                }
            } else {
                read = .failure(.unreadable)
            }
            guard !Task.isCancelled else { return }
            scanner.showDocumentOutcome(read)
            imageStage = ImageStage.afterRead(resultShown: !scanner.result.isEmpty)
            readingImage = false
            readingDocument = false
            await focusPhraseWithoutCode()
        }
    }

    /// «Cancelar» while a PDF is read: the read stops, «Lectura cancelada.» and the two choices.
    private func cancelDocument() {
        imageTask?.cancel()
        imageTask = nil
        readingImage = false
        readingDocument = false
        imageStage = .choosing
        scanner.showDocumentCancelled()
        Task { await focusPhraseWithoutCode() }
    }

    /// A code is focused by the announced-result task; without one, the sentence saying why is,
    /// or VoiceOver falls back to «Atrás».
    private func focusPhraseWithoutCode() async {
        guard scanner.result.isEmpty, !scanner.lastPhrase.isEmpty else { return }
        try? await Task.sleep(nanoseconds: ScanView.resultFocusDelayNanos)
        guard !Task.isCancelled else { return }
        phraseFocused = true
    }

    /// A file Files lent is read as a PDF when its type says so.
    static func isPdf(_ url: URL) -> Bool {
        UTType(filenameExtension: url.pathExtension)?.conforms(to: .pdf) ?? false
    }

    /// A file Files lent the app, read off the main thread; nil when it cannot be read.
    private static func contents(of url: URL) async -> Data? {
        await Task.detached(priority: .userInitiated) {
            let lent = url.startAccessingSecurityScopedResource()
            defer { if lent { url.stopAccessingSecurityScopedResource() } }
            return try? Data(contentsOf: url)
        }.value
    }

    @ViewBuilder private func resultButton(_ kind: ResultButton) -> some View {
        let title = kind == .scanAgain ? source.againKey(picked: picked)
            : kind.titleKey(detailsSpeaking: scanner.detailsSpeaking)
        let button = Button(ScreenText.of(title)) {
            perform(kind)
        }
        .accessibilityFocused($focusedButton, equals: kind)
        // One source of truth for the primary, the one ResultScreenTests pins.
        if kind == ResultButton.primary(of: resultOrder) {
            button.buttonStyle(.borderedProminent)
        } else {
            button.buttonStyle(.bordered)
        }
    }

    private func perform(_ kind: ResultButton) {
        switch kind {
        case .scanAgain:
            if source.readsImages {
                scanner.clearImageResult()
                // Backing out of the picker reopened below leaves the two choices.
                imageStage = .choosing
                // The same picker again; backing out of it leaves the two choices.
                switch picked {
                case .gallery: pickingPhoto = true
                case .file: pickingFile = true
                case nil: break
                }
            } else {
                scanner.scanAgain()
            }
            focusPlan.onScanAgain()
        case .paste:
            readFromClipboard()
        case .readDetails:
            scanner.readDetails()
        case .useThisCode:
            accepted = true
            if let close { close() } else { dismiss() }
        case .copy:
            // Focus stays on the button; the confirmation is said and shown.
            scanner.copyResult()
        case .openLink:
            if let link = scanner.resultContent.flatMap(ResultLink.of) { confirm(link, from: .openLink) }
        case .connectWifi:
            // iOS asks before joining; its dialog closes over this button.
            if let wifi = HostApp.current.wifi { scanner.joinWifi(wifi) }
        case .showWifiPassword, .showTwoFactorSecret:
            // Read from the code only now; never kept, spoken or logged.
            if let content = scanner.resultContent, let raw = scanner.resultRaw {
                shownSecret = ResultSecret.shown(for: content, raw: raw)
            }
        case .addContact:
            // iOS's own new-contact screen; nothing is saved until the person saves it there.
            if let contact = scanner.resultContent as? ScannedContentContact { newContact = ResultContact.draft(contact) }
        case .saveName:
            // The result's pending speech must not be said over the sheet.
            scanner.quietBeforeSheet()
            nameOpener = .saveName
            nameSaved = false
            nameDraft = ""
        case .readPackageText:
            scanner.quietBeforeSheet()
            nameOpener = .readPackageText
            nameSaved = false
            readingPackageText = true
        case .changeName:
            if case .saved(let name) = scanner.labelState {
                scanner.quietBeforeSheet()
                nameOpener = .changeName
                nameSaved = false
                nameDraft = name
            }
        case .deleteName:
            confirmingNameDelete = true
        case .addCalendar:
            // iOS's own new-event screen; nothing is saved until the person adds it there.
            if let event = scanner.resultContent as? ScannedContentCalendarEvent {
                let store = EKEventStore()
                Task { @MainActor in
                    // iOS 16 asks for calendar access first; from iOS 17 the screen needs none.
                    if #unavailable(iOS 17) { _ = try? await store.requestAccess(to: .event) }
                    newEvent = (ResultCalendar.draft(event, store: store), store)
                }
            }
        case .messageWhatsApp:
            if let contact = scanner.resultContent as? ScannedContentContact,
               let url = ResultActions.whatsAppURL(contact) { openURL(url) }
        case .call:
            // iOS asks before calling, as Android's dialer waits for the person.
            if let phone = scanner.resultContent as? ScannedContentPhone,
               let url = ResultActions.callURL(phone.number) { openURL(url) }
        case .signInWithPasskey:
            // Handed over only now, at the tap; iOS asks before signing in.
            if let open = HostApp.current.openPasskeySignIn { scanner.signInWithPasskey(open) }
        }
    }

    /// Closes the name sheet, saved, cancelled or swiped away; focus follows NameFocus.afterSheet.
    private func closeNameSheet() {
        let target = NameFocus.afterSheet(opener: nameOpener, saved: nameSaved)
        nameDraft = nil
        nameSaved = false
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { focus(target) }
    }

    private func focusAfterNameDelete() {
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
            focus(NameFocus.afterDelete(state: scanner.labelState))
        }
    }

    private func focus(_ target: NameFocus) {
        switch target {
        case .result: resultFocused = true
        case .button(let button): focusedButton = button
        }
    }

    /// «Conectarse» is gone, so the focus goes to the text in its place, which VoiceOver reads; if
    /// the focus does not get there, the text is announced instead.
    private func focusWifiJoined() {
        guard UIAccessibility.isVoiceOverRunning else { return }
        let joined = scanner.wifiJoined
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
            guard scanner.wifiJoined == joined else { return }
            wifiJoinedFocused = true
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                if scanner.wifiJoined == joined, !wifiJoinedFocused { scanner.sayWifiJoined() }
            }
        }
    }

    private func closeNewEvent() {
        newEvent = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { focusedButton = .addCalendar }
    }

    private func closeNewContact() {
        newContact = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { focusedButton = .addContact }
    }

    private func closeSecret() {
        let button = shownSecret?.button
        shownSecret = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { focusedButton = button }
    }

    /// Asks before opening [link], from «Abrir enlace» or «Prospecto».
    private func confirm(_ link: ScannedContentWebLink, from opener: LinkOpener) {
        linkVisit.confirm(from: opener)
        confirmingLink = link
    }

    /// Opens the confirmed link; VoiceOver waits until its page closes.
    private func openConfirmed(_ url: URL) {
        linkVisit.begin()
        WebLinks.open(url, appOpened: linkLeft, showPage: showPage, openOther: { other in
            openURL(other)
            linkLeft()
        })
    }

    /// Shows the page once the alert has gone, since iOS drops one shown while an alert is
    /// closing; a dropped page is tried once more, then opened by iOS.
    private func showPage(_ page: WebPage) {
        let asked = linkVisit.number
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 400_000_000)
            guard asked == linkVisit.number else { return }
            linkVisit.page = page
            try? await Task.sleep(nanoseconds: 1_500_000_000)
            switch linkVisit.checkShown(asked) {
            case .done: break
            case .tryAgain: showPage(page)
            case .giveUp:
                openURL(page.url)
                linkLeft()
            }
        }
    }

    /// The link went to another app: VoiceOver gets its control back for the return.
    private func linkLeft() {
        linkVisit.end()
        focusLinkOpener()
    }

    /// Closes the link confirmation; VoiceOver goes back to the link unless its page is opening.
    private func closeLinkConfirmation() {
        confirmingLink = nil
        focusLinkOpener()
    }

    /// Sends VoiceOver back to the control the link was opened from.
    private func focusLinkOpener() {
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
            guard linkVisit.returnsFocus else { return }
            switch linkVisit.opener {
            case .openLink: focusedButton = .openLink
            case .leaflet: leafletFocused = true
            }
        }
    }

    /// The result's buttons for what was read: content actions first.
    private var resultOrder: [ResultButton] {
        // The name buttons follow the content actions, as Android's name container.
        let contentActions = scanner.resultContent.map {
            HostPermissions.allowed(ResultActions.kinds(for: $0, raw: scanner.resultRaw,
                                                        canJoinWifi: HostApp.current.wifi != nil,
                                                        wifiJoined: scanner.wifiJoined != nil,
                                                        canSignInWithPasskey: HostApp.current.openPasskeySignIn != nil))
        } ?? []
        let actions = contentActions + scanner.labelState.buttons
        return ResultButton.order(hasDetails: !scanner.details.isEmpty, actions: actions)
    }

    /// How long VoiceOver focus waits for the layout, for the result and the title alike. An
    /// assumption to confirm on the device: long enough to land, short enough not to cut
    /// «Escaneado».
    static let resultFocusDelayNanos: UInt64 = 300_000_000
    /// The wait before focus returns to «Ayuda» or «Configuración»: at 0.3 s VoiceOver's own move
    /// to the heading after the pop won on the iPhone, so it outlasts the transition.
    static let returnFocusDelayNanos: UInt64 = 750_000_000

    /// Whether the result takes the focus on the way back: «Activar en Configuración» goes away
    /// once lookup is on.
    nonisolated static func focusesResultOnReturn(from opener: ScanOpener, offersLookupSettings: Bool) -> Bool {
        opener == .lookup && !offersLookupSettings
    }

    private var outcome: ScanOutcome {
        ScanOutcome.of(accepted: accepted, result: scanner.scanResult, codesShown: !scanner.result.isEmpty,
                       availability: scanner.availability, imageFailure: scanner.imageFailure, lastPhrase: scanner.lastPhrase)
    }
}

/// The camera image. The preview layer turns with the interface, so the picture stays upright
/// in portrait and landscape, as the scan screen follows the device orientation.
/// The scanner's one preview is moved into each new host; a new preview layer added to a
/// running session made it rebuild its graph and stall the main thread 9 s on every return.
struct CameraPreview: UIViewRepresentable {
    let preview: PreviewView

    func makeUIView(context: Context) -> UIView { CameraPreview.host(preview) }

    /// A host SwiftUI shows again after a newer one took the preview takes it back.
    func updateUIView(_ uiView: UIView, context: Context) {
        if preview.superview !== uiView { CameraPreview.move(preview, into: uiView) }
    }

    /// A new host for the preview; moving it in takes it out of any earlier host.
    static func host(_ preview: PreviewView) -> UIView {
        let host = Host(preview: preview)
        move(preview, into: host)
        return host
    }

    fileprivate static func move(_ preview: PreviewView, into host: UIView) {
        preview.frame = host.bounds
        preview.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        host.addSubview(preview)
    }

    /// SwiftUI may show an older host again without calling `updateUIView`, so a
    /// host takes the preview back whenever it enters a window.
    private final class Host: UIView {
        private let preview: PreviewView

        init(preview: PreviewView) {
            self.preview = preview
            super.init(frame: .zero)
        }

        @available(*, unavailable)
        required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

        override func didMoveToWindow() {
            super.didMoveToWindow()
            if window != nil && preview.superview !== self { CameraPreview.move(preview, into: self) }
        }
    }

    final class PreviewView: UIView {
        /// Bound to the session once, for the life of the scanner that owns it.
        init(session: AVCaptureSession) {
            super.init(frame: .zero)
            previewLayer.session = session
            previewLayer.videoGravity = .resizeAspectFill
        }

        @available(*, unavailable)
        required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }

        override func layoutSubviews() {
            super.layoutSubviews()
            guard let connection = previewLayer.connection else { return }
            let degrees = CGFloat(CameraScanner.uprightRotationDegrees())
            if #available(iOS 17.0, *) {
                if connection.isVideoRotationAngleSupported(degrees) {
                    connection.videoRotationAngle = degrees
                }
            } else if connection.isVideoOrientationSupported {
                connection.videoOrientation = PreviewView.orientation(forDegrees: Int(degrees))
            }
        }

        private static func orientation(forDegrees degrees: Int) -> AVCaptureVideoOrientation {
            switch degrees {
            case 0: return .landscapeRight
            case 180: return .landscapeLeft
            case 270: return .portraitUpsideDown
            default: return .portrait
            }
        }
    }
}

extension ScanView {
    /// An image's result ends with «Pegar del portapapeles», as Android's placeSingleResultActions; the camera's result has no paste.
    static func resultButtons(_ order: [ResultButton], source: ScanSource) -> [ResultButton] {
        source.readsImages ? order + [.paste] : order
    }

    /// Only leaving the scan screen for good tells the home screen how it ended; opening
    /// «Configuración» or the guide over it is a pause.
    static func reportsOutcome(leavingForPause: Bool) -> Bool { !leavingForPause }

    /// A pause keeps the capture session running, so the return restarts nothing; the same
    /// session stopped and started again around «Ayuda» or «Configuración» took 9 s.
    static func keepsCameraRunning(leavingForPause: Bool) -> Bool { leavingForPause }

    /// Whether the screen starts scanning as it appears: always on arrival; back from
    /// «Configuración» or the guide, unless a result is shown, which stays until «Escanear de nuevo».
    static func startsScan(returningFromPause: Bool, availability: CameraScanner.Availability) -> Bool {
        !returningFromPause || availability != .read
    }

    /// Whether the camera starts as the screen appears: never for an image, which has none.
    static func startsCamera(source: ScanSource, returningFromPause: Bool,
                             availability: CameraScanner.Availability) -> Bool {
        source == .camera && startsScan(returningFromPause: returningFromPause, availability: availability)
    }

    /// Whether the scan switches («Linterna» when the camera has one, and «Sonidos») show: only
    /// while scanning, as Android's enterResultState hides both on the result and «Escanear de
    /// nuevo» brings them back.
    static func showsScanSwitches(_ availability: CameraScanner.Availability) -> Bool {
        availability == .scanning
    }
}

/// The result's buttons in reading order: the primary action
/// right after the result, then «Leer detalles» when there are details, as Android's
/// ScanActivity, then «Aceptar y volver». With no content action, which iOS does not have yet,
/// the primary is «Escanear de nuevo».
enum ResultButton: Hashable {
    case scanAgain, paste, readDetails, useThisCode, copy, openLink, call, connectWifi, showWifiPassword, showTwoFactorSecret,
         addContact, messageWhatsApp, addCalendar, signInWithPasskey, saveName, readPackageText, changeName, deleteName

    /// Android's primaryActionFor: «Mostrar contraseña» (and later the secret key and WhatsApp)
    /// is never the primary, so «Escanear de nuevo» stays first when it is the only action.
    var canBePrimary: Bool {
        ![.paste, .showWifiPassword, .showTwoFactorSecret, .messageWhatsApp, .saveName, .readPackageText, .changeName, .deleteName].contains(self)
    }

    /// button-hierarchy.md: the primary right after the result (the first content action, or
    /// «Escanear de nuevo» when there is none), «Leer detalles» when there are details, the other
    /// content actions, «Aceptar y volver», «Copiar», then «Escanear de nuevo» when it is
    /// not the primary.
    static func order(hasDetails: Bool, actions: [ResultButton] = []) -> [ResultButton] {
        let details: [ResultButton] = hasDetails ? [.readDetails] : []
        guard let primary = actions.first, primary.canBePrimary else {
            return [.scanAgain] + details + actions + [.useThisCode, .copy]
        }
        return [primary] + details + actions.dropFirst() + [.useThisCode, .copy, .scanAgain]
    }

    /// The prominent button: the first of the order.
    static func primary(of order: [ResultButton]) -> ResultButton? { order.first }

    /// The Localizable.strings key; «Leer detalles» becomes «Detener lectura» while the app
    /// voice reads the details (Android).
    func titleKey(detailsSpeaking: Bool) -> String {
        switch self {
        case .scanAgain: return "scan_again"
        case .paste: return "paste_from_clipboard"
        case .readDetails: return detailsSpeaking ? "stop_reading" : "read_details"
        case .useThisCode: return "use_this_code"
        case .copy: return "copy"
        case .openLink: return "open_link"
        case .call: return "call"
        case .connectWifi: return "connect_wifi"
        case .showWifiPassword: return "show_wifi_password"
        case .showTwoFactorSecret: return "show_two_factor_secret"
        case .addContact: return "add_contact"
        case .messageWhatsApp: return "message_whatsapp"
        case .addCalendar: return "add_calendar"
        case .signInWithPasskey: return "sign_in_with_passkey"
        case .saveName: return "label_save_button"
        case .readPackageText: return "package_text_button"
        case .changeName: return "label_change_button"
        case .deleteName: return "label_delete_button"
        }
    }
}

/// The buttons that open another screen over a scan screen: the two of the toolbar, and
/// «Activar en Configuración» under a result.
enum ScanOpener: Hashable {
    case help, settings, lookup
}

/// When VoiceOver focus goes to the title: the first time the screen
/// opens, and after «Escanear de nuevo». Each request bumps `titleRequests`.
/// Back from «Ayuda» or «Configuración», focus returns to the button that opened it; each such return bumps `returnRequests`.
struct ScanFocusPlan {
    private(set) var titleRequests = 0
    private(set) var returnRequests = 0
    private(set) var returnTarget: ScanOpener?
    private var appeared = false
    private var openedBy: ScanOpener?

    mutating func onAppear() {
        if let opener = openedBy {
            openedBy = nil
            returnTarget = opener
            returnRequests += 1
        }
        guard !appeared else { return }
        appeared = true
        titleRequests += 1
    }

    mutating func onOpened(_ opener: ScanOpener) { openedBy = opener }

    /// Whether a return newer than the last handled one is waiting.
    func focusesOpener(handled: Int) -> Bool { returnRequests > handled }

    mutating func onScanAgain() { titleRequests += 1 }

    /// After the low-battery notice the title takes focus, as when the screen opens; VoiceOver
    /// otherwise lands on the back button.
    mutating func onLowBatteryClosed() { titleRequests += 1 }
}

extension View {
    /// `textSelection` takes a different type for on and off, so a condition needs two branches.
    @ViewBuilder func copiedByLongPress(_ allowed: Bool) -> some View {
        if allowed { textSelection(.enabled) } else { textSelection(.disabled) }
    }
}
