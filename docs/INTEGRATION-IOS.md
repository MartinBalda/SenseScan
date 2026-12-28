English | [Español](INTEGRATION-IOS.es.md)

# Integrating SenseScan on iPhone

This is a guide for an iOS developer who wants to add SenseScan's accessible scanning screens to their own app. For Android, see [`INTEGRATION.md`](INTEGRATION.md).

`ios/SampleHost` is the smallest app that does it. GitHub Actions builds it using only what this guide describes.

## Quick path

### 1. Add the package

You need iOS 16 or later, and a Mac with Xcode and JDK 17. There is no published package yet: bring the SenseScan repository alongside your own and build its shared core once, from the root of the SenseScan repository:

```bash
./gradlew :guidance-core:assembleSenseScanCoreReleaseXCFramework
mkdir -p ios/SenseScanKit/Frameworks
cp -R guidance-core/build/XCFrameworks/release/SenseScanCore.xcframework ios/SenseScanKit/Frameworks/
```

Then, in Xcode, choose **File → Add Package Dependencies → Add Local**, pick `ios/SenseScanKit`, and add the `SenseScanKit` library to your app. It needs no CocoaPods.

The core has no Intel simulator version. To run on a simulator, set `EXCLUDED_ARCHS[sdk=iphonesimulator*]` to `x86_64` in your target.

### 2. Say why you use the camera

Add `NSCameraUsageDescription` to your Info.plist, in every language of your app. Without it, iOS closes the app when the camera opens. SenseScan asks for the permission itself.

### 3. Set it up once

```swift
import SenseScanKit
import SwiftUI

@main
struct MyApp: App {
    init() {
        // Once, before the first SenseScan screen.
        HostApp.current = HostApp(UIApplication.shared)
    }

    var body: some Scene {
        WindowGroup { MyView() }
    }
}
```

With this, SenseScan can keep the screen on while scanning, follow the orientation and open your app's page in iOS Settings.

### 4. Open a scan

```swift
@State private var scan: ScanScreen.Source?

VStack {
    Button("Scan with the camera") { scan = .camera }
    Button("Read from an image or file") { scan = .image }
}
.fullScreenCover(item: $scan) { source in
    ScanScreen(source) { outcome in handle(outcome) }
}
```

Always offer the image next to the camera: not everyone can move the phone over a code (WCAG 2.5.4).

From UIKit:

```swift
let screen = UIHostingController(rootView: ScanScreen { outcome in self.handle(outcome) })
screen.modalPresentationStyle = .fullScreen
present(screen, animated: true)
```

`ScanScreen` has its own navigation and **Back** button, and closes itself. Show it full screen; do not push it into your own navigation.

### 5. Handle the outcome

```swift
func handle(_ outcome: ScanOutcome) {
    switch outcome {
    case .used(let result):
        // result.value is the content of the code: act on this.
        // result.description is the sentence SenseScan showed and said.
        // result.warnings is what it warned about a link; empty when nothing.
        use(result.value) // your own code
    case .readNotUsed: break // a code was read, but the person went back without accepting it
    case .cancelled: break // the person left before anything was read
    case .error(let error): show(error.message) // or decide by error.reason
    }
}
```

SenseScan never acts on a code by itself. Show the answer as text and move VoiceOver's focus to it, as `ios/SampleHost` does.

#### Return at once, without the result screen

By default SenseScan says what it read and waits for "Accept and go back". If your app goes straight to its own next screen, ask for the answer at once:

```swift
ScanScreen(source, returnAtOnce: true) { outcome in handle(outcome) }
```

It works for the camera and for the image. The answer is the usual `.used`: `value` is the code itself, for your app to use, and `description` is the sentence SenseScan would have said, for you to show.

- It always closes at once with **one code**. With several it shows the list, because someone has to choose, and closes as soon as the person picks one.
- **Show the warnings.** Nobody has heard them, and SenseScan does not stop for them. They come in `warnings`, apart from the code in `value`: a suspicious link, and, only with this option, hidden characters (`hiddenCharacters`), an amount that is not valid (`invalidAmount`), an expired product (`expiredProduct`), a code that could not be read safely (`unreadableContent`) and a document that was not read whole (`partlyRead`).
- The person feels the vibration of the read, if they have vibration on, and SenseScan says nothing: closing would cut the sentence. No product is looked up, so `description` carries the number of a product and not its name.
- **Say what comes next.** Your next screen must tell the screen reader where the person is, with a heading that takes the focus or a text it announces.
- **Ask before acting.** Nobody has accepted the code yet. Show what was read and ask for confirmation before you pay, open a link, or do anything that cannot be undone.

## Details

### Result

- `value`, `formatName` (such as "QR code"), `description` and `warnings`. Each `ScanWarning` has a `kind` to decide on and a `message` to show. The kinds are `notHttps`, `ipAddress`, `punycode`, `userInfo`, `unusualPort`, `embeddedDomain`, `lookalikeBrand` and `other`, plus those of `returnAtOnce`.
- `dni`: the fields of a current Argentine identity card, nil for anything else. This is personal data: do not log it, and do not store it without a reason. SenseScan does neither.

### Errors

`ScanError.reason` is `cameraPermissionDenied`, `noCamera`, `cameraFailed`, `imageUnreadable` or `noCodeFound`. `message` is the sentence SenseScan showed.

### Settings

People reach the settings from the scan screen. `SettingsScreen()` shows the same ones from anywhere in your app. From code:

```swift
let settings = ScanSettings()

settings.theme = .dark
settings.channels = GuidanceChannels(guidanceTones: true, searchPing: false, haptics: true, voiceGuidance: true)
settings.searchSound = .low
settings.torchMode = .automatic
settings.speech = SpeechSettings(voiceName: nil, rateHundredths: 150, volumeTenths: 8, voiceEngine: nil)

if settings.isProductLookupEnabled { settings.disableProductLookup() }
settings.clearSavedProducts()
```

`GuidanceChannels` and `SpeechSettings` come from the shared core, so this code also needs `import SenseScanCore`. A value they refuse closes your app, so check it first:

- `GuidanceChannels` refuses tones, vibration and voice all off.
- `SpeechSettings` takes a rate from 100 (normal) to 500, in steps of 25, and a volume from 3 to 10. `voiceName` is the `identifier` of an `AVSpeechSynthesisVoice`, or nil for the default voice. A chosen voice guides the camera with VoiceOver on too; the default one speaks only while VoiceOver is off. `voiceEngine` is only for Android: leave it nil.

A scan already open keeps the settings it started with.

SenseScan keeps its settings and files apart from yours.

### Product lookup

It is off by default. When it is on, SenseScan sends the digits of a product barcode to Open Food Facts. Your app can turn it off, never on: only the person can, in the settings.

### Help

**Help** appears on the scan screen only if your app supplies it:

```swift
var app = HostApp(UIApplication.shared)
app.help = { AnyView(MyHelpView()) }
HostApp.current = app
```

### Passkey sign-in codes

**Sign in with this code** appears for a passkey sign-in QR code when you set `HostApp.current` as above. At the tap, SenseScan hands the code to iOS, which asks the person to confirm. To leave the button out:

```swift
app.openPasskeySignIn = nil
```

### Contacts and calendar

**Add to contacts** appears only if your Info.plist has `NSContactsUsageDescription`. **Add to calendar** needs `NSCalendarsUsageDescription` before iOS 17, and nothing from iOS 17 on. Without them, SenseScan leaves the buttons out, because iOS would close your app.

Joining a scanned Wi-Fi network is not available to other apps yet: the password can be copied.

### Your own reader

SenseScan finds the code and guides to it by itself, and reads it with Apple's Vision. If you prefer another reader, such as ML Kit, implement `CodeReader` and set it before the first scan:

```swift
CodeReaders.make = { MyCodeReader() } // a new one each time
```

```swift
import CoreMedia
import SenseScanCore
import SenseScanKit

struct MyCodeReader: CodeReader {
    let name = "my reader" // for the device log

    func codes(in frame: CMSampleBuffer) throws -> [DetectedCode] { ... } // the live camera
    func codes(in picture: CGImage) throws -> [DetectedCode] { ... } // an image, already upright
}
```

Each `DetectedCode` has:

- `bounds`: where it is, from 0 to 1, measured from the top left.
- `type`: the name your reader gives the format, for the log.
- `value`: what it says, or nil when the reader sees a code but cannot read it yet. SenseScan then guides to it, and does not end the scan.
- `format`: its `BarcodeFormat`, such as `.qrCode`, or nil if you do not know it.

### Your own screen

`ScanScreen` is the fastest way, and its guidance is already solved. If you build your own screen, the same package has two smaller libraries, and you can add either or both:

- `SenseScanScanner`: the guided camera and the reading of images, documents and a package's text, as `:scanner-android` on Android.
- `SenseScanFeedback`: the sounds, the vibration and the voice, as `:feedback-android`.

#### The guided camera

```swift
import AVFoundation
import SenseScanCore
import SenseScanScanner

let scanner = CodeScanner(interfaceOrientation: { myWindowScene.interfaceOrientation })
previewLayer.session = scanner.session // your AVCaptureVideoPreviewLayer

scanner.onFrame = { frame, _ in
    // About ten a second. frame.box is where the code is, from 0 to 1 and upright, or nil with none in view.
    // Give the frame to the core's GuidanceStateMachine, and play and say what it decides.
}
scanner.onRead = { [weak scanner] codes in
    scanner?.stop()
    show(codes.map { ($0.barcodeFormat, $0.value) }) // one, or several to choose from
}

guard scanner.start() else { return showNoCamera() } // once the person allowed the camera

// When your screen closes:
scanner.stop()
```

- The camera follows one code among those in view and reads it as `ScanScreen` does, with its high-resolution stills and its zoom. It shows, says and plays nothing.
- Your app asks for the camera permission, with `NSCameraUsageDescription` in its `Info.plist`.
- `setTorch` turns the torch on. `onLuma` gives the brightness of the frames, for the core's `TorchPolicy`.
- `onZoomChange`, `onInterruption` and `onFailure` tell what the person needs to know: say it and show it.
- `StillImageReader.read(data)` gives the codes of an image file: an empty list if it has none, or nil if it is not an image.
- `CodeReaders.make` puts your own reader here too; see "Your own reader" above.

#### Documents

`DocumentReader` reads the codes of a PDF, page by page, and those of the images inside a Word, PowerPoint, Excel or OpenDocument file.

```swift
import SenseScanCore
import SenseScanScanner

guard let kind = DocumentKind.of(fileURL) else { return readImage() } // not a document
do {
    // off the main thread: a file from the cloud can take a while
    let data = try await Task.detached { try Data(contentsOf: fileURL) }.value
    let scan = try await DocumentReader.read(data, kind: kind) { item, total in
        Task { @MainActor in showProgress(item, total) }
    }
    show(scan.codes.map { ($0.code.barcodeFormat, $0.code.value, $0.number) })
} catch let failure as DocumentFailure {
    showWhy(failure)
} catch {
    // The file did not open, or the task was cancelled.
}
```

- `DocumentKind.contentTypes` are the types to offer in a file picker. A file chosen there is lent: call `startAccessingSecurityScopedResource()` before reading it.
- `number` is the page of a PDF, the slide of a presentation or the image of any other document, counted from 1; `scan.place` says which. In a spreadsheet, `sheet` gives the sheet and the cell.
- A code repeated on several pages comes once, with the first page it is on. Nothing is chosen for the person when there are several.
- It reads up to 50 pages or 100 images. `limitReached` says there were more, and `skippedItems` how many could not be read: tell the person, since a code may be there.
- `DocumentFailure` is `passwordProtected`, `unreadable` or `tooLarge`.
- The progress arrives outside the main thread. Cancelling the task stops the reading between pages, and it then gives no result.

#### The text of a package

`PackageTextScanner` reads the text printed on a package, on the phone, with the camera or from an image file. The lines come largest first, so the product's name is usually among the first.

```swift
import SenseScanCore
import SenseScanScanner

let scanner = PackageTextScanner()
let stability = PackageTextStability()
previewLayer.session = scanner.session // your AVCaptureVideoPreviewLayer

scanner.onReading = { [weak scanner] reading in
    guard let lines = stability.feed(lines: reading.lines) else { return } // not settled yet
    scanner?.stop()
    show(lines.map(\.text), reading.orientation)
}

guard scanner.start() else { return showNoCamera() } // once the person allowed the camera

// From an image file:
let reading = await PackageTextScanner.read(imageData)
```

- The camera gives a reading of each frame, which may have no lines. The core's `PackageTextStability` says when they settled; call its `reset()` before a new `start()`.
- `orientation` says which way the text was turned, with the phone held upright, so you can tell the person how to turn the package.
- `onInterruption` and `onFailure` tell when the camera is taken or fails after it started: say it and show it.
- `read` gives nil when the image does not open, and a reading without lines when it has no text.
- `setTorch` turns the torch on while the camera runs, and `stop()` turns it off.
- The text can have mistakes: let the person check it. SenseScan never logs it.

#### The sounds, the vibration and the voice

```swift
import SenseScanCore
import SenseScanFeedback

let tone = ToneRenderer()
let haptics = HapticRenderer()
let speaker = GuidanceSpeaker(settings: { mySpeechSettings }) // your SpeechSettings, asked for at each phrase

tone.start()
// Where the code is: pan from -1 (left) to 1 (right), pitch from 0 (bottom) to 1 (top), proximity from 0 to 1.
let cue = GuidanceCue(pan: 0.5, pitch: 0.5, proximity: 0.3)
tone.update(AudioCuePlanKt.planAudioCue(cue: cue, outputMode: ToneRenderer.currentOutputMode(), tuning: GuidanceTunings.audio))
haptics.play(HapticPlanKt.planHaptics(state: .sighted, proximity: cue.proximity, tuning: GuidanceTunings.haptic))

let words = GuidancePhrase.of(.right, language: .english)
speaker.speakGuidance(words, language: .english) // and show the same words on the screen

// When your screen closes:
tone.stop()
haptics.stop()
speaker.stop()
AudioSessionSetup.deactivate() // other apps get their volume back
```

- The tones and the voice play with the phone on silent, and lower other apps' audio until `deactivate()`.
- `haptics.play` replaces the vibration under way: call it when the state or the proximity changes, not at every frame. `HapticDriver`, from the core, decides that for you.
- `speakGuidance` uses VoiceOver when it is on, unless the person chose a voice in your settings. `speak` always uses VoiceOver when it is on.
- `GuidanceSpeaker.installedVoices(for:)` lists the voices to offer.

Your own screen is responsible for its own accessibility.

### Language

The screens and the voice are in English or Spanish, following the language iOS uses for your app. In an app that has only English, SenseScan is in English even on a phone in Spanish: to have both, add both languages to your app, as `ios/SampleHost` does.

### Privacy manifest

Apple asks every app to say why it uses certain functions of iOS, in a file named `PrivacyInfo.xcprivacy`. `SenseScanKit` carries its own, for its settings (`CA92.1`) and for measuring time between readings (`35F9.1`), and it does not track. Your app needs its own file if your code uses functions like those. If Apple still writes to you about one of those two, copy SenseScan's entries into it.

That file does not cover what leaves the phone. If a person turns product lookup on, the digits of the barcode go to Open Food Facts: take it into account in your privacy policy and in App Store Connect's privacy answers.

## Checklist

- [ ] `NSCameraUsageDescription` is in the Info.plist, in every language of the app.
- [ ] `HostApp.current` is set before the first screen.
- [ ] The app has its own `PrivacyInfo.xcprivacy` if its code needs one, and its privacy policy mentions product lookup.
- [ ] Reading from an image is offered next to the camera.
- [ ] The four outcomes are handled.
- [ ] If the app uses `returnAtOnce`, the next screen is announced, and nothing is paid or opened without confirmation.
- [ ] If the app uses `dni`, it treats it as personal data.
- [ ] Checked with VoiceOver on a real iPhone: the simulator has no camera.
