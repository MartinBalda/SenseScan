[English](INTEGRATION-IOS.md) | Español

# Integrar SenseScan en iPhone

Esta es una guía para quien desarrolla aplicaciones para iPhone y desea agregar las pantallas de escaneo accesible de SenseScan a su propia aplicación. Para Android, consulte [`INTEGRATION.es.md`](INTEGRATION.es.md).

`ios/SampleHost` es la aplicación más pequeña que lo hace. GitHub Actions la compila usando solo lo que describe esta guía.

## Camino rápido

### 1. Agregar el paquete

Necesita iOS 16 o posterior, y una Mac con Xcode y JDK 21. Todavía no hay un paquete publicado: tenga el repositorio de SenseScan junto al suyo y compile una vez su núcleo compartido, desde la raíz del repositorio de SenseScan:

```bash
./gradlew :guidance-core:assembleSenseScanCoreReleaseXCFramework
mkdir -p ios/SenseScanKit/Frameworks
cp -R guidance-core/build/XCFrameworks/release/SenseScanCore.xcframework ios/SenseScanKit/Frameworks/
```

Luego, en Xcode, elija **File → Add Package Dependencies → Add Local**, seleccione `ios/SenseScanKit` y agregue la biblioteca `SenseScanKit` a su aplicación. No necesita CocoaPods.

El núcleo no tiene versión para simuladores Intel. Para usar un simulador, defina `EXCLUDED_ARCHS[sdk=iphonesimulator*]` como `x86_64` en su target.

### 2. Explicar el uso de la cámara

Agregue `NSCameraUsageDescription` a su Info.plist, en todos los idiomas de su aplicación. Sin ese texto, iOS cierra la aplicación cuando se abre la cámara. SenseScan pide el permiso por su cuenta.

### 3. Configurarlo una vez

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

Con esto, SenseScan puede mantener la pantalla encendida al escanear, seguir la orientación y abrir la página de su aplicación en Configuración de iOS.

### 4. Abrir un escaneo

```swift
@State private var scan: ScanScreen.Source?

VStack {
    Button("Escanear con la cámara") { scan = .camera }
    Button("Leer desde una imagen o un archivo") { scan = .image }
}
.fullScreenCover(item: $scan) { source in
    ScanScreen(source) { outcome in handle(outcome) }
}
```

Ofrezca siempre la imagen junto a la cámara: no todas las personas pueden mover el teléfono sobre un código (WCAG 2.5.4).

Desde UIKit:

```swift
let screen = UIHostingController(rootView: ScanScreen { outcome in self.handle(outcome) })
screen.modalPresentationStyle = .fullScreen
present(screen, animated: true)
```

`ScanScreen` tiene su propia navegación y su botón **Atrás**, y se cierra sola. Muéstrela a pantalla completa; no la agregue a su propia navegación.

### 5. Manejar el resultado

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

SenseScan nunca actúa por su cuenta sobre un código. Muestre la respuesta como texto y lleve a ella el foco de VoiceOver, como hace `ios/SampleHost`.

#### Volver enseguida, sin la pantalla del resultado

De forma predeterminada, SenseScan dice lo que leyó y espera a "Aceptar y volver". Si su aplicación pasa directamente a su propia pantalla siguiente, pida la respuesta enseguida:

```swift
ScanScreen(source, returnAtOnce: true) { outcome in handle(outcome) }
```

Funciona con la cámara y con la imagen. La respuesta es el `.used` habitual: `value` es el código en sí, para que lo use su aplicación, y `description` es la frase que habría dicho SenseScan, para mostrarla.

- Con **un solo código**, siempre se cierra enseguida. Si hay varios, muestra la lista, porque alguien tiene que elegir, y se cierra apenas la persona elige uno.
- **Muestre las advertencias.** Nadie las escuchó todavía, y SenseScan no se detiene por ellas. Llegan en `warnings`, separadas del código, que está en `value`: un enlace sospechoso y, solo con esta opción, caracteres ocultos (`hiddenCharacters`), un importe que no es válido (`invalidAmount`), un producto vencido (`expiredProduct`), un código que no se pudo leer con seguridad (`unreadableContent`) y un documento que no se leyó entero (`partlyRead`).
- La persona siente la vibración de la lectura, si la tiene activada, y SenseScan no dice nada: al cerrarse, la frase quedaría cortada. No se busca el producto, así que `description` lleva el número del producto y no su nombre.
- **Diga qué sigue.** Su pantalla siguiente debe indicarle al lector de pantalla dónde está la persona, con un encabezado que reciba el foco o un texto que se anuncie.
- **Pregunte antes de actuar.** Nadie aceptó todavía el código. Muestre lo que se leyó y pida confirmación antes de pagar, abrir un enlace o hacer algo que no se pueda deshacer.

## Detalles

### Resultado

- `value`, `formatName` (por ejemplo, "Código QR"), `description` y `warnings`. Cada `ScanWarning` tiene un `kind` para decidir y un `message` para mostrar. Los tipos son `notHttps`, `ipAddress`, `punycode`, `userInfo`, `unusualPort`, `embeddedDomain`, `lookalikeBrand` y `other`, más los de `returnAtOnce`.
- `dni`: los campos de un DNI argentino vigente; nil para todo lo demás. Son datos personales: no los registre, ni los guarde sin un motivo. SenseScan no hace ninguna de las dos cosas.

### Errores

`ScanError.reason` es `cameraPermissionDenied`, `noCamera`, `cameraFailed`, `imageUnreadable` o `noCodeFound`. `message` es la frase que mostró SenseScan.

### Ajustes

Las personas llegan a los ajustes desde la pantalla de escaneo. `SettingsScreen()` muestra los mismos desde cualquier parte de su aplicación. Desde el código:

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

`GuidanceChannels` y `SpeechSettings` vienen del núcleo compartido, así que este código también necesita `import SenseScanCore`. Un valor que rechazan cierra su aplicación, así que compruébelo antes:

- `GuidanceChannels` rechaza que los tonos, la vibración y la voz estén desactivados a la vez.
- `SpeechSettings` acepta una velocidad de 100 (normal) a 500, en pasos de 25, y un volumen de 3 a 10. `voiceName` es el `identifier` de una `AVSpeechSynthesisVoice`, o nil para la voz predeterminada. Una voz elegida guía la cámara también con VoiceOver activado; la predeterminada habla solo mientras VoiceOver está desactivado. `voiceEngine` es solo para Android: déjelo en nil.

Un escaneo ya abierto conserva los ajustes con los que empezó.

SenseScan guarda sus ajustes y archivos aparte de los suyos.

### Búsqueda de productos

Está desactivada por defecto. Cuando está activada, SenseScan envía los dígitos del código de barras de un producto a Open Food Facts. Su aplicación puede desactivarla, nunca activarla: solo la persona puede hacerlo, en los ajustes.

### Ayuda

**Ayuda** aparece en la pantalla de escaneo solo si su aplicación la proporciona:

```swift
var app = HostApp(UIApplication.shared)
app.help = { AnyView(MyHelpView()) }
HostApp.current = app
```

### Códigos para iniciar sesión con una clave de paso

**Iniciar sesión con este código** aparece ante un código QR de inicio de sesión con clave de paso cuando define `HostApp.current` como se indica arriba. Al tocarlo, SenseScan entrega el código a iOS, que le pide confirmación a la persona. Para no mostrar el botón:

```swift
app.openPasskeySignIn = nil
```

### Contactos y calendario

**Agregar a contactos** aparece solo si su Info.plist tiene `NSContactsUsageDescription`. **Agregar al calendario** necesita `NSCalendarsUsageDescription` antes de iOS 17, y nada desde iOS 17. Sin esos textos, SenseScan no muestra los botones, porque iOS cerraría su aplicación.

Conectarse a una red Wi-Fi escaneada todavía no está disponible para otras aplicaciones: la contraseña se puede copiar.

### Su propio lector

SenseScan encuentra el código y guía hacia él por su cuenta, y lo lee con Vision, de Apple. Si prefiere otro lector, como ML Kit, implemente `CodeReader` y defínalo antes del primer escaneo:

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

Cada `DetectedCode` tiene:

- `bounds`: dónde está, de 0 a 1, medido desde la esquina superior izquierda.
- `type`: el nombre que su lector le da al formato, para el registro.
- `value`: lo que dice, o nil cuando el lector encuentra un código pero todavía no puede leerlo. En ese caso SenseScan guía hacia él y no termina el escaneo.
- `format`: su `BarcodeFormat`, como `.qrCode`, o nil si no lo conoce.

### Su propia pantalla

`ScanScreen` es el camino más rápido, y su guía ya está resuelta. Si construye su propia pantalla, el mismo paquete tiene dos bibliotecas más pequeñas, y puede agregar una o las dos:

- `SenseScanScanner`: la cámara guiada y la lectura de imágenes, documentos y el texto de un envase, como `:scanner-android` en Android.
- `SenseScanFeedback`: los sonidos, la vibración y la voz, como `:feedback-android`.

#### La cámara guiada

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

- La cámara sigue un código entre los que tiene a la vista y lo lee como `ScanScreen`, con sus fotos en alta resolución y su zoom. No muestra, dice ni reproduce nada.
- Su aplicación pide el permiso de la cámara, con `NSCameraUsageDescription` en su `Info.plist`.
- `setTorch` enciende la linterna. `onLuma` da el brillo de los cuadros, para `TorchPolicy`, del núcleo.
- `onZoomChange`, `onInterruption` y `onFailure` informan lo que la persona necesita saber: dígalo y muéstrelo.
- `StillImageReader.read(data)` da los códigos de un archivo de imagen: una lista vacía si no tiene ninguno, o nil si no es una imagen.
- `CodeReaders.make` pone su propio lector también aquí; consulte «Su propio lector» más arriba.

#### Documentos

`DocumentReader` lee los códigos de un PDF, página por página, y los de las imágenes que hay dentro de un archivo de Word, PowerPoint, Excel u OpenDocument.

```swift
import SenseScanCore
import SenseScanScanner

guard let kind = DocumentKind.of(fileURL) else { return readImage() } // no es un documento
do {
    // fuera del hilo principal: un archivo de la nube puede tardar
    let data = try await Task.detached { try Data(contentsOf: fileURL) }.value
    let scan = try await DocumentReader.read(data, kind: kind) { item, total in
        Task { @MainActor in showProgress(item, total) }
    }
    show(scan.codes.map { ($0.code.barcodeFormat, $0.code.value, $0.number) })
} catch let failure as DocumentFailure {
    showWhy(failure)
} catch {
    // El archivo no se abrió o la tarea se canceló.
}
```

- `DocumentKind.contentTypes` son los tipos que puede ofrecer en un selector de archivos. Un archivo elegido ahí es prestado: llame a `startAccessingSecurityScopedResource()` antes de leerlo.
- `number` es la página de un PDF, la diapositiva de una presentación o la imagen de cualquier otro documento, contadas desde 1; `scan.place` dice cuál. En una hoja de cálculo, `sheet` da la hoja y la celda.
- Un código repetido en varias páginas llega una sola vez, con la primera página en la que está. Si hay varios, no se elige ninguno por la persona.
- Lee hasta 50 páginas o 100 imágenes. `limitReached` dice que había más, y `skippedItems`, cuántas no se pudieron leer: avísele a la persona, porque ahí puede haber un código.
- `DocumentFailure` es `passwordProtected` (tiene contraseña), `unreadable` (no se puede leer) o `tooLarge` (demasiado grande).
- El progreso llega fuera del hilo principal. Cancelar la tarea detiene la lectura entre páginas, y entonces no da ningún resultado.

#### El texto de un envase

`PackageTextScanner` lee el texto impreso en un envase, en el teléfono, con la cámara o desde un archivo de imagen. Las líneas llegan de mayor a menor tamaño, así que el nombre del producto suele estar entre las primeras.

```swift
import SenseScanCore
import SenseScanScanner

let scanner = PackageTextScanner()
let stability = PackageTextStability()
previewLayer.session = scanner.session // su AVCaptureVideoPreviewLayer

scanner.onReading = { [weak scanner] reading in
    guard let lines = stability.feed(lines: reading.lines) else { return } // todavía cambia
    scanner?.stop()
    show(lines.map(\.text), reading.orientation)
}

guard scanner.start() else { return showNoCamera() } // cuando la persona permitió la cámara

// Desde un archivo de imagen:
let reading = await PackageTextScanner.read(imageData)
```

- La cámara da una lectura de cada cuadro, que puede no tener líneas. `PackageTextStability`, del núcleo, dice cuándo dejaron de cambiar; llame a su `reset()` antes de un nuevo `start()`.
- `orientation` dice hacia dónde estaba girado el texto, con el teléfono en vertical, para que pueda decirle a la persona cómo girar el envase.
- `onInterruption` y `onFailure` avisan si otra aplicación toma la cámara o si la cámara falla después de empezar: dígalo y muéstrelo.
- `read` da nil si la imagen no se abre, y una lectura sin líneas si no tiene texto.
- `setTorch` enciende la linterna mientras la cámara funciona, y `stop()` la apaga.
- El texto puede tener errores: deje que la persona lo revise. SenseScan nunca lo guarda en el registro.

#### Los sonidos, la vibración y la voz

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

- Los tonos y la voz suenan aunque el teléfono esté en silencio, y bajan el audio de otras aplicaciones hasta `deactivate()`.
- `haptics.play` reemplaza la vibración en curso: llámelo cuando cambie el estado o la proximidad, no en cada cuadro. `HapticDriver`, del núcleo, lo decide por usted.
- `speakGuidance` usa VoiceOver cuando está activado, salvo que la persona haya elegido una voz en los ajustes de su aplicación. `speak` usa siempre VoiceOver cuando está activado.
- `GuidanceSpeaker.installedVoices(for:)` da las voces para ofrecer.

Su propia pantalla es responsable de su propia accesibilidad.

### Idioma

Las pantallas y la voz están en inglés o en español, según el idioma que iOS usa para su aplicación. En una aplicación que solo tiene inglés, SenseScan está en inglés aunque el teléfono esté en español: para tener los dos, agregue ambos idiomas a su aplicación, como hace `ios/SampleHost`.

### Archivo de privacidad

Apple pide que cada aplicación explique por qué usa ciertas funciones de iOS, en un archivo llamado `PrivacyInfo.xcprivacy`. `SenseScanKit` trae el suyo, por sus ajustes (`CA92.1`) y por medir el tiempo entre lecturas (`35F9.1`), y no hace seguimiento. Su aplicación necesita un archivo propio si su código usa funciones de ese tipo. Si Apple igual le escribe por alguna de esas dos, copie en él las entradas de SenseScan.

Ese archivo no cubre lo que sale del teléfono. Si una persona activa la búsqueda de productos, los dígitos del código de barras van a Open Food Facts: téngalo en cuenta en su política de privacidad y en las respuestas de privacidad de App Store Connect.

## Lista de verificación

- [ ] `NSCameraUsageDescription` está en el Info.plist, en todos los idiomas de la aplicación.
- [ ] `HostApp.current` se define antes de la primera pantalla.
- [ ] La aplicación tiene su propio `PrivacyInfo.xcprivacy` si su código lo necesita, y su política de privacidad menciona la búsqueda de productos.
- [ ] La lectura desde una imagen se ofrece junto a la cámara.
- [ ] Se manejan los cuatro resultados posibles.
- [ ] Si la aplicación usa `returnAtOnce`, la pantalla siguiente se anuncia y nada se paga ni se abre sin confirmación.
- [ ] Si la aplicación usa `dni`, lo trata como datos personales.
- [ ] Se comprobó con VoiceOver en un iPhone real: el simulador no tiene cámara.
