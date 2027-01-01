English | [Español](INTEGRATION.es.md)

# Integrating SenseScan

This is a guide for an Android developer who wants to add SenseScan's accessible scanning screens to their own app. It assumes the app already builds with Gradle and Kotlin. For iPhone, see [`INTEGRATION-IOS.md`](INTEGRATION-IOS.md).

## Quick path

### 1. Add the modules

There is no published artifact yet: `:guidance-core`, `:scanner-android`, `:feedback-android` and `:ui-android` are local Gradle modules. Today, the only way to use them is to bring the SenseScan repository alongside your own and include the modules in your `settings.gradle.kts`, for example with a composite build:

```kotlin
// settings.gradle.kts
includeBuild("../SenseScan") {
    dependencySubstitution {
        substitute(module("com.sensescan:ui-android")).using(project(":ui-android"))
    }
}
```

Then depend on `:ui-android` from your app module -- it transitively pulls in `:guidance-core`, `:scanner-android` and `:feedback-android`:

```kotlin
// your app's build.gradle.kts
dependencies {
    implementation("com.sensescan:ui-android")
}
```

### 2. Launch a scan

`:ui-android` exposes `ScanContract` (returns `ScanResult?`, `null` on any non-confirmed exit) and `ScanOutcomeContract` (returns a `ScanOutcome` that tells a plain cancellation apart from "a code was read but not confirmed"). Register the launcher as an activity/fragment property, before the host reaches `STARTED`:

```kotlin
private val scanLauncher =
    registerForActivityResult(ScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }

// later, on a button tap:
scanLauncher.launch(Unit)
```

In Jetpack Compose, `rememberLauncherForActivityResult` (from `androidx.activity:activity-compose`) does the same, as `:sample-host`'s `MainActivity.kt` shows:

```kotlin
val scan = rememberLauncherForActivityResult(ScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }

Button(onClick = { scan.launch(Unit) }) { Text("Scan") }
```

### 3. Handle the outcome

```kotlin
private fun handleScanOutcome(outcome: ScanOutcome) {
    when (outcome) {
        is ScanOutcome.Used -> {
            val result = outcome.result
            // result.value is the raw decoded payload -- act on this.
            // result.description, if present, is the sentence SenseScan already spoke.
            // result.warnings lists what SenseScan warned about (empty when nothing).
        }
        ScanOutcome.ReadNotUsed -> { /* a code was read but the user backed out without confirming */ }
        ScanOutcome.Cancelled -> { /* left before anything was read */ }
        is ScanOutcome.Error -> { /* show outcome.message, or branch on outcome.reason */ }
    }
}
```

#### Return at once, without the result screen

By default SenseScan says what it read and waits for "Accept and go back". If your app goes straight to its own next screen, ask for the answer at once:

```kotlin
private val scanLauncher =
    registerForActivityResult(ScanOutcomeContract(returnAtOnce = true)) { outcome -> handleScanOutcome(outcome) }
```

Every contract takes `returnAtOnce`, the image ones too. The answer is the usual `ScanOutcome.Used`: `value` is the code itself, for your app to use, and `description` is the sentence SenseScan would have said, for you to show.

- It always closes at once with **one code**. With several it shows the list, because someone has to choose, and closes as soon as the person picks one.
- **Show the warnings.** Nobody has heard them, and SenseScan does not stop for them. They come in `warnings`, apart from the code in `value`: a suspicious link, and, only with this option, hidden characters (`HIDDEN_CHARACTERS`), an amount that is not valid (`INVALID_AMOUNT`), an expired product (`EXPIRED_PRODUCT`), a code that could not be read safely (`UNREADABLE_CONTENT`) and a document that was not read whole (`PARTLY_READ`).
- The person feels the vibration of the read, if they have vibration on, and SenseScan says nothing: closing would cut the sentence. No product is looked up, so `description` carries the number of a product and not its name.
- **Say what comes next.** Your next screen must tell the screen reader where the person is, with a heading that takes the focus or a text it announces.
- **Ask before acting.** Nobody has accepted the code yet. Show what was read and ask for confirmation before you pay, open a link, or do anything that cannot be undone.

### 4. Optional: read from an image

`ImageScanContract` / `ImageScanOutcomeContract` launch `ImageScanActivity`, the no-camera alternative (WCAG 2.5.4): a code already sitting in a picture, picked from the gallery. They return the same `ScanResult?` / `ScanOutcome` shapes, parsed by the same code, so you can reuse `handleScanOutcome` above. If you embed `ScanContract` directly (rather than through a menu that already offers both), also offer `ImageScanContract` somewhere reachable -- a user who cannot move the phone at all needs it.

Opened this way, the image screen first shows two buttons: **Choose from gallery** (the photo picker, as before) and **Choose a file** (the system file picker: images, PDF, Word, PowerPoint, Excel and LibreOffice documents). A document is read page by page (or image by image) on the phone, with a progress dialog and Cancel, and the result says where the code was ("Found on page 3"). Cancelling a picker or a read returns to the two buttons; it never closes the screen. The result you get back is the same `ScanResult` / `ScanOutcome`.

```kotlin
private val imageScanLauncher =
    registerForActivityResult(ImageScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }
```

### 5. Optional: receive images shared from other apps

With this, a user can pick **Share → your app** on a photo in any other app (a QR someone sent in a chat, a screenshot) and SenseScan reads it. **The library never registers a share target itself**, so it never shows up in other apps' share menus without your decision. Your app owns the intent filter and forwards the image with `ImageScanActivity.intentForSharedImage(context, imageUri, sharedImageCount)`.

In your manifest, a small exported activity that receives `SEND` and `SEND_MULTIPLE` for images (the label is what users see in the share menu):

```xml
<activity
    android:name=".ShareImageActivity"
    android:exported="true"
    android:label="@string/share_image_activity_label"
    android:theme="@android:style/Theme.Translucent.NoTitleBar">
    <intent-filter>
        <action android:name="android.intent.action.SEND" />
        <category android:name="android.intent.category.DEFAULT" />
        <data android:mimeType="image/*" />
    </intent-filter>
    <intent-filter>
        <action android:name="android.intent.action.SEND_MULTIPLE" />
        <category android:name="android.intent.category.DEFAULT" />
        <data android:mimeType="image/*" />
    </intent-filter>
</activity>
```

The activity validates the first image and hands it over. Shared content is untrusted: accept only `content://` Uris.

```kotlin
class ShareImageActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = sharedImageUris(intent)
        val firstUri = uris.firstOrNull()
        if (firstUri == null || firstUri.scheme != "content") {
            finish()
            return
        }
        startActivity(ImageScanActivity.intentForSharedImage(this, firstUri, sharedImageCount = uris.size))
        finish()
    }

    private fun sharedImageUris(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else ->
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { listOf(it) }.orEmpty()
    }
}
```

Only the first image is read. When several were shared, the image screen tells the user so (`sharedImageCount`). The sample app's `ShareImageActivity` (label "Read with SenseScan" / "Leer con SenseScan") is the working reference.

### 6. Optional: read from the clipboard

Some apps offer **Copy** on an image but not **Share**. `ClipboardImageScanContract` (or `ImageScanActivity.intentForClipboardImage(context)`, if you prefer `StartActivityForResult`) opens the same image screen straight into clipboard mode, so you write no clipboard code of your own. It returns the same `ScanOutcome` as `ImageScanOutcomeContract`.

```kotlin
private val clipboardScanLauncher =
    registerForActivityResult(ClipboardImageScanContract()) { outcome -> handleScanOutcome(outcome) }

// on a button tap:
clipboardScanLauncher.launch(Unit)
```

- The clipboard is read only once the screen has window focus (Android 10+ requires it) and only when the user opened this mode or tapped **Paste from clipboard** on the image screen -- never in the background.
- The first item that is a `content://` Uri with an `image/*` type is read exactly like a picked image. Text, an empty clipboard or any other Uri is not an image.
- In clipboard mode the screen heading and window title read "Read code from the clipboard" ("Leer código del portapapeles"), not "Read a code from an image or file". With no image, the screen shows only "There is no image on the clipboard." and the toolbar's up arrow: **Choose another image or file** and **Paste from clipboard** are hidden there, since they make no sense on an empty clipboard. Every other outcome (an image with no code, several codes, a code found) keeps those two actions. Backing out (or Up) then returns `ScanOutcome.Cancelled`, not an error: it is the state of the user's clipboard, not a failure. An unreadable image is `ScanErrorReason.IMAGE_UNREADABLE`, as for a picked one.
- Android 12+ shows its own "pasted from your clipboard" notice; it cannot and should not be suppressed. SenseScan never logs clipboard contents or Uris.

### 7. Optional: open the gallery or the file picker directly

`ImageScanOutcomeContract` opens the image screen with two choices ("Choose from gallery" and "Choose a file"). If your own UI already knows which one the person wants, skip the extra screen with one of two contracts. Both return the same `ScanOutcome` as `ImageScanOutcomeContract`, and they are new classes, so nothing changes for code that already uses `ImageScanContract` or `ImageScanOutcomeContract` (a contract's input type cannot gain a parameter without breaking existing callers). `ImageScanActivity.intentForGallery(context)` and `intentForFile(context)` are the `StartActivityForResult` equivalents.

```kotlin
private val galleryScanLauncher =
    registerForActivityResult(GalleryImageScanContract()) { outcome -> handleScanOutcome(outcome) }
private val fileScanLauncher =
    registerForActivityResult(FileImageScanContract()) { outcome -> handleScanOutcome(outcome) }

// "Read from a photo" button:
galleryScanLauncher.launch(Unit)
// "Read from a file" button (images, PDF, Word, PowerPoint, Excel, LibreOffice):
fileScanLauncher.launch(Unit)
```

- The picker opens as soon as the screen appears. There are no choices to go back to, so backing out of that first picker ends the screen and returns `ScanOutcome.Cancelled`.
- After a read, the button says **Choose another image** (gallery) or **Choose another file** (file) and opens the same picker; backing out of it keeps the result on screen.
- The screen heading and window title read "Read a code from an image" (gallery) or "Read a code from a file" (file). On the two-choices screen it reads "Read a code from an image or file"; there, after a gallery pick it changes to "Read a code from an image", after a file pick or a shared document to "Read a code from a file", and it goes back to "image or file" when the choices come back.

## Details

### Result model

| Type | Meaning |
|---|---|
| `ScanResult(value, formatName, description, warnings, dni)` | `value` is the raw decoded payload -- what a host should act on. `formatName` is the localised barcode symbology name. `description`, when present, is the short spoken sentence SenseScan already built for typed content (a calendar event, a Wi-Fi network, a contact, a GS1 product, and so on) -- `value` there is a technical payload, not something to show. `warnings` is a list of `ScanWarning` (empty when there is nothing to warn about): see below. `dni` is a `ScanDni?`, set only when the code is the front-of-card barcode of a current Argentine DNI (`null` for everything else): see "Argentine DNI" below. Its `toString()` is redacted, since what was read can be personal. |
| `ScanDni(...)` | The parsed fields of a current Argentine DNI: `procedureNumber`, `surnames`, `givenNames`, `sex`, `documentNumber`, `copyLetter`, `birthDate` and `issueDate` (both `java.time.LocalDate`) and `cuilFragment` (`String?`). Personal data: its `toString()` is redacted. |
| `ScanWarning(kind, message)` | One warning about what was scanned: its link (a web link or a GS1 Digital Link) or, with `returnAtOnce`, the code itself. `kind` is a `ScanWarningKind` you can decide on; `message` is its sentence, already in SenseScan's language: the one SenseScan spoke and showed or, with `returnAtOnce`, one nobody has heard yet. |
| `ScanOutcome` | `Used(result)`, `ReadNotUsed` (a code was decoded and shown but the user backed out without tapping "Accept and go back"), `Cancelled` (nothing was ever read and nothing went wrong -- a cancelled picker, or leaving before a read), `Error(reason, message)` (the scan could not happen or found nothing, and SenseScan could tell why: see below). |
| `ScanOutcome.Error(reason, message)` | `reason` is a `ScanErrorReason` you can decide on; `message` is a ready-made sentence in SenseScan's language that you can show as is. |

#### Warnings

`ScanWarningKind` has one value per link warning, plus those that come only with `returnAtOnce` (above). Those of a link are `NOT_HTTPS`, `IP_ADDRESS`, `PUNYCODE`, `USER_INFO` (a hidden address before an "@"), `UNUSUAL_PORT`, `EMBEDDED_DOMAIN` (another domain named before the real one) and `LOOKALIKE_BRAND` (a name that looks like a well-known brand). The scan screens also speak them right after the result ("Attention: ..."), and `ScanResult.warnings` gives you the same sentences, in the same order, as data. Warnings travel inside the successful result on purpose: a host that only checks for success still receives a usable `value`. Whether to open the link, ask the user again or refuse it is your decision.

#### Argentine DNI

When the code is the PDF417 on the front of a **current** Argentine national identity card (DNI), SenseScan announces it as "Argentine DNI, <surnames> <given names>" and lists every field on its own labeled line (procedure number, surnames, given names, sex, document number, copy, date of birth, issue date), with the dates in the app's language. `ScanResult.dni` carries the same fields as data, so you do not have to parse `value` again.

- **Additive.** `value` is still the raw decoded payload, byte for byte, and `description` is the spoken sentence. A host that ignores `dni` behaves exactly as before. On the wire, the `dni` fields are separate extras that are written only for a DNI; the two dates are ISO `yyyy-MM-dd`, and a result missing any required one arrives with `dni = null` rather than half-filled.
- **Current front-of-card format only.** It is 8 or 9 `@`-separated fields with no leading `@`. Detection is strict: procedure number of 9 to 12 digits, document number of 7 or 8 digits, a copy of 1 or 2 letters, sex `M`, `F` or `X`, two real dd/MM/yyyy dates with birth before issue, non-empty names, and a 9th field (the optional `cuilFragment`) of exactly 3 digits. Anything else, and **older cards**, are read as plain text, as before. A near match is never guessed.
- **As read.** Names and `sex` are exactly as the barcode carries them: no accents, nothing "fixed". `cuilFragment` is not a full CUIL; it is returned but never announced.
- **Privacy.** The data is personal. SenseScan never logs it (not even a hash or a length), never sends it anywhere (no product lookup, no network), and stores nothing beyond the last result the screen already holds. **Copy** puts the sentence and the labeled lines on the clipboard, with the two dates in the regional numeric form like every copied date (see Copy below), and marks the clip sensitive (`ClipDescription.EXTRA_IS_SENSITIVE` on Android 13 and later), so the system clipboard preview does not show it. The sample app's "Last result" line shows "Argentine DNI" and the holder's surnames and given names, never a number. What your app does with `dni` is your responsibility: do not log or store it without a reason.

#### More kinds of code (1.4)

These are announced in the spoken and shown sentence and in the labeled detail lines. None of them adds a field to `ScanResult`: `value` stays the raw payload and `description` the sentence, so a host that ignores them behaves exactly as before. A malformed payload of any of them is read as it was before (plain text, or a web link).

- **Text in a one-dimensional barcode.** Text read from Code 128, Code 39, Code 93, Codabar or ITF is announced with "This code does not identify a product. It is usually a serial number or an internal code."
- **GS1 DataBar and MaxiCode.** ML Kit cannot read them, so they come only from the ZXing fallback (images and the live retry). A GS1 DataBar Expanded element string goes through the GS1 parser; a GS1 DataBar-14 with 14 digits is a product number.
- **Email and text message codes.** The subject and body of a `mailto:` code, and the message of an SMS code, are kept in the sentence, the details and Copy. There is still no action button.
- **US and Canadian driver's licenses** (AAMVA PDF417). The sentence has only the type and the name; every other field is in the details, with dates in the app's language (the US writes them MMDDCCYY and Canada CCYYMMDD, and both are handled). Treated as personal data exactly like the Argentine DNI: never logged (diagnostics say "personalData", even for a license-shaped payload that does not parse), the copy is marked sensitive, and the sample app's "Last result" line shows the type and the name, never a number.
- **Payment requests, announced only.** SenseScan reads and announces a SEPA credit transfer code (EPC069-12: beneficiary, IBAN, amount, reference), a Swiss QR-bill (creditor, IBAN, amount and currency, reference), the Argentine electronic invoice QR (ARCA, formerly AFIP: date, total with currency, issuer CUIT; the receiver is not announced) the Spanish invoice verification QR (VERI*FACTU, an `https` link to the AEAT service: date, total in euros, issuer NIF) and the Chilean SII electronic stamp (the PDF417 of a boleta or factura: only the `DD` fields are read and the signature is not checked; date, total in Chilean pesos, issuer RUT; the receiver is not announced, and the diagnostics log such a payload as "personalData" because it carries the receiver's RUT and name). It never pays or transfers. An invoice keeps an "Open link" action to the official page, with the usual link warnings.

#### Errors

| `ScanErrorReason` | When |
|---|---|
| `CAMERA_PERMISSION_DENIED` | The user denied the camera permission on the live scan screen. |
| `IMAGE_UNREADABLE` | The image scan screen could not open the chosen image. |
| `NO_CODE_FOUND` | The image was read, but holds no code. |
| `NO_CAMERA` | The device has no back camera. The live scan screen says so and suggests reading from an image. |
| `CAMERA_FAILED` | The camera did not start or was taken away, for example because another app holds it. Another try may work. |

`ScanContract` and `ImageScanContract` are unchanged: they still return `null` for an error, like any other exit without a confirmed value.

#### Handle unknown kinds and reasons

Both enums may gain values in later versions. Always handle an unknown `ScanWarningKind` or `ScanErrorReason` with a default branch (`else`), and fall back to the ready-made `message`, so an update never leaves a warning or an error unhandled:

```kotlin
val blocking = result.warnings.any { warning ->
    when (warning.kind) {
        ScanWarningKind.LOOKALIKE_BRAND, ScanWarningKind.EMBEDDED_DOMAIN -> true
        else -> false
    }
}
```

Old results and results from older versions parse without the new extras: `warnings` is empty, and a cancellation stays `Cancelled`.

Both contract pairs (`ScanContract`/`ImageScanContract` and their `*OutcomeContract` counterparts) parse the same wire format, produced only when the user taps "Accept and go back", or by a contract with `returnAtOnce` (**Copy** only puts text on the clipboard and produces no result). SenseScan never acts on scanned content itself -- it hands back the confirmed value and leaves what to do with it to your app. On 2026-11-11 the button was renamed from "Use this code" to "Accept and go back": testers found "Use this code" confusing, because the button confirms the result, while the back arrow discards it.

### Language opt-in

SenseScan's screens and voice have their own language choice (System language / English / Spanish), independent of your app's locale and of the phone's -- it does not change your app's own language. Every `:ui-android` screen resolves it in its own `attachBaseContext`. Your app is not required to follow it, but the sample app opts its main screen in, the same way any activity can:

```kotlin
private var appliedLanguage: SenseScanLanguage = SenseScanLanguage.SYSTEM

override fun attachBaseContext(newBase: Context) {
    val applied = SenseScanLanguage.wrapAndRemember(newBase)
    appliedLanguage = applied.choice
    super.attachBaseContext(applied.context)
}

override fun onResume() {
    super.onResume()
    if (SenseScanLanguage.isStale(appliedLanguage, this)) {
        recreate()
        return
    }
}
```

`SenseScanLanguage.wrap(context)` is the simpler one-shot form when the `isStale` staleness check is not needed.

### Theme opt-in

SenseScan's screens also have their own appearance choice (System / Dark / Light), independent of your app's and of the phone's dark mode. It is applied to each SenseScan activity only, through AppCompat's per-activity night mode, and never calls `AppCompatDelegate.setDefaultNightMode`, so your app's own screens keep their appearance unless you opt in. An `AppCompatActivity` opts in by calling `SenseScanTheme.applyTo(this)` before `super.onCreate`, and can recreate itself when the choice changes with `SenseScanTheme.isStale`:

```kotlin
private var appliedTheme: SenseScanTheme = SenseScanTheme.SYSTEM

override fun onCreate(savedInstanceState: Bundle?) {
    appliedTheme = SenseScanTheme.applyTo(this)
    super.onCreate(savedInstanceState)
}

override fun onResume() {
    super.onResume()
    if (SenseScanTheme.isStale(appliedTheme, this)) recreate()
}
```

### Text size

SenseScan's screens use 16sp for body text and button labels (the platform default is 14sp), and their toolbars grow with the system font size so the title is never clipped. Toolbar titles are 20sp, so they follow the system font size too (AppCompat's own toolbar title is 20dp and does not). This is set in `Theme.SenseScan` and in SenseScan's own layouts only. Settings section headings are 18sp bold. Your own screens and theme are unaffected.

### Colors

SenseScan's screens use their own palette, in light and in dark: a light blue-white window, dark reading text, filled blue buttons, a darker orange accent for dialog buttons, checked radio buttons and the focus ring, opaque switches, a visible keyboard focus ring on buttons, switches and radio buttons, and a white up arrow on every toolbar. Every text pair reaches 4.5:1 and every meaningful mark 3:1. The palette is defined only in `Theme.SenseScan` and its resources (`colors.xml`, `values-night/colors.xml`, the button, switch and focus ring drawables). Your own screens and theme are unaffected, and so are the colors you set on them.

### Use, adapt or replace the screens

There are three ways to use SenseScan in an Android app:

1. **Use the screens as they are.** The fastest way, described in the quick path above. Guidance and accessibility are already solved. Your app can choose the language, the light or dark theme, the sounds, the vibration and the voice.
2. **Adapt the screens.** For your own colors, define colors with the same names as the ones in `ui-android/src/main/res/values/colors.xml` and `values-night/colors.xml` in your app: Android gives your app's resources priority. Define both the light and the dark values. Keep the contrast, 4.5:1 for text and 3:1 for controls. Those names are not a stable interface, so check them when you update. For a different layout, change the code of `:ui-android`; you then keep your changes up to date yourself.
3. **Build your own screens.** Use the modules under them directly:
   - `CodeScanner` (camera) and `ImageCodeReader` (images), from `:scanner-android`.
   - `ToneRenderer`, `HapticRenderer` and `SpeechRenderer`, from `:feedback-android`.
   - `GuidanceStateMachine` and the reading of what a code means, from `:guidance-core`.

For your own screens, add these lines to the `dependencySubstitution` block:

```kotlin
        substitute(module("com.sensescan:scanner-android")).using(project(":scanner-android"))
        substitute(module("com.sensescan:feedback-android")).using(project(":feedback-android"))
        substitute(module("com.sensescan:guidance-core")).using(project(":guidance-core"))
```

And these to your app's dependencies:

```kotlin
    implementation("com.sensescan:scanner-android")
    implementation("com.sensescan:feedback-android")
    implementation("com.sensescan:guidance-core")
```

Your app then connects those parts and is responsible for the accessibility of its screens: names and roles for every control, focus on the result, and every spoken hint also as visible text. `ScanActivity` is a complete example.

### Sample apps as a reference

`:sample-host` is the smallest app that embeds SenseScan, to copy from: one screen that opens the camera, an image or the settings, and shows the answer. It is written in Jetpack Compose, and shows how a screen reader hears the answer once that screen is back in front. Of SenseScan it uses only `:ui-android`; Compose and `androidx.activity` are its own. SenseScan's screens use views, so an app without Compose does not need to add it. Its texts are in English and Spanish.

`:app` is the SenseScan app itself, a complete host. `MainActivity` (the home screen) launches the scan contracts and `ChannelSettingsActivity`, and opts into `SenseScanLanguage` and `SenseScanTheme`. `PracticeActivity` is the tuning bench (tones, vibration, voice and a device capability report, one line per item) and opts in the same way. `ShareImageActivity` accepts an image shared from another app (`image/*`) and reads it with the same image scanner.

### Settings screen

`ChannelSettingsActivity` is the ready-made screen for the search sound (high, low or none), guidance tones, vibration, flashlight mode, voice/rate/volume, audio channel, language, theme, and the product-lookup switch. It is a public activity; launch it by `Intent` like any other:

```kotlin
startActivity(Intent(this, ChannelSettingsActivity::class.java))
```

It is optional: an app that prefers its own settings screen can skip it and change the same settings from code (see "Settings from code" below).

### Help and Settings icons in the scan toolbar

Since 2026-11-12 the toolbar of `ScanActivity` and `ImageScanActivity` ends with two icon buttons, in this order: **Help** (a question mark) and **Settings** (a gear, at the far end). Each is at least 48dp and labeled for TalkBack. **Settings** opens `ChannelSettingsActivity` and replaces the "Settings" button that used to sit in the camera screen's content; the image screen gains it, and both screens apply a changed language or theme when you come back. Neither icon takes the screen's first TalkBack focus: it still goes to the screen heading.

**Help** appears only when your app supplies a help screen. Declare the library's action on one of your own activities:

```xml
<activity android:name=".MyHelpActivity" android:exported="false">
    <intent-filter>
        <action android:name="io.github.martinbalda.sensescan.action.HELP" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
</activity>
```

The constant is `SenseScanHelp.ACTION_HELP`. SenseScan resolves it with `Intent(ACTION_HELP).setPackage(packageName)`, that is, inside your own package only, so the activity can stay unexported. If nothing resolves, the Help icon is hidden and only Settings shows. There is no change to `ScanResult` or to the contracts. The sample app declares the action on `HelpActivity`, its in-app guide.

### Settings from code

`SenseScanSettings` reads and changes SenseScan's settings without `ChannelSettingsActivity`, for example to build your own settings screen or to choose different starting values:

```kotlin
val settings = SenseScanSettings(context)

settings.language = SenseScanLanguage.SPANISH
settings.theme = SenseScanTheme.DARK
settings.channels = GuidanceChannels(guidanceTones = true, searchPing = false, haptics = true, voiceGuidance = true)
settings.torchMode = TorchMode.AUTOMATIC
settings.speech = SpeechSettings(rateHundredths = 150, volumeTenths = 8)
settings.audioChannel = AudioChannel.MEDIA

if (settings.isProductLookupEnabled()) settings.disableProductLookup()
```

Settings available:

- `language` (`SenseScanLanguage`) and `theme` (`SenseScanTheme`).
- `channels` (`GuidanceChannels`): guidance tones, search ping, vibration and voice guidance.
- `torchMode` (`TorchMode`).
- `speech` (`SpeechSettings`): voice, rate and volume. It uses the same model and storage as `SpeechSettingsStore`. `voiceEngine` is the package of the text-to-speech engine the voice belongs to (null: the system default engine); the settings screen lists every installed engine's voices in one list, and `SpeechRenderer.loadAllVoices` gives the same list if you build your own. The library's manifest declares the `TTS_SERVICE` query that listing needs on Android 11 and later.
- `audioChannel` (`AudioChannel`, in `com.sensescan.guidance.audio`): the channel SenseScan's own voice and tones play on, and so the system volume that controls them. `ACCESSIBILITY` (the default) is the volume TalkBack uses; `MEDIA` suits a screen reader that speaks on the media volume, such as Jieshuo. Vibration does not depend on it. The low-volume notice reads the chosen volume. `SpeechRenderer.setChannel` and `ToneRenderer.channel` take it if you build those renderers yourself; both default to `ACCESSIBILITY`.
- `searchSound` (`SearchSound`, in `com.sensescan.guidance.audio`): which sound the search makes while no code is in view. `HIGH` (the default) is the synthesized ping; `LOW` is a low wood block, for people who find the ping too sharp. Whether it sounds at all is the search ping in `channels`; the settings screen's "No sound" turns that off and keeps this value. `ToneRenderer.loopSample` plays a recorded sample (mono, 44.1 kHz, not empty: an empty array is refused) if you build the renderer yourself.
- Product lookup: `isProductLookupEnabled()` and `disableProductLookup()` only.
- Saved products: `clearSavedProducts()` deletes the products, the names and the temporary PDFs SenseScan saved on the phone (see "Saved products" below).

Values are stored exactly as if the user had chosen them on the settings screen, and an invalid value can never be stored: `GuidanceChannels` refuses guidance tones, vibration and voice guidance all off, and `SpeechSettings` refuses an out-of-range rate or volume (both throw `IllegalArgumentException` when built).

A change applies when SenseScan screens resume. A SenseScan screen that is already open picks up a new language or theme by recreating itself, and reloads channels, flashlight mode, speech and the audio channel, when the user comes back to it.

Product lookup can be read and turned off, never turned on, from code. Turning it on sends barcode digits to a third party (Open Food Facts), so it stays the user's own choice on SenseScan's settings screen. `ChannelSettingsActivity` remains optional: expose it if you want users to be able to opt in there.

### Permissions and manifest merge

Each module declares only what it needs, merged automatically into your app's manifest:

| Permission / feature | Declared by | Why |
|---|---|---|
| `android.permission.CAMERA` | `:scanner-android` | Live guidance. `ScanActivity` requests it at runtime itself -- you do not need to request it yourself before launching `ScanContract`. |
| `android.permission.VIBRATE` | `:feedback-android` | Haptic guidance and confirmation patterns. Normal permission, no runtime prompt. |
| `android.permission.INTERNET` | `:ui-android` | Product lookup only -- never used while the setting is off. |
| `android.hardware.camera` / `android.hardware.camera.any` (both `required="false"`) | `:scanner-android` | Declared explicitly so a device without a camera can still install an app that merges this module. |

`minSdk` is 26 across every Android module; `compileSdk` is 36; the app module targets `targetSdk` 36. The toolchain is JDK 21, for Java 17 bytecode (Kotlin 2.5.0, AGP 9.4.1).

### Edge-to-edge and system bars

From `targetSdk` 35 Android draws apps edge to edge, and at 36 an app cannot opt out. SenseScan's screens (`ScanActivity`, `ImageScanActivity`, `ChannelSettingsActivity`) apply the system bar and display cutout insets themselves, as padding on their content, whatever `targetSdk` your app has. You do not need to add insets handling for them, and they keep their content clear of the status bar, the navigation bar and cutouts. Each screen calls `enableEdgeToEdge()` from `androidx.activity`, which `:ui-android` now depends on directly.

The camera and image screens have no action bar, whatever your theme: each declares `Theme.SenseScan.NoActionBar` and draws its own toolbar with only the up arrow ("Navigate up" / "Navegar hacia arriba"). The toolbar has no title text, because each screen title is the first heading of its content and TalkBack should read it once. Up behaves exactly like the system back, including the result your launcher receives (`Cancelled`, an `Error`, or `ReadNotUsed`). Nothing to configure and no change to your own screens. Each screen also sets its own window title (what TalkBack announces when the screen opens) in SenseScan's language, not the manifest label's, which Android resolves with the phone's language. `ChannelSettingsActivity` draws its own toolbar too.

Once `ScanActivity` has read a code, the camera is off, so its **Flashlight** and **Sounds** switches are hidden and the frozen preview is marked not important for accessibility (it is no longer "Live camera preview"). **Scan again** is there only then, with the list of several codes, or when the camera did not start; while scanning it is hidden. It brings the switches back with their real state and makes the preview live again. The live preview is a `SurfaceView` whose last frame redraws stretched when the screen scrolls, so on a result `ScanActivity` captures the current frame (`PreviewView.getBitmap()`) as the read is accepted, shows it in an image view of the same size with a fixed center-crop scale (the look of the preview) and hides the preview. The image is not important for accessibility either. **Scan again** hides the image, drops the bitmap and shows the live preview again. If no frame could be captured, both stay hidden rather than show a stale surface. After a rotation on a result the still image is gone (the bitmap is never saved) and neither view shows: the result text and its actions are all that remains of that area. Nothing changes for the result your launcher receives.

The **Flashlight** switch always matches the real flashlight. Reading a code stops the camera, which turns the flashlight off, so **Scan again** used to start unlit even if the user had lit it. Now a flashlight state the user chose with the switch during the visit is chosen again on every new scan, and when they come back from another screen or rotate the phone. The flashlight mode in Settings still decides the rest: **Always on** lights every new scan by itself, **Automatic** lights it only when the frames stay dark, and **Off** never lights it by itself. Changing the flashlight mode in Settings drops the user's earlier choice. On a low battery (below 20% and not charging, or plugged in) the app never lights the flashlight by itself: **Always on** starts unlit and **Automatic** stays off in the dark, and in both the app says once per scan that the flashlight was not turned on, in a modal dialog titled "Battery low" (an accessibility heading) with the message and one **OK** button. With **Always on** it appears when the camera screen starts, before any guidance; with **Automatic**, when the darkness rule would have lit the flashlight. The search is paused behind it (no tone, haptics or voice) and resumes when it is closed; TalkBack reads the dialog itself, so the app does not announce or speak it. **Scan again** starts a new scan that shows it again, and a rotation does not show it twice. **Off** shows nothing. The **Flashlight** switch still works by hand whatever the battery level: when it is turned on while the battery is low, the flashlight lights and a plain text line "Battery low: 15%" appears right below the switch (announced once, not a live region). It disappears when the flashlight is turned off, when the scan ends, or when a later battery read finds the battery no longer low. The level is read from the sticky battery broadcast, which needs no permission, when the scan starts and again when the darkness rule would fire; it is never logged. Every request to the camera is logged at debug level under the tag `SenseScanTorch` (`requested=true|false reason=...`, never any scanned content), so it can be compared with `adb shell dumpsys media.camera`.

When a product code (EAN/UPC or GS1 GTIN) is read while product lookup is off and nothing is saved for it, the result details of `ScanActivity` and `ImageScanActivity` also show "Product lookup is off." and a **Turn on in Settings** button. It is a button, not a link, because it opens another screen of the app. The hint is shown, never spoken. The button opens `ChannelSettingsActivity` scrolled to the product lookup section, with that section's heading in accessibility focus; the section now sits right after the guidance channels. A host that wants the same shortcut can start `ChannelSettingsActivity` with the boolean extra `com.sensescan.ui.EXTRA_SETTINGS_SCROLL_TO_LOOKUP`. When the user turns lookup on there and comes back to the result, the screen re-checks the setting as it resumes: the hint and the button are dropped and the product is looked up as for a fresh read (the same details and the same spoken sentence). If lookup is still off, nothing changes and nothing is said. Nothing changes for the result your launcher receives.

The result text is selectable and both result screens have a **Copy** button. On `ScanActivity` and `ImageScanActivity` the decoded sentence and every detail line can be selected with the system selection handles. **Copy** sits right after **Accept and go back** (see "Order of a single result" below) and puts the decoded content on the clipboard first, then every detail line the result shows at that moment, one item per line, as plain text in SenseScan's language: for a product, the name, brand and quantity once the lookup has answered; for a GS1 code, the expiration date and the other fields. Every date (a birthday, an event, a GS1 expiration or best-before date, the DNI dates) is copied in the regional numeric form, such as `01/02/1990` in Spanish Argentina or `02/01/1990` in US English, so it pastes cleanly into a form or a spreadsheet; the screen and the voice keep the long or medium form, which TalkBack reads well. The "Product lookup is off." hint is never part of it. The one exception is a Wi-Fi network whose code carries a password: Copy then adds it as the last line, labeled ("Password: ..."), and marks the clip sensitive (`ClipDescription.EXTRA_IS_SENSITIVE` on Android 13 and later, the same key as a plain extra on older versions, where it is ignored) so the system hides the clip preview. An open network copies as before, with a plain clip. A two-step verification setup code (`otpauth://`) copies its service and account, never its secret key, on a sensitive clip; the key is copied only from the **Show secret key** dialog. A Google Authenticator export (`otpauth-migration://`) copies only its sentence and format, also on a sensitive clip. So does the QR a computer shows to sign in with a passkey from a phone (`FIDO:/` and digits): it is announced as "Passkey sign-in code. It lets you sign in to an account on a computer using your phone. It works only once and expires in a few minutes", and its digits are never spoken, shown or copied; only **Sign in with this code** hands them to the system. On `ImageScanActivity` **Copy** now shows whenever a code was read (it used to appear only for a shared image, where it replaced **Accept and go back**, and it copied the raw value only); for a shared image with no caller waiting it is still the only confirm action. After copying, the screen says "Copied to the clipboard." through TalkBack when it is on and with the app voice otherwise, without replacing the result on screen. Copy does not change the result your launcher receives, and SenseScan never logs the copied text.

If `ScanActivity` has searched for about 15 seconds with no code detected, it says once "No code found yet. Move the phone slowly or turn the product." ("Todavía no encuentro ningún código. Mueve el teléfono despacio o gira el producto." in Spanish). It is delivered like the first-time hint: through TalkBack when it is on, with the app voice otherwise. The same text is also shown on screen, as plain text below the camera preview (so it is readable on a braille display); it is not a live region, so it is announced only once, and it is removed when a code is read, when a result replaces it, and when a scan starts or **Scan again** is pressed. The count runs only while nothing is detected: if a code is seen first, it starts over from the moment the search loses it, so a person who loses the code later can still hear it once. It is said once per scan, and **Scan again** (or coming back to the screen) allows it again. The same timing rule is available to hosts that build their own screen as `NoCodeHint` in `:guidance-core` (plain Kotlin, the clock is an argument). Nothing changes for the result your launcher receives.

After a code is read, TalkBack's focus moves to the result: `decodedValueText` on `ScanActivity`, `imageScanOutcomeText` on `ImageScanActivity`. Without this, hiding the camera controls left focus on the toolbar's up arrow. TalkBack reads the result when it takes focus, so the result is not a live region, and with TalkBack on the app voice does not repeat it. When the same outcome comes again on the image screen and the focus is already there, it is announced instead.

When the camera reads **two or more different codes at once** (a package with both an EAN and a QR, say), `ScanActivity` no longer ends on whichever is nearest the center. The first frame that reads two or more opens a gathering window of about one second (`CodeGatherer.DEFAULT_WINDOW_MILLIS` in `:guidance-core`); until it closes, the single-code decision is held back, while tones, haptics and the target lock go on as before. A code counts only when the same format and value were read in at least two frames of the window, the same number of reads one code needs elsewhere (`ReadConfirmer`), but not necessarily consecutive ones, since the detector often drops one of several codes for a frame. When the window closes: with exactly one confirmed code, that code is read as a normal single result, as today; with two or more, the camera stops and the screen says how many it found ("2 codes found. Choose one." / "Se encontraron 2 códigos. Elegí uno.", the same plural as the image screen) and shows one button per code, labeled with its type and content, in the order first read. TalkBack focus lands on that sentence and TalkBack reads it; with TalkBack off the app voice says it. **Scan again** is there as always; **Accept and go back** and **Copy** are not, because nothing is chosen yet. Tapping a code shows its normal single result (details, product lookup, **Copy**, **Accept and go back**, **Scan again**). Leaving the list without choosing returns `Cancelled`; leaving after choosing returns `ReadNotUsed`; **Accept and go back** returns the chosen code. The result your launcher receives keeps its shape. A rotation keeps the list. Hosts building their own screen get the pieces as `CodeGatherer` in `:guidance-core` (plain Kotlin, the clock is an argument) and the `onSeveralDecoded` callback of `CodeScanner` (default: none, so existing callers are unaffected). The live ZXing fallback does not take part in a gathering window; a single code it reads while one is open is ignored. SenseScan never logs the scanned values.

The camera now analyzes frames at a higher resolution so dense QR codes (a vCard, for example) can be read live. `ImageAnalysis` used to set no size, and CameraX then gave about 640x480; `CodeScanner` now asks for the 720p class (`AnalysisResolution`, target 1280x720) with the same 4:3 aspect ratio as the preview, keeps the `KEEP_ONLY_LATEST` backpressure, and CameraX picks the closest supported size at or above the target (1440x1080 on both phones we measured, a Samsung A21s and a Moto G9 Plus), else the closest below it. That is about five times the pixels per frame, so each analysis costs more on a low-end phone: if frames come too slowly there, lower `AnalysisResolution.TARGET_WIDTH` and `TARGET_HEIGHT`. The cost can be read in logcat: every 30 analyzed frames `CodeScanner` logs one debug line under the tag `SenseScanPerf`, `analysis <width>x<height> avgMs=<average> frames=30`, with the frame size and the average time of those frames in milliseconds. That time runs from the start of the analysis until its result has been handled on the main thread, so it also includes main-thread queueing and the guidance work; it overstates the analysis alone. On the A21s it averaged about 40 ms (peaks near 80 ms while a code was being read), and on the G9 Plus about 25 ms. It never contains scanned content. The live ZXing crop is still capped at 800 px on its larger side (a larger crop is subsampled); a test decodes a dense vCard QR through that cap. Nothing changes for the result your launcher receives.

### Product lookup opt-in

Off by default. When the user turns it on in `ChannelSettingsActivity`, a confirmed GS1/retail barcode is looked up against Open Food Facts: only the barcode digits are sent, over HTTPS, with a short timeout. Nothing is sent while the switch is off, and nothing is logged beyond the outcome kind and how long the lookup took -- never the barcode itself.

**Order of a single result.** Since 2026-11-12, when one code is shown, `ScanActivity` and `ImageScanActivity` list their actions in one order, which is also the visual order and the focus order (TalkBack walks the screen top to bottom, with no traversal overrides): the result sentence, then the **primary action** (the large, filled button), then **Read details** when there are details, then the other actions for the kind of content, then the **Patient information** link when it arrives, then the personal-label buttons and their confirmation, then **Accept and go back** (where it is shown today), then **Copy**, then **Scan again** on the camera or **Choose another image or file** and **Paste from clipboard** on the image screen, and last the "Details". The **primary action** is the first action for the content: **Open link** (or **Open in <app>**) for a web link, a GS1 product with a link, and an Argentine or Spanish invoice; **Connect** for Wi-Fi (**Show password** follows **Read details**); **Add to contacts** for a contact (**Message on WhatsApp** follows **Read details**); **Add to calendar**; **Call**; **Sign in with this code** for a passkey sign-in code, which hands it to the system's own passkey screen (`ACTION_VIEW` with the `FIDO:/` address). A two-step verification setup code offers **Show secret key** after **Read details**, never as the primary action. Any other result has no action of its own, so the primary action is **Scan again** on the camera and **Choose another image or file** on the image screen, which then appears only once, right after the sentence. The patient information link arrives after the result is announced and is never the primary action, so the large button never changes under the user. With no code found, or an error, **Choose another** is the primary action and **Paste** stays secondary; the list of several codes and the first choice screen keep their buttons as they were, all secondary. Every result button has a touch target of at least 48dp and its text is sized in `sp`. The flashlight and sounds switches on the camera stay where they were. Focus behaves as before: after a code is read it goes to the result sentence, **Scan again** takes it to the screen title, saving, changing or deleting a name returns it to the sentence, and coming back from another app keeps it on the same button, because the buttons are not rebuilt when the screen resumes. Nothing changes in `ScanResult`.


**Collapsible details.** Since 2026-11-12 the "Details" heading on `ScanActivity` and `ImageScanActivity` is a toggle. It stays an accessibility heading, so heading navigation still lands on it, and it is announced as a button that says "expanded" or "collapsed" once. It offers no separate expand or collapse accessibility action, because TalkBack would then say the state twice; a double tap toggles it. It is at least 48dp tall and ends with a decorative chevron, up when the details show and down when they are folded. Collapsing hides everything under it: the identity, lookup and other detail lines, the lookup-off hint and **Turn on in Settings**. The actions above are never hidden or rebuilt, so TalkBack keeps its focus on the toggle. The details start expanded, and the last choice is remembered in a small private preferences file (`details_expanded_state`, key `expanded`) inside the host app, shared by both screens: it applies to every later result and survives rotation and restarts. Collapsing changes nothing else: **Read details**, the automatic reading in Settings and **Copy** still use every detail line, because they read the data, not the views. A result with no details has no toggle. Nothing changes in `ScanResult`.

**Order of the result details.** On `ScanActivity` and `ImageScanActivity`, under the "Details" heading, TalkBack reads: the format and the product code, then the lookup (name, brand or laboratory, quantity or prescription, the warnings of the package, source, or the one status line: not found, no internet, the database did not respond, lookup off, your label), and last the rest of the content's details (expiration, batch, serial number...). Since 2026-11-12 the personal-label buttons ("Save a name for this product" followed by "Scan the package text", or "Change name" and "Delete name") and their confirmation ("Name saved") are no longer in the details: they sit among the actions, above the details (see "Order of a single result" below). The lookup-off hint and **Turn on in Settings** stay in the details. **Copy** follows the order of the details. When the product has a name, the warnings of its package also end the result's sentence, so `ScanResult.description` may carry them after "Accept and go back"; they are not added to `ScanResult.warnings`. A product the database has but without a name is not "not found": the lookup shows "The database has this product, but without a name", then the brand and quantity it does have and the source, and the name button is offered. It is also offered when there was no answer (no internet, or the database did not respond), because saving a name and reading the package text need no connection. "Product not found." is only for a code the database does not know. **Scan the package text** opens the package-text screen (`PackageTextActivity`, internal) to turn the text printed on the package into the name: the camera on the camera screen, the same image on the image screen (not for a document, whose page image is not kept). It is not shown once a name is saved. The screen says "Name saved" when the user saved a name, and the expiration date it may read is said but never saved. Nothing changes in `ScanResult`. Since 2026-11-11 the two buttons say "Scan" because "read" elsewhere in the app means reading aloud, and "text" keeps "Scan text again" apart from the result's "Scan again".

### Saved products

A product that was found is saved on the phone, so a repeated scan is answered without a request, also offline and also while lookup is off:

- Only `Found` results are saved: the name, brand, quantity and package warnings, with the barcode number, the name language preference and the epoch **day** of the lookup (never a time). There is no scan count and no history. A not-found product is never saved.
- With lookup on and a connection, an entry 30 days old or less answers with no request; otherwise the product is looked up again. Without a connection, an entry of any age answers. With lookup off, an entry of any age answers and nothing is ever requested or saved.
- At most 500 entries are kept; the oldest day is dropped first.
- The data is one small private JSON file in `Context.noBackupFilesDir`, which Android never backs up or transfers, so your backup rules need no change. Uninstalling the app or clearing its storage removes it.
- `SenseScanSettings(context).clearSavedProducts()` deletes it, the same as "Clear saved data" on `ChannelSettingsActivity`. It also deletes the names the user saved and the PDFs SenseScan downloaded to open a link, but not the ones saved to Downloads. Call it, for example, from your own privacy screen. There is deliberately no API to read the saved products.
- If you ship a privacy policy, say that these products are saved on the phone; the SenseScan policy page is a model.

### Threading notes

You do not need to manage threading yourself to use the screens: `ScanActivity`/`ImageScanActivity` already run camera analysis, ML Kit, the ZXing fallback, and the product-lookup HTTP call off the main thread, and deliver every result back to the main thread before it reaches your `ActivityResultCallback`. If you build your own scan UI directly on `:scanner-android`'s `CodeScanner` or `ImageCodeReader` (both public), note that their callbacks are already posted to the main thread for you, but the decode work itself happens on background executors.

### Diagnostics

Diagnostic logs use the tag `SenseScanDiag` (plus `SenseScanPerf` for the analysis cost, see above) (`CodeScanner`, `VibrationSettingsProbe`) and, for product lookup, the tag `ProductLookupClient`. They log outcome kinds, counts, durations, and, for a decoded value, a hash and a length (except for an Argentine DNI or a driver's license, logged only as "personalData"), but never a scanned value, a barcode number, or personal content.

### Known limits

- `ImageScanActivity`'s ZXing retry (used when ML Kit's first pass finds nothing) decodes the picked image downsampled to at most 2048 px on its larger side before handing it to ZXing.
- Open Food Facts coverage is food-only and, per the project's own testing, thin on store-brand products in some regions; a lookup can return "not found" for a real product.
- Supported barcode symbologies (ML Kit, with the ZXing fallback for a subset ML Kit misses): QR Code, EAN-13, EAN-8, UPC-A, UPC-E, Code 39, Code 93, Code 128, Codabar, ITF, Data Matrix, PDF417 and Aztec.
- Argentine DNI: only the front-of-card barcode of the current card is read as structured data (see "Argentine DNI" above). Older cards are read as plain text.

## Checklist

- [ ] `:ui-android` (and its transitive `:guidance-core`, `:scanner-android`, `:feedback-android`) added as local Gradle modules.
- [ ] `ScanContract`/`ScanOutcomeContract` launcher registered as a property, before `STARTED`.
- [ ] `ImageScanContract`/`ImageScanOutcomeContract` offered somewhere reachable, if `ScanContract` is embedded directly.
- [ ] `ScanOutcome.Used` / `ReadNotUsed` / `Cancelled` / `Error` all handled distinctly.
- [ ] If you use `returnAtOnce`: the next screen is announced, and nothing is paid or opened without confirmation.
- [ ] `ScanResult.warnings` shown or acted on, and unknown `ScanWarningKind` / `ScanErrorReason` values handled with a default branch.
- [ ] If your app handles `ScanResult.dni` (a current Argentine DNI): treated as personal data, not logged or stored without a reason.
- [ ] Merged manifest reviewed: `CAMERA`, `VIBRATE`, `INTERNET` permissions are expected and acceptable for your app.
- [ ] Decided whether to receive images shared from other apps (your own `SEND` intent filter forwarding to `ImageScanActivity.intentForSharedImage`, accepting only `content://`).
- [ ] Decided whether to expose `ChannelSettingsActivity` to your users.
- [ ] Decided whether to change SenseScan's settings from code with `SenseScanSettings` (product lookup can only be turned off from code, never on).
- [ ] Decided whether your own screens should opt into `SenseScanLanguage` and `SenseScanTheme`.
- [ ] Verified with TalkBack on: content is announced, and any action still requires an explicit tap.

## Web links

Web links (`http` and `https`) that SenseScan opens, such as a scanned link after its confirmation, open in a Custom Tab: the page shows inside the app, with a close button to come back and "Open in browser" in its menu. If the phone has no browser with Custom Tabs, the link opens in the default browser, and if there is no browser at all, SenseScan says so. WhatsApp, the dialer, mail, Wi-Fi, contacts and calendar keep their own system intents. For this, `:ui-android` depends on `androidx.browser:browser`, which Gradle resolves for you.

After the confirmation and before opening the page, SenseScan asks the site what is at that address. A PDF of up to 25 MB is downloaded to your app's private cache, in `cacheDir/pdf`, and opened in the phone's PDF reader. Without a PDF reader, the person can save it to Downloads (Android 10 or later) or open the link in the browser. PDFs more than a day old are deleted when another one is downloaded, and `clearSavedProducts()` deletes them all.

A secure link to WhatsApp, Telegram, Instagram, Facebook, TikTok, X, LinkedIn or YouTube is announced by what it opens and whose it is, the same on Android and iOS: "WhatsApp chat with +5491112345678", with ", message …" when the link carries a pre-filled text, "Invitation to a WhatsApp group", "Telegram chat with @user", "Instagram profile @user", "Facebook page name", "LinkedIn profile", "YouTube channel @user" or "YouTube video". Only the network's own domain is recognized, so a look-alike or an unsecured link keeps its usual sentence and warnings, and a link with no clear shape (a single post, a share link) still says "Link to …". For these links the sentence no longer names the app that opens them; the details, the **Open in …** button and the confirmation still do.
