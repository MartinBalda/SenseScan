[English](README.md) | Español

# SenseScan

SenseScan es un escáner accesible de códigos de barras y QR para personas ciegas o con baja visión. Sonido, vibración y voz guían la cámara hasta el código, sin necesidad de ver la pantalla, y una vez leído el código, su contenido se anuncia con palabras: un enlace con su dominio real y cualquier advertencia de phishing, una red Wi-Fi, una tarjeta de contacto, un evento de calendario, un código de pago, una solicitud de pago SEPA o QR-bill suizo, una factura electrónica argentina, una licencia de conducir de Estados Unidos o Canadá, un medicamento o producto con código Data Matrix (estándar GS1), con su fecha de vencimiento y su lote, una advertencia de marca imitada y, si el usuario lo activa, el nombre del producto.

Es una aplicación para Android, en [Google Play](https://play.google.com/store/apps/details?id=io.github.martinbalda.sensescan), y para iPhone, como [beta pública en TestFlight](https://testflight.apple.com/join/qrXvZMg2) (iOS 16 o posterior). Las dos partes se pueden incorporar en otra aplicación: Android, como módulos de Gradle, y iPhone, como un paquete Swift, `SenseScanKit`. Cada una tiene una aplicación mínima de ejemplo. Un módulo abre las dos desde React Native.

## Características

| Área | Qué hace |
|---|---|
| Guía en vivo | Búsqueda con la cámara: el paneo y el tono del audio, junto con la vibración, orientan el teléfono hacia un código y luego confirman una lectura estable antes de actuar. |
| Lectura desde una imagen | Lee un código que ya está en una imagen (elegida de la galería, o compartida desde cualquier otra aplicación con **Compartir → Leer con SenseScan**, o copiada y leída con **Leer código del portapapeles**), sin necesidad de mover la cámara, conforme a WCAG 2.5.4. |
| Contenido, no solo texto | Interpreta enlaces, Wi-Fi, contactos, eventos de calendario, códigos de correo y de mensaje de texto, códigos de pago EMV (incluido Pix de Brasil, con el monto en reales), UPI de India, avisos pagoPA de Italia, enlaces de pago de Bitcoin, Litecoin, Dogecoin, Ethereum y Solana (la dirección solo por sus últimos cuatro caracteres, con avisos si está dañada o si pide autorizar un contrato), SEPA (EPC) y QR-bill suizo, facturas electrónicas argentinas (ARCA), licencias de conducir de Estados Unidos y Canadá, códigos para configurar la verificación en dos pasos (su clave secreta solo con un toque explícito), GS1 DataBar y MaxiCode (peso neto y precio en GS1 DataBar Expanded), y códigos Data Matrix de medicamentos y productos (estándar GS1: vencimiento o consumo preferente, lote, número de serie), y pronuncia una oración real, no el contenido crudo. Un código de barras que solo contiene texto lo dice, avisa de caracteres ocultos en textos o enlaces, y nunca dicta un código de pago que no puede leer. |
| Seguridad de enlaces | Anuncia el dominio registrable real de un enlace (mediante la Public Suffix List, la lista pública de dominios, incluida en la aplicación) y advierte sobre un dominio engañoso incrustado o un dominio que imita a una marca conocida. Las advertencias se pronuncian justo después del resultado ("Atención: ...") y también se devuelven a la aplicación anfitriona como datos (`ScanResult.warnings`). |
| Anunciar primero, nunca actuar solo | El contenido escaneado solo se pronuncia o se muestra. Cualquier acción posterior (abrir un enlace, conectarse a una red Wi-Fi, agregar un contacto, agregar un evento, llamar a un número, iniciar sesión con un código de clave de paso) ocurre únicamente con un toque explícito, mediante la interfaz de confirmación del propio sistema. Un código de pago, una solicitud de pago o una factura solo se anuncia; nunca se actúa sobre él ni se paga. |
| Búsqueda de producto (opcional) | Desactivada por defecto. Al activarla, envía solo el número del código de barras a Open Food Facts para pronunciar el nombre, la marca y la cantidad del producto. |
| Accesible por diseño | Controles pensados primero para TalkBack, una voz propia que convive con TalkBack y una pantalla de ajustes para tonos, vibración, voz e idioma. |

## Probarlo

### Android

```bash
git clone https://github.com/MartinBalda/SenseScan.git
cd SenseScan
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

La pantalla de inicio de la aplicación de muestra se limita a lo que un usuario necesita: **Escanear con la cámara**, **Leer código de una imagen**, **Leer código del portapapeles** y el último resultado, y después un encabezado **Más opciones** con **Practicar sonidos y vibraciones**, **Configuración**, **Cómo usar SenseScan** y **Acerca de**. Una pantalla aparte, **Practicar sonidos y vibraciones** (`PracticeActivity`), es el banco de pruebas navegable con TalkBack: los encabezados nombran cada sentido (tono, vibración, voz) y el informe de capacidades del dispositivo es una lista que se lee línea por línea. La primera vez que se abre la pantalla de escaneo, indica una sola vez cómo mover el teléfono. La aplicación tiene su propio ícono de lanzador adaptativo, con una variante temática para Android 13 o superior.

### iPhone

Instale TestFlight, de Apple, y abra el [enlace de la beta pública](https://testflight.apple.com/join/qrXvZMg2) en el iPhone.

## Módulos

| Módulo | Función |
|---|---|
| `:guidance-core` | Kotlin puro: geometría, la máquina de estados de la guía, señales de audio y hápticas, el modelo de contenido (enlaces, Wi-Fi, contactos, eventos, pagos, facturas, licencias de conducir, productos con Data Matrix GS1), riesgo de enlaces, la Public Suffix List y detección de marcas imitadas. Es Kotlin Multiplatform: Android lo usa directamente y la aplicación para iPhone, como el framework `SenseScanCore`. |
| `:scanner-android` | CameraX y ML Kit, con ZXing como alternativa. `CodeScanner` para la guía en vivo, `ImageCodeReader` para una imagen fija. |
| `:feedback-android` | Renderizado de tonos, hápticos y voz (texto a voz). |
| `:ui-android` | Las pantallas listas para usar (`ScanActivity`, `ImageScanActivity`, `ChannelSettingsActivity`) y los `ActivityResultContract` con los que una aplicación anfitriona las lanza (`ScanOutcomeContract`, `ImageScanOutcomeContract` y los más simples `ScanContract`, `ImageScanContract`). Los resultados incluyen `ScanWarning` y los fallos, un `ScanErrorReason`. `SenseScanSettings` permite leer y cambiar los ajustes desde el código (la búsqueda de productos se puede leer o desactivar, nunca activar). |
| `:app` | Un ejemplo de aplicación anfitriona (pantalla de inicio) y un banco de pruebas pensado primero para TalkBack (`PracticeActivity`) para el mapeo sensorial. |
| `:sample-host` | La aplicación Android más pequeña que incorpora SenseScan, para copiar de ella. No se publica. |
| `ios/SenseScanKit` | La cámara, el sonido, la vibración, la voz y las pantallas listas del iPhone, un paquete Swift sobre el framework `SenseScanCore`. Lo usa la aplicación SenseScan y puede usarlo cualquier otra: `ScanScreen` abre el escaneo y devuelve un `ScanOutcome`. |
| `SenseScanScanner`, en el mismo paquete | La cámara guiada del iPhone y la lectura de imágenes, documentos y el texto de un envase sin las pantallas, como `:scanner-android` en Android. |
| `SenseScanFeedback`, en el mismo paquete | El sonido, la vibración y la voz del iPhone sin las pantallas, para una aplicación que construye las suyas, como `:feedback-android` en Android. |
| `ios/SampleHost` | La aplicación para iPhone más pequeña que incorpora SenseScan, para copiar de ella. No se publica. |
| `react-native/sensescan` | El módulo de React Native: abre las pantallas de SenseScan en Android y iPhone y le da la respuesta a JavaScript. Todavía no está en npm. |
| `react-native/example` | La aplicación en React Native más pequeña que usa el módulo, para copiar de ella. No se publica. |
| `proxy` | Un servidor pequeño que guarda el acceso a GS1 Argentina, para que ninguna aplicación lo lleve, y responde las búsquedas de productos. Las versiones publicadas no lo usan. Consulte su [README](proxy/README.md), en inglés. |
| `ios/SenseScan` | La aplicación para iPhone, en SwiftUI, con su extensión para compartir. No es un módulo de Gradle: XcodeGen genera su proyecto a partir de `project.yml`. |

Consulte [`docs/INTEGRATION.es.md`](docs/INTEGRATION.es.md) para incorporar los módulos de Android en su propia aplicación, y [`docs/INTEGRATION-IOS.es.md`](docs/INTEGRATION-IOS.es.md) para iPhone. Para React Native, en los dos, consulte [`docs/INTEGRATION-REACT-NATIVE.es.md`](docs/INTEGRATION-REACT-NATIVE.es.md).

## Arquitectura

Un núcleo compartido toma las decisiones. Cada aplicación se ocupa de su propia cámara, sonido, vibración, voz y pantallas.

- **Núcleo compartido (`:guidance-core`):** decide cómo guiar el teléfono hacia un código, qué significa el código, qué advertencias necesita y con qué palabras se anuncia. No maneja la cámara, el altavoz ni la pantalla. Android y iPhone usan el mismo núcleo, así que ambos dicen lo mismo.
- **Android:** tres módulos se apoyan en el núcleo, y la aplicación se apoya en ellos.
  - `:scanner-android` lee códigos con la cámara y desde imágenes.
  - `:feedback-android` reproduce los tonos, la vibración y la voz.
  - `:ui-android` reúne esos dos en pantallas listas para usar. Es el módulo que incorpora otra aplicación.
  - `:app` es la propia aplicación SenseScan, construida sobre `:ui-android`.
- **iPhone:** un paquete Swift está construido sobre el núcleo, y la aplicación sobre él.
  - `ios/SenseScanKit` tiene su propia cámara, sonido, vibración, voz y pantallas, escritos en Swift. Usa el núcleo como el framework `SenseScanCore`. La cámara es una biblioteca aparte, `SenseScanScanner`, y también el sonido, la vibración y la voz, `SenseScanFeedback`.
  - `ios/SenseScan` es la propia aplicación SenseScan, con la extensión que lee imágenes y documentos compartidos.
- **React Native:** `react-native/sensescan` abre las pantallas listas de cada sistema, `:ui-android` en Android y `ios/SenseScanKit` en el iPhone.
- **Servidor (`proxy`):** opcional. Consulta un producto en GS1 Argentina para una aplicación compilada con su dirección. La búsqueda de productos funciona sin él.

Desde la cámara hasta el anuncio:

1. El módulo de la cámara encuentra un código en la imagen.
2. El núcleo convierte su posición en una señal, y el teléfono la reproduce como sonido y vibración hasta que el código queda bien ubicado.
3. El núcleo interpreta el código leído: un enlace, un pago, un contacto.
4. La pantalla muestra el resultado, y el lector de pantalla o la voz de la aplicación lo anuncia. No ocurre nada más sin un toque.

Leer un código no requiere conexión. SenseScan usa la red solo para lo que la persona elige: la búsqueda de producto, desactivada hasta que la activa, y abrir un enlace.

El diagrama muestra qué parte usa a cuál, según lo descrito arriba.

```mermaid
flowchart TB
    accTitle: Arquitectura de SenseScan
    accDescr: La aplicación usa las pantallas de Android. Las pantallas usan los módulos de cámara y de señales, y ambos usan el núcleo compartido. La aplicación para iPhone usa el paquete SenseScanKit, que usa el mismo núcleo. El módulo de React Native usa las pantallas de Android y el paquete SenseScanKit. Las pantallas de Android y SenseScanKit pueden consultar un producto en el servidor proxy, que es opcional.
    app[":app<br>aplicación Android"] --> ui[":ui-android<br>pantallas"]
    ui --> scanner[":scanner-android<br>cámara e imágenes"]
    ui --> feedback[":feedback-android<br>sonido, vibración, voz"]
    scanner --> core[":guidance-core<br>decisiones y textos compartidos"]
    feedback --> core
    ios["ios/SenseScan<br>aplicación para iPhone"] --> kit["ios/SenseScanKit<br>cámara, sonido, voz, pantallas"]
    kit --> core
    rn["react-native/sensescan<br>módulo de React Native"] --> ui
    rn --> kit
    ui -. "opcional" .-> proxy["proxy<br>servidor para GS1 Argentina"]
    kit -. "opcional" .-> proxy
```

## Compilar y probar

```bash
./gradlew :guidance-core:jvmTest
./gradlew :scanner-android:testDebugUnitTest
./gradlew :feedback-android:testDebugUnitTest
./gradlew :ui-android:testDebugUnitTest
./gradlew :app:testDebugUnitTest
./gradlew :sample-host:testDebugUnitTest
./gradlew :app:assembleDebug :ui-android:lintDebug :app:lintDebug
```

GitHub Actions hace estas mismas comprobaciones en cada cambio propuesto ([`android-build.yml`](.github/workflows/android-build.yml)).

### Compilar para iPhone

La aplicación para iPhone necesita una Mac con Xcode 26, XcodeGen y CocoaPods:

```bash
./gradlew :guidance-core:assembleSenseScanCoreReleaseXCFramework
cd ios/SenseScan
mkdir -p ../SenseScanKit/Frameworks
cp -R ../../guidance-core/build/XCFrameworks/release/SenseScanCore.xcframework ../SenseScanKit/Frameworks/
xcodegen generate
pod install
```

ML Kit no tiene versión de simulador para Apple silicon, así que las pruebas en el simulador usan el proyecto sin los pods.

GitHub Actions compila y prueba la aplicación para iPhone cuando cambia su código ([`ios-build.yml`](.github/workflows/ios-build.yml)). Codemagic es una alternativa que se inicia a mano ([`codemagic.yaml`](codemagic.yaml)). Las dos pueden subir la aplicación a TestFlight, con las claves del dueño del proyecto.

### Versión de publicación de Android

Las versiones de publicación se firman con una clave de carga que se guarda fuera del repositorio. Cree `keystore.properties` en la raíz del proyecto (git lo ignora) con `storeFile`, `storePassword`, `keyAlias` y `keyPassword`, y ejecute:

```bash
./gradlew :app:bundleRelease   # app/build/outputs/bundle/release/app-release.aab, para Google Play
./gradlew :app:assembleRelease # app/build/outputs/apk/release/app-release.apk, para pruebas
```

Sin `keystore.properties`, las versiones de publicación quedan sin firmar y las de depuración no cambian.

## Colaborar

Consulte [CONTRIBUTING.md](CONTRIBUTING.md) para avisar de un problema o proponer un cambio, [SECURITY.md](SECURITY.md) para los problemas de seguridad y [CHANGELOG.md](CHANGELOG.md) para las novedades de cada versión. Están en inglés, pero puede escribir en español.

## Privacidad

- La búsqueda de producto está **desactivada por defecto**. Al activarla, se envía únicamente el número del código de barras escaneado a Open Food Facts, mediante HTTPS; nada más, y nada mientras permanezca desactivada.
- Los productos buscados se guardan en el teléfono durante 30 días (nombre, marca, cantidad, número del código de barras y el día), en un almacenamiento del que Android nunca hace copia de seguridad, para que un escaneo repetido funcione sin conexión y con la búsqueda desactivada. Se borran con **Borrar datos guardados** en Configuración o con `SenseScanSettings.clearSavedProducts()`. No hay historial de escaneos.
- En Android, después de que usted confirma un enlace, SenseScan le pregunta a ese sitio si lleva a un PDF. Si es así, el PDF se descarga en la caché privada de la aplicación y se abre en su lector de PDF. **Borrar datos guardados** también borra esos PDF.
- Los valores escaneados nunca se registran. Los diagnósticos registran solo tipos de resultado, duraciones y, cuando resulta útil, un hash y una longitud, nunca el contenido en sí.
- Sin analítica ni telemetría por parte de SenseScan. Google ML Kit, que lee los códigos en el dispositivo, envía a Google sus propios diagnósticos.
- Consulte la [política de privacidad](https://martinbalda.github.io/sensescan-privacy/es.html) completa ([fuente](docs/privacy/es.html)).

## Accesibilidad

- Pensada primero para TalkBack: cada control tiene etiqueta, está agrupado y anuncia su propio estado.
- En el iPhone, la aplicación está hecha para VoiceOver y sus resultados se pueden leer en una línea braille. También llegan a ella las indicaciones de la cámara, salvo que elija para ellas una voz de la aplicación. Los puntos siguientes describen la aplicación para Android.
- Anunciar primero, nunca actuar solo: el contenido siempre se pronuncia antes de que ocurra cualquier otra cosa, y toda acción (abrir un enlace, conectarse a una red Wi-Fi, agregar un contacto o evento, llamar a un número, iniciar sesión con un código de clave de paso) requiere un toque explícito y pasa por la confirmación del propio Android. Un código de pago solo se anuncia, sin ofrecer ninguna acción.
- El título de la pantalla de escaneo es un encabezado y recibe el primer foco de accesibilidad, y una sugerencia inicial se pronuncia una sola vez, a través de TalkBack cuando está activado.
- La voz propia de la aplicación (texto a voz) está diseñada para convivir con TalkBack en lugar de competir con él.
- Cada pantalla tiene una flecha para volver, y su título se anuncia al abrirse.
- Después de leer un código, el foco de TalkBack pasa directamente al resultado.
- Todo aviso hablado también se muestra en pantalla como texto o diálogo, para poder releerlo, con ayuda de una persona vidente o en una línea braille.
- El texto mide 16sp y los títulos de la barra superior 20sp, y todos crecen con el tamaño de letra del sistema. Los botones de la pantalla de inicio tienen cuatro niveles: la acción principal (**Escanear con la cámara**) es un botón relleno de al menos 64dp de alto con texto en negrita de 20sp; las acciones secundarias son botones con contorno de al menos 48dp de alto; las demás opciones son filas con ícono y flecha; **Acerca de** es solo texto. Los íconos son decorativos: el texto del botón transmite el significado.
- La pantalla de inicio tiene un encabezado visible **Más opciones**, que también es un encabezado de accesibilidad. En horizontal usa dos columnas: las acciones de escaneo y el último resultado a la izquierda, las demás opciones a la derecha. El orden de lectura sigue el orden visual.
- En la pantalla de inicio, las acciones de escaneo y el último resultado están sobre una tarjeta, y las filas de **Más opciones** sobre otra, con una superficie algo distinta de la del fondo, en modo claro y oscuro. Las tarjetas son solo agrupaciones: no reciben foco y el orden de lectura no cambia (2026-11-11).
- La guía se divide en partes cortas. **Primeros pasos** es una introducción de seis pasos que se abre sola la primera vez que se inicia la app, con **Omitir** y **Empezar**; una instalación que ya conoció la tarjeta de primer uso o la sugerencia hablada no la recibe. **Cómo usar SenseScan** ahora es un índice con un botón **Primeros pasos** y diez temas, uno por pantalla, y todos los temas menos el último terminan con un botón **Siguiente: <tema>** (2026-11-11).
- La pantalla de imagen muestra una miniatura de la imagen elegida. Como la imagen congelada de la cámara, es decorativa y TalkBack la omite. Se oculta cuando es un documento.
- Todo texto alcanza un contraste de 4,5:1 y todo control de 3:1, en modo claro y oscuro, con un recuadro de foco visible para el teclado en botones, interruptores y opciones.

## Idiomas y tema

Las pantallas y la voz de SenseScan pueden configurarse de forma independiente de la aplicación anfitriona: **Idioma del sistema** (por defecto, sigue el idioma de la aplicación anfitriona), **English** o **Español**. La apariencia tiene también su propia opción: **Sistema** (por defecto), **Oscuro** o **Claro**. Ambos ajustes se limitan a SenseScan y nunca modifican las pantallas de una aplicación anfitriona, salvo que esta lo adopte; consulte [`docs/INTEGRATION.es.md`](docs/INTEGRATION.es.md) (`SenseScanLanguage`, `SenseScanTheme`).

## Componentes de terceros

| Componente | Licencia | Notas |
|---|---|---|
| ML Kit (lectura de códigos de barras) | Términos de ML Kit de Google | Detección de códigos de barras en el dispositivo, de código cerrado. |
| AndroidX / CameraX | Apache License 2.0 | Solo en Android: captura de cámara y ciclo de vida. |
| ZXing (core) | Apache License 2.0 | Solo en Android: decodificador alternativo para códigos que ML Kit no detecta. |
| Public Suffix List | Mozilla Public License 2.0 | Incluida en `guidance-core`, con el encabezado intacto. |
| Open Food Facts | Open Database License (ODbL) | Consultado en vivo, solo cuando la búsqueda de producto está activada; no se incluye ningún dato. |

**Licencia:** Copyright 2026 Martín Baldassarre. SenseScan se distribuye bajo la [Apache License 2.0](LICENSE); consulte también [NOTICE](NOTICE). Los componentes de terceros indicados conservan sus propias licencias.

## Estado

Android: probada de extremo a extremo en dos teléfonos de gama media o baja, con Android 11 y Android 12. iPhone: beta pública, probada en un iPhone SE (2022) y en un iPhone 8 con iOS 16.
