[English](INTEGRATION-REACT-NATIVE.md) | Español

# Integrar SenseScan en React Native

Esta es una guía para quien desea abrir las pantallas de escaneo accesible de SenseScan desde una aplicación en React Native, en Android y en iPhone.

El módulo, `react-native/sensescan`, abre las mismas pantallas nativas que la aplicación SenseScan y le entrega la respuesta a su JavaScript. La guía, los sonidos, la vibración, TalkBack y VoiceOver funcionan igual. `react-native/example` es la aplicación más pequeña que lo usa.

## Camino rápido

### 1. Agregar el módulo

Necesita React Native 0.89 o posterior. El módulo todavía no está en npm: tenga el repositorio de SenseScan junto a su aplicación e instálelo desde allí.

```bash
npm install ../SenseScan/react-native/sensescan
```

Indíquele a Metro dónde está, y que usa el React Native de su aplicación:

```js
// metro.config.js
const path = require('path');
const {getDefaultConfig, mergeConfig} = require('@react-native/metro-config');

module.exports = mergeConfig(getDefaultConfig(__dirname), {
  watchFolders: [path.resolve(__dirname, '../SenseScan/react-native/sensescan')],
  resolver: {nodeModulesPaths: [path.resolve(__dirname, 'node_modules')]},
});
```

### 2. Preparar Android

Compile SenseScan junto con su aplicación:

```groovy
// android/settings.gradle
includeBuild('../../SenseScan') {
    dependencySubstitution {
        substitute module('com.sensescan:ui-android') using project(':ui-android')
    }
}
```

En `android/build.gradle`, defina `minSdkVersion` en 26 o más, y use las mismas versiones del plugin de Android para Gradle y de Kotlin que SenseScan, que están en su `gradle/libs.versions.toml`: Gradle no compila juntas dos versiones del plugin.

SenseScan pide el permiso de la cámara por su cuenta.

### 3. Preparar el iPhone

Necesita iOS 16 o posterior, y una aplicación que use Swift Package Manager, como las aplicaciones nuevas de React Native. Con CocoaPods el módulo no funciona.

1. Compile una vez el núcleo de SenseScan, en una Mac, como indica [el paso 1 de la guía de iPhone](INTEGRATION-IOS.es.md#1-agregar-el-paquete). No agregue el paquete en Xcode: lo hace el módulo.
2. Defina iOS 16 o posterior como versión mínima de su aplicación (*deployment target*).
3. Agregue `NSCameraUsageDescription` a su Info.plist, en todos los idiomas de su aplicación. Sin ese texto, iOS cierra la aplicación cuando se abre la cámara.
4. En su carpeta `ios`, ejecute `npx react-native spm update`.

### 4. Abrir un escaneo

```tsx
import {openSettings, scanFromImage, scanWithCamera, type ScanOutcome} from 'react-native-sensescan';

<Button title="Escanear con la cámara" onPress={() => scanWithCamera().then(handle, notOpened)} />
<Button title="Leer desde una imagen o un archivo" onPress={() => scanFromImage().then(handle, notOpened)} />
<Button title="Configuración del escaneo" onPress={() => openSettings().catch(notOpened)} />
```

Ofrezca siempre la imagen junto a la cámara: no todas las personas pueden mover el teléfono sobre un código (WCAG 2.5.4).

### 5. Manejar el resultado

```tsx
function handle(outcome: ScanOutcome) {
  switch (outcome.type) {
    case 'used':
      // outcome.value is the content of the code: act on this.
      // outcome.description is the sentence SenseScan showed and said, when there is one.
      // outcome.warnings is what it warned about; empty when nothing.
      return use(outcome.value); // your own code
    case 'readNotUsed':
      return; // a code was read, but the person went back without accepting it
    case 'cancelled':
      return; // the person left before anything was read
    case 'error':
      return show(outcome.message); // or decide by outcome.reason
  }
}

function notOpened(error: {code?: string}) {
  // A second tap while SenseScan opens: the first one brings the answer.
  if (error.code !== 'alreadyOpen') show('SenseScan could not open.');
}
```

SenseScan nunca actúa por su cuenta sobre un código.

### 6. Hacer que el lector de pantalla diga la respuesta

Cada sistema necesita algo distinto, y `App.tsx`, en el ejemplo, hace las dos cosas:

- **Android:** ponga `accessibilityLiveRegion="polite"` en el texto, y cámbielo solo cuando su aplicación esté otra vez al frente, después de que `AppState` avise `focus`. TalkBack no dice un cambio hecho mientras SenseScan todavía se cierra.
- **iPhone:** VoiceOver no dice un texto porque haya cambiado. Lleve el foco hasta él con `AccessibilityInfo.sendAccessibilityEvent(view, 'focus')`, medio segundo después de que llega la respuesta.

Vacíe el texto cuando empieza un escaneo nuevo, para que el mismo código leído dos veces se diga dos veces.

## Volver enseguida, sin la pantalla del resultado

De forma predeterminada, SenseScan dice lo que leyó y espera a "Aceptar y volver". Si su aplicación pasa directamente a su propia pantalla siguiente, pida la respuesta enseguida:

```tsx
const outcome = await scanWithCamera({returnAtOnce: true});
```

`scanFromImage` también lo acepta. Si hay varios códigos, SenseScan igual muestra la lista, y se cierra apenas la persona elige uno.

- **Muestre las advertencias.** Nadie las escuchó todavía, y SenseScan no se detiene por ellas.
- **Diga qué sigue**, con un encabezado que reciba el foco o un texto que diga el lector de pantalla.
- **Pregunte antes de actuar.** Nadie aceptó todavía el código: pida confirmación antes de pagar, abrir un enlace o hacer algo que no se pueda deshacer.

## Detalles

### Advertencias y errores

- Cada advertencia tiene un `kind`, para decidir, y un `message`, para mostrar. Los tipos son `notHttps`, `ipAddress`, `punycode`, `userInfo`, `unusualPort`, `embeddedDomain` y `lookalikeBrand`, para un enlace sospechoso. Solo con `returnAtOnce`, también `hiddenCharacters`, `invalidAmount`, `expiredProduct`, `unreadableContent` y `partlyRead`.
- El `reason` de un error es `cameraPermissionDenied`, `noCamera`, `cameraFailed`, `imageUnreadable` o `noCodeFound`.
- Las próximas versiones pueden agregar otros: contemple siempre uno que no conozca.

### Cuando SenseScan no se puede abrir

La promesa se rechaza, con uno de estos valores en `error.code`:

- `alreadyOpen`: ya hay un escaneo abierto, por ejemplo después de un toque doble.
- `noScreen`: su aplicación no tiene ninguna pantalla abierta.
- `couldNotOpen`: el sistema no lo abrió.
- `closed`: solo en Android, la aplicación cerró la pantalla que abrió SenseScan.

### Lo que el módulo todavía no tiene

Los datos de un DNI argentino, el tema, el idioma y los ajustes desde el código están solo en las bibliotecas nativas. Consulte [la guía de Android](INTEGRATION.es.md) y [la guía de iPhone](INTEGRATION-IOS.es.md). La persona puede cambiar los ajustes en `openSettings()`.
