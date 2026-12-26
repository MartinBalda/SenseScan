[English](INTEGRATION-IOS.md) | Español

# Integrar SenseScan en iPhone

Esta es una guía para quien desarrolla aplicaciones para iPhone y desea agregar las pantallas de escaneo accesible de SenseScan a su propia aplicación. Para Android, consulte [`INTEGRATION.es.md`](INTEGRATION.es.md).

`ios/SampleHost` es la aplicación más pequeña que lo hace. GitHub Actions la compila usando solo lo que describe esta guía.

## Camino rápido

### 1. Agregar el paquete

Necesita iOS 16 o posterior, y una Mac con Xcode y JDK 17. Todavía no hay un paquete publicado: tenga el repositorio de SenseScan junto al suyo y compile una vez su núcleo compartido, desde la raíz del repositorio de SenseScan:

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

`ScanScreen` tiene su propia navegación y su botón **Cerrar**, y se cierra sola. Muéstrela a pantalla completa; no la agregue a su propia navegación.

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

## Detalles

### Resultado

- `value`, `formatName` (por ejemplo, "Código QR"), `description` y `warnings`. Cada `ScanWarning` tiene un `kind` para decidir y un `message` para mostrar.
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

if settings.isProductLookupEnabled { settings.disableProductLookup() }
settings.clearSavedProducts()
```

`GuidanceChannels` viene del núcleo compartido, así que este código también necesita `import SenseScanCore`. Además, rechaza que los tonos, la vibración y la voz estén desactivados a la vez: compruébelo antes de crearlo. Un escaneo ya abierto conserva los ajustes con los que empezó.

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

### Idioma

Las pantallas y la voz están en inglés o en español, según el idioma que iOS usa para su aplicación. En una aplicación que solo tiene inglés, SenseScan está en inglés aunque el teléfono esté en español: para tener los dos, agregue ambos idiomas a su aplicación, como hace `ios/SampleHost`.

## Lista de verificación

- [ ] `NSCameraUsageDescription` está en el Info.plist, en todos los idiomas de la aplicación.
- [ ] `HostApp.current` se define antes de la primera pantalla.
- [ ] La lectura desde una imagen se ofrece junto a la cámara.
- [ ] Se manejan los cuatro resultados posibles.
- [ ] Si la aplicación usa `dni`, lo trata como datos personales.
- [ ] Se comprobó con VoiceOver en un iPhone real: el simulador no tiene cámara.
