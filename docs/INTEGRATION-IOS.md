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

`ScanScreen` has its own navigation and **Close** button, and closes itself. Show it full screen; do not push it into your own navigation.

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

## Details

### Result

- `value`, `formatName` (such as "QR code"), `description` and `warnings`. Each `ScanWarning` has a `kind` to decide on and a `message` to show. The kinds are `notHttps`, `ipAddress`, `punycode`, `userInfo`, `unusualPort`, `embeddedDomain`, `lookalikeBrand` and `other`.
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
- [ ] If the app uses `dni`, it treats it as personal data.
- [ ] Checked with VoiceOver on a real iPhone: the simulator has no camera.
