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
