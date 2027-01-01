English | [Español](README.es.md)

# SenseScan

SenseScan is an accessible barcode and QR scanner for blind and low-vision users. Sound, vibration and voice guide the camera to the code -- no need to see the screen -- and once a code is read, the content is announced in words: a link with its real domain and any phishing warning, a Wi-Fi network, a contact card, a calendar event, a payment code, a SEPA or Swiss QR-bill payment request, an Argentine electronic invoice, a US or Canadian driver's license, a medicine or product with a Data Matrix code (GS1 standard), with its expiration date and batch, a look-alike brand warning, and, if the user turns it on, the product's name.

It is an app for Android, on [Google Play](https://play.google.com/store/apps/details?id=io.github.martinbalda.sensescan), and for iPhone, as a [public TestFlight beta](https://testflight.apple.com/join/qrXvZMg2) (iOS 16 or later). Another app can embed either part: Android as Gradle modules, and iPhone as a Swift package, `SenseScanKit`. Each one has a minimal sample app. A module opens both from React Native.

## Features

| Area | What it does |
|---|---|
| Live guidance | Camera-based search: audio panning/pitch and vibration steer the phone toward a code, then confirm a stable read before acting. |
| Read from an image | Reads a code already in a picture (picked from the gallery, or shared from any other app with **Share → Read with SenseScan**, or copied and read with **Read code from the clipboard**) -- no camera movement needed, meeting WCAG 2.5.4. |
| Content, not just text | Understands links, Wi-Fi, contacts, calendar events, email and text message codes, EMV (Pix from Brazil included, with the amount in reais), UPI from India, Italian pagoPA notices, Bitcoin, Litecoin, Dogecoin, Ethereum and Solana payment links (the address said only by its last four characters, with warnings for a damaged address or a contract authorization), SEPA (EPC) and Swiss QR-bill payment codes, Argentine electronic invoices (ARCA), US and Canadian driver's licenses, two-step verification setup codes (their secret key only on an explicit tap), GS1 DataBar and MaxiCode (net weight and price on GS1 DataBar Expanded), and Data Matrix codes on medicines and products (GS1 standard: expiration/best-before, batch, serial) -- and speaks a real sentence, not a raw payload. A barcode that holds only text says so, hidden characters in text or links are warned about, and a payment code it cannot read is never dictated. |
| Link safety | Announces a link's real registrable domain (via a bundled Public Suffix List) and warns about an embedded look-alike domain or a domain that imitates a known brand. Warnings are spoken right after the result ("Attention: ...") and are also returned to a host app as data (`ScanResult.warnings`). |
| Announce-first, act-never | Scanned content is only ever spoken or shown. Any follow-up action (open a link, connect to Wi-Fi, add a contact, add an event, call a number, sign in with a passkey code) happens only on an explicit tap, through the system's own confirmation UI. A payment code, a payment request or an invoice is announced only -- never acted on or paid. |
| Product lookup (opt-in) | Off by default. When turned on, sends only the barcode number to Open Food Facts to speak the product's name, brand and quantity. |
| Accessible by design | TalkBack-first controls, an app voice that coexists with TalkBack, and a settings screen for tones, vibration, voice and language. |

## Try it

### Android

```bash
git clone https://github.com/MartinBalda/SenseScan.git
cd SenseScan
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The sample app's home screen keeps to what a user needs: **Scan with the camera**, **Read code from an image**, **Read code from the clipboard**, and the last result, then a **More options** heading with **Practice sounds and vibrations**, **Settings**, **How to use SenseScan**, and **About**. A separate **Practice sounds and vibrations** screen (`PracticeActivity`) is the TalkBack-navigable tuning bench: headings name each sense (tone, vibration, voice), and the device capability report is a list read line by line. The first time the scan screen opens, it says once how to move the phone. The app has its own adaptive launcher icon, with a themed variant for Android 13+.

### iPhone

Install Apple's TestFlight, then open the [public beta link](https://testflight.apple.com/join/qrXvZMg2) on the iPhone.

## Modules

| Module | Role |
|---|---|
| `:guidance-core` | Pure Kotlin: geometry, the guidance state machine, audio/haptic cues, the content model (links, Wi-Fi, contacts, events, payments, invoices, driver licenses, products with a GS1 Data Matrix), link risk, the Public Suffix List, brand look-alike detection. Kotlin Multiplatform: Android uses it directly and the iPhone app as the `SenseScanCore` framework. |
| `:scanner-android` | CameraX + ML Kit, with a ZXing fallback. `CodeScanner` for live guidance, `ImageCodeReader` for a still image. |
| `:feedback-android` | Tones, haptics and speech (text-to-speech) rendering. |
| `:ui-android` | The ready-made screens (`ScanActivity`, `ImageScanActivity`, `ChannelSettingsActivity`) and the `ActivityResultContract`s a host app launches them with (`ScanOutcomeContract`, `ImageScanOutcomeContract`, and the simpler `ScanContract`, `ImageScanContract`). Results carry `ScanWarning`s, and failures a `ScanErrorReason`. `SenseScanSettings` reads and changes settings from code (product lookup can be read or turned off, never turned on). |
| `:app` | A host example (home screen) and a TalkBack-first tuning bench (`PracticeActivity`) for the sensory mapping. |
| `:sample-host` | The smallest Android app that embeds SenseScan, to copy from. It is not published. |
| `ios/SenseScanKit` | The iPhone's camera, sound, vibration, voice and ready-made screens, a Swift package on the `SenseScanCore` framework. The SenseScan app uses it, and any app can: `ScanScreen` opens the scan and gives back a `ScanOutcome`. |
| `SenseScanScanner`, in the same package | The iPhone's guided camera and the reading of images, documents and a package's text without the screens, as `:scanner-android` on Android. |
| `SenseScanFeedback`, in the same package | The iPhone's sound, vibration and voice without the screens, for an app that builds its own, as `:feedback-android` on Android. |
| `ios/SampleHost` | The smallest iPhone app that embeds SenseScan, to copy from. It is not published. |
| `react-native/sensescan` | The React Native module: it opens SenseScan's screens on Android and iPhone and gives the answer to JavaScript. It is not on npm yet. |
| `react-native/example` | The smallest React Native app that uses the module, to copy from. It is not published. |
| `proxy` | A small server that holds the GS1 Argentina login, so that no app carries it, and answers product lookups. Release builds do not use it. See its [README](proxy/README.md). |
| `ios/SenseScan` | The iPhone app, in SwiftUI, with its share extension. It is not a Gradle module: XcodeGen generates its project from `project.yml`. |

See [`docs/INTEGRATION.md`](docs/INTEGRATION.md) for how to embed the Android modules in your own app, and [`docs/INTEGRATION-IOS.md`](docs/INTEGRATION-IOS.md) for iPhone. For React Native, on both, see [`docs/INTEGRATION-REACT-NATIVE.md`](docs/INTEGRATION-REACT-NATIVE.md).

## Architecture

One shared core makes the decisions. Each app handles its own camera, sound, vibration, voice and screens.

- **Shared core (`:guidance-core`):** decides how to guide the phone toward a code, what the code means, which warnings it needs and which words announce it. It does not touch the camera, the speaker or the screen. Android and iPhone use the same core, so both say the same.
- **Android:** three modules are built on the core, and the app is built on them.
  - `:scanner-android` reads codes from the camera and from images.
  - `:feedback-android` plays the tones, the vibration and the voice.
  - `:ui-android` joins those two in ready-made screens. This is the module another app embeds.
  - `:app` is the SenseScan app itself, built on `:ui-android`.
- **iPhone:** one Swift package is built on the core, and the app is built on it.
  - `ios/SenseScanKit` has its own camera, sound, vibration, voice and screens, written in Swift. It uses the core as the `SenseScanCore` framework. The camera is a library of its own, `SenseScanScanner`, and so are the sound, the vibration and the voice, `SenseScanFeedback`.
  - `ios/SenseScan` is the SenseScan app itself, with the extension that reads shared images and documents.
- **React Native:** `react-native/sensescan` opens the ready-made screens of each system, `:ui-android` on Android and `ios/SenseScanKit` on the iPhone.
- **Server (`proxy`):** optional. It asks GS1 Argentina about a product for an app built with its address. Product lookup works without it.

From the camera to the announcement:

1. The camera module finds a code in the picture.
2. The core turns its position into a cue, and the phone plays it as sound and vibration until the code is well placed.
3. The core interprets the code that was read: a link, a payment, a contact.
4. The screen shows the result, and the screen reader or the app's voice says it. Nothing else happens without a tap.

Reading a code needs no connection. SenseScan uses the network only for what the person chooses: product lookup, which is off until they turn it on, and opening a link.

The diagram shows which part uses which, as described above.

```mermaid
flowchart TB
    accTitle: SenseScan architecture
    accDescr: The app uses the Android screens. The screens use the scanner and feedback modules, and both use the shared core. The iPhone app uses the SenseScanKit package, which uses the same core. The React Native module uses the Android screens and the SenseScanKit package. The Android screens and SenseScanKit can ask the optional proxy server about a product.
    app[":app<br>Android app"] --> ui[":ui-android<br>screens"]
    ui --> scanner[":scanner-android<br>camera and images"]
    ui --> feedback[":feedback-android<br>sound, vibration, voice"]
    scanner --> core[":guidance-core<br>shared decisions and wording"]
    feedback --> core
    ios["ios/SenseScan<br>iPhone app"] --> kit["ios/SenseScanKit<br>camera, sound, voice, screens"]
    kit --> core
    rn["react-native/sensescan<br>React Native module"] --> ui
    rn --> kit
    ui -. "optional" .-> proxy["proxy<br>GS1 Argentina server"]
    kit -. "optional" .-> proxy
```

## Build and test

```bash
./gradlew :guidance-core:jvmTest
./gradlew :scanner-android:testDebugUnitTest
./gradlew :feedback-android:testDebugUnitTest
./gradlew :ui-android:testDebugUnitTest
./gradlew :app:testDebugUnitTest
./gradlew :sample-host:testDebugUnitTest
./gradlew :app:assembleDebug :ui-android:lintDebug :app:lintDebug
```

GitHub Actions runs the same checks on every proposed change ([`android-build.yml`](.github/workflows/android-build.yml)).

### iPhone build

The iPhone app needs a Mac with Xcode 26, XcodeGen and CocoaPods:

```bash
./gradlew :guidance-core:assembleSenseScanCoreReleaseXCFramework
cd ios/SenseScan
mkdir -p ../SenseScanKit/Frameworks
cp -R ../../guidance-core/build/XCFrameworks/release/SenseScanCore.xcframework ../SenseScanKit/Frameworks/
xcodegen generate
pod install
```

ML Kit has no simulator build for Apple silicon, so the simulator tests use the project without the pods.

GitHub Actions builds and tests the iPhone app when its code changes ([`ios-build.yml`](.github/workflows/ios-build.yml)). Codemagic is an alternative, started by hand ([`codemagic.yaml`](codemagic.yaml)). Both can upload the app to TestFlight, with the project owner's keys.

### Android release build

Release builds are signed with an upload key kept outside the repository. Create `keystore.properties` in the project root (it is git-ignored) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run:

```bash
./gradlew :app:bundleRelease   # app/build/outputs/bundle/release/app-release.aab, for Google Play
./gradlew :app:assembleRelease # app/build/outputs/apk/release/app-release.apk, for testing
```

Without `keystore.properties`, release builds are unsigned and debug builds are unaffected.

## Contribute

See [CONTRIBUTING.md](CONTRIBUTING.md) to report a problem or propose a change, [SECURITY.md](SECURITY.md) for security problems, and [CHANGELOG.md](CHANGELOG.md) for what each version brought.

## Privacy

- Product lookup is **off by default**. Turning it on sends only the scanned barcode number to Open Food Facts, over HTTPS -- nothing else, and nothing while it stays off.
- Products that were looked up are saved on the phone for 30 days (name, brand, quantity, barcode number and the day), in storage Android never backs up, so a repeated scan works offline and with lookup off. Delete them with **Clear saved data** in Settings or `SenseScanSettings.clearSavedProducts()`. There is no scan history.
- On Android, after you confirm a link, SenseScan asks that site whether it leads to a PDF. If it does, the PDF is downloaded to the app's private cache and opened in your PDF reader. **Clear saved data** deletes those PDFs too.
- Scanned values are never logged. Diagnostics log only outcome kinds, durations, and, where useful, a hash and length -- never the content itself.
- No analytics or telemetry by SenseScan. Google ML Kit, which reads the codes on the device, sends Google its own diagnostics.
- Read the full [privacy policy](https://martinbalda.github.io/sensescan-privacy/) ([source](docs/privacy/index.html)).

## Accessibility

- TalkBack-first: every control is labeled, grouped, and announces its own state.
- On the iPhone, the app is built for VoiceOver, and its results can be read on a braille display. The camera directions reach it too, unless you choose a voice of the app for them. The points below describe the Android app.
- Announce first, act never: content is always spoken before anything else happens, and any action (opening a link, connecting to Wi-Fi, adding a contact or event, calling a number, signing in with a passkey code) requires an explicit tap and goes through Android's own confirmation UI. A payment code is announced only, with no action offered.
- The scan screen's title is a heading and takes the first accessibility focus, and a first-time hint is spoken once, through TalkBack when it is on.
- The app's own voice (text-to-speech) is designed to coexist with TalkBack rather than compete with it.
- Every screen has an up arrow to go back, and its title is announced when it opens.
- After a code is read, TalkBack's focus moves straight to the result.
- Every spoken notice is also shown on screen as text or a dialog, so it can be read again, by a sighted helper or on a braille display.
- Body text is 16sp and toolbar titles 20sp, and all of them grow with the system font size. Buttons have four levels on the home screen: the primary action (**Scan with the camera**) is a filled button at least 64dp tall with 20sp bold text; the secondary actions are outlined buttons at least 48dp tall; the other options are rows with an icon and a chevron; **About** is plain text. Icons are decorative, so the label carries the meaning.
- The home screen has a visible **More options** heading, which is also an accessibility heading. In landscape it uses two columns: the scan actions and the last result on the left, the more options on the right. The reading order follows the visual order.
- On the home screen the scan actions and the last result sit on one card, and the **More options** rows on another, with a slightly different surface from the window, in light and dark. The cards are plain groups: they take no focus and the reading order is unchanged (2026-11-11).
- The guide is split into short parts. **First steps** is a six-step onboarding that opens on its own the first time the app starts, with **Skip** and **Get started**; an install that already met the old first-use card or spoken suggestion does not get it. **How to use SenseScan** is now an index with a **First steps** button and ten topics, one screen each, and every topic but the last ends with a **Next: <topic>** button (2026-11-11).
- The image screen shows a thumbnail of the chosen image. Like the camera's frozen preview, it is decorative, so TalkBack skips it. It is hidden for documents.
- Every text reaches 4.5:1 contrast and every control 3:1, in light and dark, with a visible keyboard focus ring on buttons, switches and radio buttons.

## Languages and theme

SenseScan's own screens and voice can be set independently of the host app: **System language** (default, follows the host app's locale), **English**, or **Spanish**. The appearance has its own choice too: **System** (default), **Dark** or **Light**. Both settings are scoped to SenseScan only and never change a host app's own screens unless it opts in -- see [`docs/INTEGRATION.md`](docs/INTEGRATION.md) (`SenseScanLanguage`, `SenseScanTheme`).

## Third-party components

| Component | License | Notes |
|---|---|---|
| ML Kit (barcode scanning) | Google's ML Kit terms | Closed-source on-device barcode detection. |
| AndroidX / CameraX | Apache License 2.0 | Android only: camera capture and lifecycle. |
| ZXing (core) | Apache License 2.0 | Android only: fallback decoder for codes ML Kit misses. |
| Public Suffix List | Mozilla Public License 2.0 | Vendored in `guidance-core`, header kept intact. |
| Open Food Facts | Open Database License (ODbL) | Queried live, only when product lookup is on; no data is bundled. |

**License:** Copyright 2026 Martín Baldassarre. SenseScan is licensed under the [Apache License 2.0](LICENSE); see also [NOTICE](NOTICE). The third-party components above keep their own licenses.

## Status

Android: tested end-to-end on two mid/low-end phones, running Android 11 and Android 12. iPhone: public beta, tested on an iPhone SE (2022) and an iPhone 8 with iOS 16.
