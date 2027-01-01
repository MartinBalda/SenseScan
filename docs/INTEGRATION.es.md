[English](INTEGRATION.md) | Español

# Integrar SenseScan

Esta es una guía para quien desarrolla aplicaciones Android y desea agregar las pantallas de escaneo accesible de SenseScan a su propia aplicación. Se asume que la aplicación ya se compila con Gradle y Kotlin. Para iPhone, consulte [`INTEGRATION-IOS.es.md`](INTEGRATION-IOS.es.md).

## Camino rápido

### 1. Agregar los módulos

Todavía no hay un artefacto publicado: `:guidance-core`, `:scanner-android`, `:feedback-android` y `:ui-android` son módulos Gradle locales. Por ahora, la única forma de usarlos es tener el repositorio de SenseScan junto al suyo e incluir los módulos en su `settings.gradle.kts`, por ejemplo con una compilación compuesta:

```kotlin
// settings.gradle.kts
includeBuild("../SenseScan") {
    dependencySubstitution {
        substitute(module("com.sensescan:ui-android")).using(project(":ui-android"))
    }
}
```

Luego, dependa de `:ui-android` desde el módulo de su aplicación; este incorpora de forma transitiva `:guidance-core`, `:scanner-android` y `:feedback-android`:

```kotlin
// build.gradle.kts of your app module
dependencies {
    implementation("com.sensescan:ui-android")
}
```

### 2. Lanzar un escaneo

`:ui-android` expone `ScanContract` (devuelve `ScanResult?`, `null` en cualquier salida no confirmada) y `ScanOutcomeContract` (devuelve un `ScanOutcome` que distingue una cancelación simple de "se leyó un código pero no se confirmó"). Registre el lanzador como propiedad de la actividad o del fragmento, antes de que el anfitrión llegue a `STARTED`:

```kotlin
private val scanLauncher =
    registerForActivityResult(ScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }

// later, on a button tap:
scanLauncher.launch(Unit)
```

En Jetpack Compose, `rememberLauncherForActivityResult` (de `androidx.activity:activity-compose`) hace lo mismo, como muestra `MainActivity.kt` en `:sample-host`:

```kotlin
val scan = rememberLauncherForActivityResult(ScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }

Button(onClick = { scan.launch(Unit) }) { Text("Scan") }
```

### 3. Manejar el resultado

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

#### Volver enseguida, sin la pantalla del resultado

De forma predeterminada, SenseScan dice lo que leyó y espera a "Aceptar y volver". Si su aplicación pasa directamente a su propia pantalla siguiente, pida la respuesta enseguida:

```kotlin
private val scanLauncher =
    registerForActivityResult(ScanOutcomeContract(returnAtOnce = true)) { outcome -> handleScanOutcome(outcome) }
```

Todos los contratos aceptan `returnAtOnce`, también los de imagen. La respuesta es el `ScanOutcome.Used` habitual: `value` es el código en sí, para que lo use su aplicación, y `description` es la frase que habría dicho SenseScan, para mostrarla.

- Con **un solo código**, siempre se cierra enseguida. Si hay varios, muestra la lista, porque alguien tiene que elegir, y se cierra apenas la persona elige uno.
- **Muestre las advertencias.** Nadie las escuchó todavía, y SenseScan no se detiene por ellas. Llegan en `warnings`, separadas del código, que está en `value`: un enlace sospechoso y, solo con esta opción, caracteres ocultos (`HIDDEN_CHARACTERS`), un importe que no es válido (`INVALID_AMOUNT`), un producto vencido (`EXPIRED_PRODUCT`), un código que no se pudo leer con seguridad (`UNREADABLE_CONTENT`) y un documento que no se leyó entero (`PARTLY_READ`).
- La persona siente la vibración de la lectura, si la tiene activada, y SenseScan no dice nada: al cerrarse, la frase quedaría cortada. No se busca el producto, así que `description` lleva el número del producto y no su nombre.
- **Diga qué sigue.** Su pantalla siguiente debe indicarle al lector de pantalla dónde está la persona, con un encabezado que reciba el foco o un texto que se anuncie.
- **Pregunte antes de actuar.** Nadie aceptó todavía el código. Muestre lo que se leyó y pida confirmación antes de pagar, abrir un enlace o hacer algo que no se pueda deshacer.

### 4. Opcional: leer desde una imagen

`ImageScanContract` e `ImageScanOutcomeContract` lanzan `ImageScanActivity`, la alternativa sin cámara (WCAG 2.5.4): un código que ya está en una imagen, elegida de la galería. Devuelven las mismas formas `ScanResult?` y `ScanOutcome`, interpretadas por el mismo código, de modo que puede reutilizar `handleScanOutcome`. Si incorpora `ScanContract` directamente (en lugar de hacerlo mediante un menú que ya ofrece ambos), ofrezca también `ImageScanContract` en algún lugar accesible: una persona que no puede mover el teléfono lo necesita.

Abierta así, la pantalla de imagen muestra primero dos botones: **Elegir de la galería** (el selector de fotos, como antes) y **Elegir un archivo** (el selector de archivos del sistema: imágenes, PDF y documentos de Word, PowerPoint, Excel y LibreOffice). Un documento se lee página por página (o imagen por imagen) en el teléfono, con un diálogo de progreso y Cancelar, y el resultado dice dónde estaba el código ("Encontrado en la página 3"). Cancelar un selector o una lectura vuelve a los dos botones; nunca cierra la pantalla. Lo que usted recibe es el mismo `ScanResult` / `ScanOutcome`.

```kotlin
private val imageScanLauncher =
    registerForActivityResult(ImageScanOutcomeContract()) { outcome -> handleScanOutcome(outcome) }
```

### 5. Opcional: recibir imágenes compartidas desde otras aplicaciones

Con esto, una persona puede elegir **Compartir → su aplicación** sobre una foto en cualquier otra aplicación (un QR que alguien envió por chat, una captura de pantalla) y SenseScan la lee. **La biblioteca nunca registra un destino para compartir por sí misma**, de modo que nunca aparece en los menús de compartir de otras aplicaciones sin su decisión. Su aplicación es dueña del filtro de intents y reenvía la imagen con `ImageScanActivity.intentForSharedImage(context, imageUri, sharedImageCount)`.

En el manifiesto, una actividad pequeña y exportada que recibe `SEND` y `SEND_MULTIPLE` para imágenes (la etiqueta es lo que la persona ve en el menú de compartir):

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

La actividad valida la primera imagen y la entrega. El contenido compartido no es de confianza: acepte solo Uris `content://`.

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

Solo se lee la primera imagen. Si se compartieron varias, la pantalla de imagen se lo informa a la persona (`sharedImageCount`). La `ShareImageActivity` de la aplicación de muestra (etiqueta "Read with SenseScan" / "Leer con SenseScan") es la referencia funcional.

### 6. Opcional: leer desde el portapapeles

Algunas aplicaciones ofrecen **Copiar** sobre una imagen pero no **Compartir**. `ClipboardImageScanContract` (o `ImageScanActivity.intentForClipboardImage(context)`, si prefiere `StartActivityForResult`) abre la misma pantalla de imagen directamente en modo portapapeles, de modo que no necesita escribir código propio para el portapapeles. Devuelve el mismo `ScanOutcome` que `ImageScanOutcomeContract`.

```kotlin
private val clipboardScanLauncher =
    registerForActivityResult(ClipboardImageScanContract()) { outcome -> handleScanOutcome(outcome) }

// al tocar un botón:
clipboardScanLauncher.launch(Unit)
```

- El portapapeles se lee solo cuando la pantalla ya tiene el foco de la ventana (Android 10 o superior lo exige) y solo cuando la persona abrió este modo o tocó **Pegar del portapapeles** en la pantalla de imagen; nunca en segundo plano.
- El primer elemento que sea un Uri `content://` de tipo `image/*` se lee exactamente como una imagen elegida. Un texto, un portapapeles vacío o cualquier otro Uri no cuenta como imagen.
- En modo portapapeles, el encabezado y el título de la ventana dicen "Leer código del portapapeles" ("Read code from the clipboard"), no "Leer código de una imagen o archivo". Si no hay imagen, la pantalla muestra solo "No hay ninguna imagen en el portapapeles." y la flecha hacia arriba de la barra: **Elegir otra imagen o archivo** y **Pegar del portapapeles** se ocultan, porque no tienen sentido con el portapapeles vacío. Cualquier otro resultado (una imagen sin código, varios códigos, un código encontrado) conserva esas dos acciones. Si la persona sale entonces (con atrás o con la flecha), se devuelve `ScanOutcome.Cancelled`, no un error: es el estado de su portapapeles, no una falla. Una imagen ilegible es `ScanErrorReason.IMAGE_UNREADABLE`, igual que una imagen elegida.
- Android 12 o superior muestra su propio aviso "pegado desde el portapapeles"; no se puede ni se debe suprimir. SenseScan nunca registra el contenido del portapapeles ni sus Uris.

### 7. Opcional: abrir directamente la galería o el selector de archivos

`ImageScanOutcomeContract` abre la pantalla de imagen con dos opciones ("Elegir de la galería" y "Elegir un archivo"). Si su propia interfaz ya sabe cuál quiere la persona, evite esa pantalla con uno de dos contratos. Ambos devuelven el mismo `ScanOutcome` que `ImageScanOutcomeContract` y son clases nuevas, de modo que nada cambia para el código que ya usa `ImageScanContract` o `ImageScanOutcomeContract` (el tipo de entrada de un contrato no puede ganar un parámetro sin romper a quienes ya lo usan). `ImageScanActivity.intentForGallery(context)` e `intentForFile(context)` son los equivalentes para `StartActivityForResult`.

```kotlin
private val galleryScanLauncher =
    registerForActivityResult(GalleryImageScanContract()) { outcome -> handleScanOutcome(outcome) }
private val fileScanLauncher =
    registerForActivityResult(FileImageScanContract()) { outcome -> handleScanOutcome(outcome) }

// Botón "Leer de una foto":
galleryScanLauncher.launch(Unit)
// Botón "Leer de un archivo" (imágenes, PDF, Word, PowerPoint, Excel, LibreOffice):
fileScanLauncher.launch(Unit)
```

- El selector se abre apenas aparece la pantalla. No hay opciones a las que volver, así que salir de ese primer selector cierra la pantalla y devuelve `ScanOutcome.Cancelled`.
- Después de una lectura, el botón dice **Elegir otra imagen** (galería) o **Elegir otro archivo** (archivo) y abre el mismo selector; si la persona sale de él, el resultado sigue en pantalla.
- El encabezado y el título de la ventana dicen "Leer código de una imagen" (galería) o "Leer código de un archivo" (archivo). En la pantalla de dos opciones dice "Leer código de una imagen o archivo"; allí, tras elegir de la galería pasa a "Leer código de una imagen", tras elegir un archivo o recibir un documento compartido a "Leer código de un archivo", y vuelve a "imagen o archivo" cuando regresan las opciones.

## Detalles

### Modelo de resultado

| Tipo | Significado |
|---|---|
| `ScanResult(value, formatName, description, warnings, dni)` | `value` es el contenido crudo decodificado, sobre el que debe actuar el anfitrión. `formatName` es el nombre localizado de la simbología del código de barras. `description`, cuando existe, es la oración breve que SenseScan ya construyó para contenido tipificado (un evento de calendario, una red Wi-Fi, un contacto, un producto GS1, etc.); allí `value` es un contenido técnico, no algo para mostrar. `warnings` es una lista de `ScanWarning` (vacía cuando no hay nada que advertir): véase más abajo. `dni` es un `ScanDni?`, presente solo cuando el código es el código de barras del frente de un DNI argentino vigente (`null` para todo lo demás): véase "DNI argentino" más abajo. Su `toString()` no muestra lo leído, porque puede ser personal. |
| `ScanDni(...)` | Los campos interpretados de un DNI argentino vigente: `procedureNumber` (número de trámite), `surnames` (apellidos), `givenNames` (nombres), `sex` (sexo), `documentNumber` (número de documento), `copyLetter` (ejemplar), `birthDate` y `issueDate` (ambas `java.time.LocalDate`) y `cuilFragment` (`String?`). Son datos personales: su `toString()` está ocultado. |
| `ScanWarning(kind, message)` | Una advertencia sobre lo que se escaneó: su enlace (un enlace web o un GS1 Digital Link) o, con `returnAtOnce`, el propio código. `kind` es un `ScanWarningKind` sobre el que se puede decidir; `message` es su oración, ya en el idioma de SenseScan: la que SenseScan pronunció y mostró o, con `returnAtOnce`, una que nadie escuchó todavía. |
| `ScanOutcome` | `Used(result)`, `ReadNotUsed` (se decodificó y mostró un código pero el usuario salió sin tocar "Aceptar y volver"), `Cancelled` (nunca se leyó nada y nada falló: un selector cancelado, o salir antes de una lectura), `Error(reason, message)` (el escaneo no pudo realizarse o no encontró nada, y SenseScan pudo determinar por qué: véase más abajo). |
| `ScanOutcome.Error(reason, message)` | `reason` es un `ScanErrorReason` sobre el que se puede decidir; `message` es una oración lista para usar en el idioma de SenseScan, que puede mostrarse tal cual. |

#### Advertencias

`ScanWarningKind` tiene un valor por cada advertencia de enlace, más los que llegan solo con `returnAtOnce` (más arriba). Los de un enlace son `NOT_HTTPS`, `IP_ADDRESS`, `PUNYCODE`, `USER_INFO` (una dirección oculta antes de una "@"), `UNUSUAL_PORT`, `EMBEDDED_DOMAIN` (otro dominio nombrado antes del real) y `LOOKALIKE_BRAND` (un nombre que se parece a una marca conocida). Las pantallas de escaneo también las pronuncian justo después del resultado ("Attention: ..." en inglés, "Atención: ..." en español), y `ScanResult.warnings` entrega las mismas oraciones, en el mismo orden, como datos. Las advertencias viajan dentro del resultado exitoso a propósito: un anfitrión que solo verifica el éxito recibe igualmente un `value` utilizable. Decidir si se abre el enlace, se consulta de nuevo al usuario o se rechaza es responsabilidad de su aplicación.

#### DNI argentino

Cuando el código es el PDF417 del frente de un documento nacional de identidad argentino **vigente** (DNI), SenseScan lo anuncia como "DNI argentino, <apellidos> <nombres>" y muestra cada campo en su propia línea con etiqueta (número de trámite, apellidos, nombres, sexo, número de documento, ejemplar, fecha de nacimiento, fecha de emisión), con las fechas en el idioma de la aplicación. `ScanResult.dni` entrega los mismos campos como datos, de modo que no hace falta volver a interpretar `value`.

- **Aditivo.** `value` sigue siendo el contenido crudo decodificado, byte por byte, y `description` es la oración hablada. Un anfitrión que ignore `dni` se comporta exactamente como antes. En el cable, los campos de `dni` son extras aparte que solo se escriben para un DNI; las dos fechas van en ISO `yyyy-MM-dd`, y un resultado al que le falte alguno de los obligatorios llega con `dni = null` en lugar de a medias.
- **Solo el formato vigente del frente.** Son 8 o 9 campos separados por `@`, sin `@` inicial. La detección es estricta: número de trámite de 9 a 12 dígitos, número de documento de 7 u 8 dígitos, ejemplar de 1 o 2 letras, sexo `M`, `F` o `X`, dos fechas reales dd/MM/aaaa con el nacimiento anterior a la emisión, nombres no vacíos y, si hay un 9.º campo (el `cuilFragment` opcional), exactamente 3 dígitos. Todo lo demás, y los **DNI anteriores**, se lee como texto, como hasta ahora. Una coincidencia parcial nunca se adivina.
- **Tal como se lee.** Los nombres y `sex` son exactamente los que trae el código de barras: sin tildes y sin "corregir" nada. `cuilFragment` no es un CUIL completo; se devuelve pero nunca se anuncia.
- **Privacidad.** Son datos personales. SenseScan nunca los registra (ni siquiera un hash o una longitud), nunca los envía a ningún lado (sin búsqueda de producto ni red) y no guarda nada más allá del último resultado que la pantalla ya conserva. **Copiar** pone en el portapapeles la oración y las líneas con etiqueta, con las dos fechas en el formato numérico regional como toda fecha copiada (ver Copiar más abajo), y marca el contenido como sensible (`ClipDescription.EXTRA_IS_SENSITIVE` en Android 13 y posteriores), de modo que la vista previa del portapapeles del sistema no lo muestra. La línea "Último resultado" de la aplicación de muestra dice "DNI argentino" y los apellidos y nombres del titular, nunca un número. Lo que su aplicación haga con `dni` es responsabilidad suya: no lo registre ni lo guarde sin motivo.

#### Más tipos de código (1.4)

Se anuncian en la oración dicha y mostrada y en las líneas de detalle con etiqueta. Ninguno agrega campos a `ScanResult`: `value` sigue siendo el contenido crudo y `description` la oración, de modo que un anfitrión que los ignore se comporta exactamente como antes. Un contenido mal formado de cualquiera de ellos se lee como antes (texto o enlace web).

- **Texto en un código de barras unidimensional.** El texto leído de Code 128, Code 39, Code 93, Codabar o ITF se anuncia con "Este código no identifica un producto. Suele ser un número de serie o un código interno."
- **GS1 DataBar y MaxiCode.** ML Kit no los lee, así que vienen solo del lector de respaldo ZXing (imágenes y reintento en vivo). Una cadena de elementos GS1 DataBar Expanded pasa por el intérprete GS1; un GS1 DataBar-14 de 14 dígitos es un número de producto.
- **Códigos de correo y de mensaje de texto.** El asunto y el cuerpo de un código `mailto:`, y el mensaje de un código SMS, se conservan en la oración, los detalles y Copiar. Sigue sin haber botón de acción.
- **Licencias de conducir de Estados Unidos y Canadá** (PDF417 AAMVA). La oración tiene solo el tipo y el nombre; los demás datos están en los detalles, con las fechas en el idioma de la aplicación (EE. UU. las escribe MMDDCCAA y Canadá CCAAMMDD; se manejan ambas). Se tratan como datos personales, exactamente igual que el DNI argentino: nunca se registran (el diagnóstico dice "personalData", incluso para un contenido con forma de licencia que no se puede interpretar), lo copiado se marca como sensible y la línea "Último resultado" de la aplicación de muestra muestra el tipo y el nombre, nunca un número.
- **Solicitudes de pago, solo anunciadas.** SenseScan lee y anuncia un código de transferencia de crédito SEPA (EPC069-12: beneficiario, IBAN, monto, referencia), un QR-bill suizo (acreedor, IBAN, monto y moneda, referencia), el QR de la factura electrónica argentina (ARCA, antes AFIP: fecha, total con moneda, CUIT del emisor; el receptor no se anuncia) el QR de verificación de una factura española (VERI*FACTU, un enlace `https` al servicio de la AEAT: fecha, total en euros, NIF del emisor) y el timbre electrónico chileno del SII (el PDF417 de una boleta o factura: solo se leen los campos `DD` y no se comprueba la firma; fecha, total en pesos chilenos, RUT del emisor; el receptor no se anuncia, y el diagnóstico registra ese contenido como "personalData" porque trae el RUT y el nombre del receptor). Nunca paga ni transfiere. Una factura conserva la acción "Abrir enlace" hacia la página oficial, con las advertencias de enlace habituales.

#### Errores

| `ScanErrorReason` | Cuándo |
|---|---|
| `CAMERA_PERMISSION_DENIED` | El usuario denegó el permiso de cámara en la pantalla de escaneo en vivo. |
| `IMAGE_UNREADABLE` | La pantalla de escaneo de imagen no pudo abrir la imagen elegida. |
| `NO_CODE_FOUND` | La imagen se leyó, pero no contiene ningún código. |
| `NO_CAMERA` | El dispositivo no tiene cámara trasera. La pantalla de escaneo en vivo lo dice y sugiere leer desde una imagen. |
| `CAMERA_FAILED` | La cámara no se inició o dejó de estar disponible, por ejemplo porque otra aplicación la está usando. Otro intento puede funcionar. |

`ScanContract` e `ImageScanContract` no cambian: siguen devolviendo `null` ante un error, como cualquier otra salida sin un valor confirmado.

#### Manejar tipos y motivos desconocidos

Ambas enumeraciones pueden incorporar valores en versiones posteriores. Maneje siempre un `ScanWarningKind` o un `ScanErrorReason` desconocido con una rama por defecto (`else`) y recurra al `message` ya preparado, de modo que una actualización nunca deje una advertencia o un error sin tratar:

```kotlin
val blocking = result.warnings.any { warning ->
    when (warning.kind) {
        ScanWarningKind.LOOKALIKE_BRAND, ScanWarningKind.EMBEDDED_DOMAIN -> true
        else -> false
    }
}
```

Los resultados antiguos y los de versiones anteriores se interpretan sin los nuevos extras: `warnings` queda vacío y una cancelación sigue siendo `Cancelled`.

Ambos pares de contratos (`ScanContract`/`ImageScanContract` y sus equivalentes `*OutcomeContract`) interpretan el mismo formato de transmisión, que se produce solo cuando el usuario toca "Aceptar y volver", o con un contrato que usa `returnAtOnce` ("Copy" solo pone texto en el portapapeles y no produce ningún resultado). SenseScan nunca actúa por sí mismo sobre el contenido escaneado: entrega el valor confirmado y deja a su aplicación decidir qué hacer con él. El 2026-11-11 se cambió el nombre del botón de "Usar este código" a "Aceptar y volver": a los testers les confundía "Usar este código", porque el botón confirma el resultado, mientras que la flecha de volver lo descarta.

### Adopción del idioma

Las pantallas y la voz de SenseScan tienen su propia opción de idioma (System language / English / Spanish), independiente de la configuración regional de su aplicación y de la del teléfono; no modifica el idioma de su propia aplicación. Cada pantalla de `:ui-android` lo resuelve en su propio `attachBaseContext`. Su aplicación no está obligada a seguirlo, pero la aplicación de muestra adopta el idioma en su pantalla principal, y cualquier actividad puede hacerlo del mismo modo:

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

`SenseScanLanguage.wrap(context)` es la forma más simple, de una sola llamada, cuando no se necesita la verificación de obsolescencia `isStale`.

### Adopción del tema

Las pantallas de SenseScan también tienen su propia opción de apariencia (System / Dark / Light), independiente de la de su aplicación y del modo oscuro del teléfono. Se aplica únicamente a cada actividad de SenseScan, mediante el modo nocturno por actividad de AppCompat, y nunca llama a `AppCompatDelegate.setDefaultNightMode`, por lo que las pantallas de su propia aplicación conservan su apariencia salvo que usted lo adopte. Una `AppCompatActivity` lo adopta llamando a `SenseScanTheme.applyTo(this)` antes de `super.onCreate`, y puede recrearse cuando cambia la opción con `SenseScanTheme.isStale`:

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

### Tamaño del texto

Las pantallas de SenseScan usan 16sp para el texto del cuerpo y las etiquetas de los botones (el valor predeterminado de la plataforma es 14sp), y sus barras de herramientas crecen con el tamaño de fuente del sistema para que el título nunca quede cortado. Los títulos de las barras usan 20sp, así que también siguen el tamaño de fuente del sistema (el título propio de AppCompat usa 20dp y no lo sigue). Esto se define solo en `Theme.SenseScan` y en los diseños propios de SenseScan. Los encabezados de sección de Configuración usan 18sp en negrita. Las pantallas y el tema de su aplicación no se ven afectados.

### Colores

Las pantallas de SenseScan usan su propia paleta, en claro y en oscuro: una ventana blanco azulado claro, texto de lectura oscuro, botones azules rellenos, un naranja más oscuro como acento para los botones de los diálogos, los botones de opción marcados y el anillo de foco, interruptores opacos, un anillo de foco visible con el teclado en los botones, los interruptores y los botones de opción, y una flecha de subir blanca en todas las barras de herramientas. Cada par de texto alcanza 4,5:1 y cada marca significativa 3:1. La paleta se define solo en `Theme.SenseScan` y sus recursos (`colors.xml`, `values-night/colors.xml` y los dibujos de botones, interruptores y anillo de foco). Las pantallas y el tema de su aplicación no se ven afectados, ni tampoco los colores que defina en ellos.

### Usar, adaptar o reemplazar las pantallas

Hay tres formas de usar SenseScan en una aplicación Android:

1. **Usar las pantallas tal como están.** Es la forma más rápida, descrita en el camino rápido de arriba. La guía y la accesibilidad ya están resueltas. Su aplicación puede elegir el idioma, el tema claro u oscuro, los sonidos, la vibración y la voz.
2. **Adaptar las pantallas.** Para usar sus propios colores, defina en su aplicación colores con los mismos nombres que los de `ui-android/src/main/res/values/colors.xml` y `values-night/colors.xml`: Android da prioridad a los recursos de su aplicación. Defina los valores del tema claro y del oscuro. Mantenga el contraste, 4,5:1 para el texto y 3:1 para los controles. Esos nombres no son una interfaz estable, así que revíselos al actualizar. Para un diseño distinto, modifique el código de `:ui-android`; en ese caso, usted mantiene sus cambios al día.
3. **Crear sus propias pantallas.** Use directamente los módulos en los que se apoyan:
   - `CodeScanner` (cámara) e `ImageCodeReader` (imágenes), de `:scanner-android`.
   - `ToneRenderer`, `HapticRenderer` y `SpeechRenderer`, de `:feedback-android`.
   - `GuidanceStateMachine` y la interpretación de lo que significa un código, de `:guidance-core`.

Para sus propias pantallas, agregue estas líneas al bloque `dependencySubstitution`:

```kotlin
        substitute(module("com.sensescan:scanner-android")).using(project(":scanner-android"))
        substitute(module("com.sensescan:feedback-android")).using(project(":feedback-android"))
        substitute(module("com.sensescan:guidance-core")).using(project(":guidance-core"))
```

Y estas a las dependencias de su aplicación:

```kotlin
    implementation("com.sensescan:scanner-android")
    implementation("com.sensescan:feedback-android")
    implementation("com.sensescan:guidance-core")
```

Su aplicación conecta entonces esas partes y responde por la accesibilidad de sus pantallas: nombre y función en cada control, el foco en el resultado y cada aviso hablado también como texto visible. `ScanActivity` es un ejemplo completo.

### Aplicaciones de muestra como referencia

`:sample-host` es la aplicación más pequeña que incorpora SenseScan, para copiar de ella: una pantalla que abre la cámara, una imagen o los ajustes y muestra la respuesta. Está escrita en Jetpack Compose y muestra cómo hacer que el lector de pantalla diga la respuesta cuando esa pantalla vuelve al frente. De SenseScan usa solo `:ui-android`; Compose y `androidx.activity` son suyos. Las pantallas de SenseScan usan vistas, así que una aplicación sin Compose no necesita agregarlo. Sus textos están en inglés y en español.

`:app` es la propia aplicación SenseScan, un anfitrión completo. `MainActivity` (la pantalla de inicio) lanza los contratos de escaneo y `ChannelSettingsActivity`, y adopta `SenseScanLanguage` y `SenseScanTheme`. `PracticeActivity` es el banco de pruebas (tonos, vibración, voz y un informe de capacidades del dispositivo, una línea por elemento) y los adopta del mismo modo. `ShareImageActivity` acepta una imagen compartida desde otra aplicación (`image/*`) y la lee con el mismo escáner de imágenes.

### Pantalla de ajustes

`ChannelSettingsActivity` es la pantalla lista para usar para el sonido de búsqueda (agudo, grave o ninguno), los tonos de guía, la vibración, el modo linterna, la voz/velocidad/volumen, el canal de audio, el idioma, el tema y el interruptor de búsqueda de producto. Es una actividad pública; se lanza mediante un `Intent` como cualquier otra:

```kotlin
startActivity(Intent(this, ChannelSettingsActivity::class.java))
```

Es opcional: una aplicación que prefiera su propia pantalla de ajustes puede omitirla y cambiar los mismos ajustes desde el código (véase "Ajustes desde el código" más abajo).

### Iconos de Ayuda y Configuración en la barra de las pantallas de escaneo

Desde el 2026-11-12 la barra superior de `ScanActivity` y `ImageScanActivity` termina con dos botones de icono, en este orden: **Ayuda** (un signo de pregunta) y **Configuración** (un engranaje, en el extremo). Cada uno mide al menos 48dp y tiene su etiqueta para TalkBack. **Configuración** abre `ChannelSettingsActivity` y reemplaza el botón «Configuración» que estaba en el contenido de la pantalla de cámara; la pantalla de imagen lo incorpora, y las dos aplican un idioma o un tema cambiado cuando vuelves. Ninguno de los iconos recibe el primer foco de TalkBack de la pantalla: el foco sigue yendo al encabezado.

**Ayuda** aparece solo cuando su aplicación aporta una pantalla de ayuda. Declare la acción de la biblioteca en una actividad propia:

```xml
<activity android:name=".MyHelpActivity" android:exported="false">
    <intent-filter>
        <action android:name="io.github.martinbalda.sensescan.action.HELP" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
</activity>
```

La constante es `SenseScanHelp.ACTION_HELP`. SenseScan la resuelve con `Intent(ACTION_HELP).setPackage(packageName)`, es decir, solo dentro del paquete de su aplicación, así que la actividad puede seguir sin exportarse. Si nada la resuelve, el icono de Ayuda se oculta y solo se muestra Configuración. No cambia `ScanResult` ni los contratos. La aplicación de ejemplo declara la acción en `HelpActivity`, su guía integrada.

### Ajustes desde el código

`SenseScanSettings` lee y modifica los ajustes de SenseScan sin pasar por `ChannelSettingsActivity`, por ejemplo para construir su propia pantalla de ajustes o para elegir valores iniciales distintos:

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

Ajustes disponibles:

- `language` (`SenseScanLanguage`) y `theme` (`SenseScanTheme`).
- `channels` (`GuidanceChannels`): tonos de guía, ping de búsqueda, vibración y guía por voz.
- `torchMode` (`TorchMode`).
- `speech` (`SpeechSettings`): voz, velocidad y volumen. Usa el mismo modelo y almacenamiento que `SpeechSettingsStore`. `voiceEngine` es el paquete del motor de texto a voz al que pertenece la voz (null: el motor predeterminado del sistema); la pantalla de configuración muestra las voces de todos los motores instalados en una sola lista, y `SpeechRenderer.loadAllVoices` devuelve la misma lista si usted crea su propia pantalla. El manifiesto de la biblioteca declara la consulta `TTS_SERVICE` que esa lista necesita desde Android 11.
- `audioChannel` (`AudioChannel`, en `com.sensescan.guidance.audio`): el canal por el que suenan la voz y los tonos propios de SenseScan, y por lo tanto el volumen del sistema que los controla. `ACCESSIBILITY` (el predeterminado) es el volumen que usa TalkBack; `MEDIA` sirve para un lector de pantalla que habla con el volumen multimedia, como Jieshuo. La vibración no depende de esto. El aviso de volumen bajo lee el volumen elegido. `SpeechRenderer.setChannel` y `ToneRenderer.channel` lo reciben si construye esos renderizadores por su cuenta; los dos usan `ACCESSIBILITY` por defecto.
- `searchSound` (`SearchSound`, en `com.sensescan.guidance.audio`): qué sonido hace la búsqueda mientras no hay ningún código a la vista. `HIGH` (el predeterminado) es el ping sintetizado; `LOW` es un golpe de madera grave, para quienes encuentran el ping demasiado agudo. Si suena o no es el ping de búsqueda de `channels`; «Sin sonido» en Configuración lo apaga y conserva este valor. `ToneRenderer.loopSample` reproduce una muestra grabada (mono, 44,1 kHz, no vacía: rechaza un arreglo vacío) si construye el renderizador por su cuenta.
- Búsqueda de producto: solo `isProductLookupEnabled()` y `disableProductLookup()`.
- Productos guardados: `clearSavedProducts()` borra los productos, los nombres y los PDF temporales que SenseScan guardó en el teléfono (vea «Productos guardados» más abajo).

Los valores se guardan exactamente como si el usuario los hubiera elegido en la pantalla de ajustes, y un valor inválido nunca puede guardarse: `GuidanceChannels` rechaza tener a la vez los tonos de guía, la vibración y la guía por voz desactivados, y `SpeechSettings` rechaza una velocidad o un volumen fuera de rango (ambos lanzan `IllegalArgumentException` al construirse).

Un cambio se aplica cuando las pantallas de SenseScan se reanudan. Una pantalla de SenseScan que ya está abierta adopta un nuevo idioma o tema recreándose, y vuelve a cargar los canales, el modo linterna, la voz y el canal de audio, cuando el usuario regresa a ella.

Desde el código, la búsqueda de producto se puede consultar y desactivar, nunca activar. Activarla envía los dígitos del código de barras a un tercero (Open Food Facts), por lo que sigue siendo una decisión del propio usuario en la pantalla de ajustes de SenseScan. `ChannelSettingsActivity` sigue siendo opcional: ofrézcala si quiere que los usuarios puedan activarla allí.

### Permisos y combinación del manifiesto

Cada módulo declara solo lo que necesita, y se combina automáticamente en el manifiesto de su aplicación:

| Permiso / característica | Declarado por | Motivo |
|---|---|---|
| `android.permission.CAMERA` | `:scanner-android` | Guía en vivo. `ScanActivity` lo solicita en tiempo de ejecución por sí misma; no necesita solicitarlo antes de lanzar `ScanContract`. |
| `android.permission.VIBRATE` | `:feedback-android` | Patrones hápticos de guía y confirmación. Permiso normal, sin solicitud en tiempo de ejecución. |
| `android.permission.INTERNET` | `:ui-android` | Solo para la búsqueda de producto; nunca se usa mientras el ajuste esté desactivado. |
| `android.hardware.camera` / `android.hardware.camera.any` (ambos con `required` en `false`) | `:scanner-android` | Se declaran de forma explícita para que un dispositivo sin cámara pueda instalar una aplicación que incorpore este módulo. |

`minSdk` es 26 en todos los módulos Android; `compileSdk` es 36; el módulo de la aplicación usa `targetSdk` 36. La cadena de herramientas es JDK 21, con código para Java 17 (Kotlin 2.5.0, AGP 9.4.1).

### De borde a borde y barras del sistema

Desde `targetSdk` 35 Android dibuja las aplicaciones de borde a borde, y con 36 una aplicación ya no puede desactivarlo. Las pantallas de SenseScan (`ScanActivity`, `ImageScanActivity`, `ChannelSettingsActivity`) aplican por sí mismas los márgenes de las barras del sistema y del recorte de pantalla, como relleno de su contenido, sea cual sea el `targetSdk` de su aplicación. No necesita agregar nada para ellas, y mantienen su contenido libre de la barra de estado, la barra de navegación y los recortes. Cada pantalla llama a `enableEdgeToEdge()` de `androidx.activity`, de la que `:ui-android` ahora depende directamente.

Las pantallas de la cámara y de imagen no tienen barra de acciones, sea cual sea el tema de su aplicación: cada una declara `Theme.SenseScan.NoActionBar` y dibuja su propia barra de herramientas con solo la flecha hacia arriba ("Navigate up" / "Navegar hacia arriba"). La barra no tiene texto de título, porque el título de cada pantalla es el primer encabezado de su contenido y TalkBack debe leerlo una sola vez. Subir se comporta exactamente como el botón atrás del sistema, incluido el resultado que recibe su lanzador (`Cancelled`, un `Error` o `ReadNotUsed`). No hay nada que configurar ni cambia nada en las pantallas de su aplicación. Cada pantalla también fija su propio título de ventana (lo que TalkBack anuncia al abrirla) en el idioma de SenseScan, no en el de la etiqueta del manifiesto, que Android resuelve con el idioma del teléfono. `ChannelSettingsActivity` también dibuja su propia barra de herramientas.

Cuando `ScanActivity` ya leyó un código, la cámara está apagada, así que sus interruptores **Linterna** y **Sonidos** se ocultan y la vista previa congelada se marca como no importante para accesibilidad (deja de anunciarse como "Vista previa de la cámara en vivo"). **Escanear de nuevo** está solo en ese momento, con la lista de varios códigos o cuando la cámara no se inició; durante el escaneo está oculto. Devuelve los interruptores con su estado real y vuelve a dejar la vista previa en vivo. La vista previa en vivo es una `SurfaceView` cuyo último cuadro se redibuja estirado al desplazar la pantalla, así que en un resultado `ScanActivity` captura el cuadro actual (`PreviewView.getBitmap()`) en el momento en que se acepta la lectura, lo muestra en una vista de imagen del mismo tamaño con escala fija de recorte centrado (el aspecto de la vista previa) y oculta la vista previa. La imagen tampoco es importante para accesibilidad. **Escanear de nuevo** oculta la imagen, descarta el mapa de bits y muestra otra vez la vista previa en vivo. Si no se pudo capturar ningún cuadro, ambas vistas quedan ocultas en lugar de mostrar una superficie vieja. Tras una rotación sobre un resultado la imagen fija se pierde (el mapa de bits nunca se guarda) y no se muestra ninguna de las dos vistas. No cambia nada en el resultado que recibe su lanzador.

El interruptor **Linterna** siempre coincide con la linterna real. Al leer un código la cámara se detiene y eso apaga la linterna, así que **Escanear de nuevo** arrancaba apagada aunque el usuario la hubiera encendido. Ahora el estado de la linterna que el usuario eligió con el interruptor durante la visita se vuelve a elegir en cada escaneo nuevo, y también al volver desde otra pantalla o al rotar el teléfono. El modo de linterna de Configuración sigue decidiendo el resto: **Siempre encendida** enciende cada escaneo nuevo por sí sola, **Automática** la enciende solo cuando las imágenes siguen oscuras y **Apagada** nunca la enciende por sí sola. Cambiar el modo de linterna en Configuración descarta la elección anterior del usuario. Con la batería baja (por debajo del 20 % y sin cargar ni conectada) la app nunca enciende la linterna por sí sola: **Siempre encendida** arranca apagada y **Automática** sigue apagada en la oscuridad, y en ambos casos la app avisa una vez por escaneo que no se encendió la linterna, en un diálogo modal titulado "Batería baja" (un encabezado de accesibilidad) con el mensaje y un solo botón **Entendido**. Con **Siempre encendida** aparece al iniciar la pantalla de la cámara, antes de cualquier guía; con **Automática**, cuando la regla de oscuridad habría encendido la linterna. La búsqueda queda en pausa detrás del diálogo (sin tonos, vibración ni voz) y se reanuda al cerrarlo; TalkBack lee el diálogo por sí mismo, así que la app no lo anuncia ni lo dice en voz alta. **Escanear de nuevo** inicia un escaneo nuevo que lo vuelve a mostrar, y una rotación no lo muestra dos veces. **Apagada** no muestra nada. El interruptor **Linterna** sigue funcionando a mano sea cual sea el nivel de batería: si se activa con la batería baja, la linterna se enciende y aparece una línea de texto "Batería baja: 15 %" justo debajo del interruptor (se anuncia una vez y no es una región dinámica). Desaparece al apagar la linterna, al terminar el escaneo o cuando una lectura posterior de la batería ya no la encuentra baja. El nivel se lee de la difusión persistente de la batería, que no requiere permiso, cuando empieza el escaneo y otra vez cuando la regla de oscuridad se activaría; nunca se registra. Cada pedido a la cámara se registra a nivel de depuración con la etiqueta `SenseScanTorch` (`requested=true|false reason=...`, nunca contenido escaneado), para poder compararlo con `adb shell dumpsys media.camera`.

Cuando se lee un código de producto (EAN/UPC o GTIN GS1) con la búsqueda de productos desactivada y sin nada guardado para él, el detalle del resultado de `ScanActivity` y de `ImageScanActivity` muestra además "La búsqueda de productos está desactivada." y un botón **Activar en Configuración**. Es un botón y no un enlace, porque abre otra pantalla de la aplicación. El aviso solo se muestra, nunca se dice en voz alta. El botón abre `ChannelSettingsActivity` desplazada a la sección de búsqueda de productos, con el encabezado de esa sección en el foco de accesibilidad; la sección ahora está justo después de los canales de guía. Un anfitrión que quiera el mismo atajo puede iniciar `ChannelSettingsActivity` con el extra booleano `com.sensescan.ui.EXTRA_SETTINGS_SCROLL_TO_LOOKUP`. Cuando el usuario activa la búsqueda allí y vuelve al resultado, la pantalla vuelve a comprobar el ajuste al reanudarse: el aviso y el botón desaparecen y el producto se busca como en una lectura nueva (los mismos detalles y la misma frase dicha en voz alta). Si la búsqueda sigue desactivada, no cambia nada y no se dice nada. No cambia nada en el resultado que recibe su lanzador.

El texto del resultado se puede seleccionar y las dos pantallas de resultado tienen un botón **Copiar**. En `ScanActivity` y en `ImageScanActivity` la oración del código leído y cada línea de detalle se pueden seleccionar con los controles de selección del sistema. **Copiar** está justo después de **Aceptar y volver** (ver "Orden de un solo resultado" más abajo) y pone en el portapapeles primero el contenido leído y después cada línea de detalle que el resultado muestra en ese momento, un elemento por línea, como texto plano en el idioma de SenseScan: para un producto, el nombre, la marca y la cantidad una vez que respondió la búsqueda; para un código GS1, la fecha de vencimiento y los demás campos. Cada fecha (un cumpleaños, un evento, el vencimiento o el consumo preferente de un GS1, las fechas del DNI) se copia en el formato numérico regional, por ejemplo `01/02/1990` en español de Argentina o `02/01/1990` en inglés de Estados Unidos, para que se pegue bien en un formulario o una planilla; la pantalla y la voz mantienen el formato largo o medio, que TalkBack lee bien. El aviso "La búsqueda de productos está desactivada." nunca forma parte de la copia. La única excepción es una red Wi-Fi cuyo código trae contraseña: Copiar entonces la agrega como última línea, con su etiqueta ("Contraseña: ..."), y marca el contenido copiado como sensible (`ClipDescription.EXTRA_IS_SENSITIVE` en Android 13 y posteriores, la misma clave como extra común en versiones anteriores, donde se ignora) para que el sistema oculte la vista previa. Una red abierta se copia como antes, con un contenido copiado común. Un código para configurar la verificación en dos pasos (`otpauth://`) copia su servicio y su cuenta, nunca su clave secreta, con el contenido marcado como sensible; la clave solo se copia desde el diálogo de **Mostrar clave secreta**. Una exportación de Google Authenticator (`otpauth-migration://`) copia solo su oración y su formato, también marcados como sensibles. Lo mismo pasa con el QR que muestra una computadora para iniciar sesión con una clave de paso desde el teléfono (`FIDO:/` y números): se anuncia como «Código de inicio de sesión con clave de paso. Sirve para entrar a una cuenta en una computadora usando tu teléfono. Se usa una sola vez y vence en pocos minutos», y sus números nunca se dicen, se muestran ni se copian; solo **Iniciar sesión con este código** se los pasa al sistema. En `ImageScanActivity` **Copiar** ahora aparece siempre que se leyó un código (antes aparecía solo para una imagen compartida, donde reemplazaba a **Aceptar y volver**, y copiaba solo el valor sin procesar); para una imagen compartida sin ningún llamador en espera sigue siendo la única acción de confirmación. Después de copiar, la pantalla dice "Copiado al portapapeles." por TalkBack si está activo y con la voz de la aplicación si no, sin reemplazar el resultado en pantalla. Copiar no cambia el resultado que recibe su lanzador, y SenseScan nunca registra el texto copiado.

Si `ScanActivity` lleva unos 15 segundos buscando sin detectar ningún código, dice una sola vez "Todavía no encuentro ningún código. Mueve el teléfono despacio o gira el producto." ("No code found yet. Move the phone slowly or turn the product." en inglés). Se entrega como el consejo de la primera vez: por TalkBack si está activo y con la voz de la aplicación si no. El mismo texto se muestra además en pantalla, como texto simple debajo de la vista previa de la cámara (así puede leerse en una línea braille); no es una región dinámica, por lo que se anuncia una sola vez, y se quita cuando se lee un código, cuando un resultado lo reemplaza y cuando empieza un escaneo o se pulsa **Escanear de nuevo**. La cuenta corre solo mientras no se detecta nada: si antes se ve un código, vuelve a empezar desde el momento en que la búsqueda lo pierde, de modo que quien pierde el código más tarde todavía puede escucharlo una vez. Se dice una vez por escaneo, y **Escanear de nuevo** (o volver a la pantalla) lo permite otra vez. La misma regla de tiempo está disponible para los anfitriones que armen su propia pantalla como `NoCodeHint` en `:guidance-core` (Kotlin puro, el reloj es un argumento). No cambia nada en el resultado que recibe su lanzador.

Después de leer un código, el foco de TalkBack pasa al resultado: `decodedValueText` en `ScanActivity`, `imageScanOutcomeText` en `ImageScanActivity`. Sin esto, al ocultarse los controles de la cámara el foco quedaba en la flecha para volver de la barra superior. TalkBack lee el resultado al recibir el foco, así que el resultado no es una región activa, y con TalkBack activado la voz de la aplicación no lo repite. Si en la pantalla de imagen se repite el mismo resultado y el foco ya está ahí, se anuncia.

Cuando la cámara lee **dos o más códigos distintos a la vez** (un envase con un EAN y un QR, por ejemplo), `ScanActivity` ya no termina con el que esté más cerca del centro. El primer cuadro que lee dos o más abre una ventana de recolección de alrededor de un segundo (`CodeGatherer.DEFAULT_WINDOW_MILLIS` en `:guidance-core`); mientras no se cierra, se retiene la decisión de un solo código, y los tonos, la vibración y el seguimiento del objetivo siguen como antes. Un código cuenta solo cuando el mismo formato y valor se leyeron en al menos dos cuadros de la ventana, la misma cantidad de lecturas que necesita un código en otros casos (`ReadConfirmer`), pero no necesariamente seguidas, porque el detector suele perder uno de varios códigos durante un cuadro. Al cerrarse la ventana: con exactamente un código confirmado, ese código se lee como un resultado normal, igual que hoy; con dos o más, la cámara se detiene y la pantalla dice cuántos encontró ("Se encontraron 2 códigos. Elegí uno." / "2 codes found. Choose one.", el mismo plural que la pantalla de imagen) y muestra un botón por código, con su tipo y contenido, en el orden en que se leyeron. El foco de TalkBack llega a esa frase y TalkBack la lee; con TalkBack apagado la dice la voz de la aplicación. **Escanear de nuevo** está como siempre; **Aceptar y volver** y **Copiar** no, porque todavía no se eligió nada. Al tocar un código se muestra su resultado normal (detalles, búsqueda de producto, **Copiar**, **Aceptar y volver**, **Escanear de nuevo**). Salir de la lista sin elegir devuelve `Cancelled`; salir después de elegir devuelve `ReadNotUsed`; **Aceptar y volver** devuelve el código elegido. El resultado que recibe su lanzador conserva su forma. Una rotación conserva la lista. Quien arme su propia pantalla dispone de las piezas como `CodeGatherer` en `:guidance-core` (Kotlin puro, el reloj es un argumento) y del callback `onSeveralDecoded` de `CodeScanner` (por defecto ninguno, así que no cambia nada para quienes ya lo usan). La alternativa de ZXing en vivo no participa en una ventana de recolección: un código suelto que lea mientras hay una abierta se ignora. SenseScan nunca registra los valores escaneados.

La cámara ahora analiza los cuadros con mayor resolución para poder leer en vivo códigos QR densos (una vCard, por ejemplo). `ImageAnalysis` no fijaba ningún tamaño y CameraX entregaba alrededor de 640x480; `CodeScanner` ahora pide la clase 720p (`AnalysisResolution`, objetivo de 1280x720) con la misma proporción 4:3 que la vista previa, conserva la contrapresión `KEEP_ONLY_LATEST`, y CameraX elige el tamaño compatible más cercano igual o mayor que el objetivo (1440x1080 en los dos teléfonos que medimos, un Samsung A21s y un Moto G9 Plus), o si no el más cercano menor. Son unas cinco veces más píxeles por cuadro, de modo que cada análisis cuesta más en un teléfono de gama baja: si allí los cuadros llegan demasiado lento, reduzca `AnalysisResolution.TARGET_WIDTH` y `TARGET_HEIGHT`. El costo puede leerse en logcat: cada 30 cuadros analizados `CodeScanner` registra una línea de depuración con la etiqueta `SenseScanPerf`, `analysis <ancho>x<alto> avgMs=<promedio> frames=30`, con el tamaño del cuadro y el tiempo medio de esos cuadros en milisegundos. Ese tiempo va desde el inicio del análisis hasta que su resultado se procesó en el hilo principal, de modo que también incluye la espera en ese hilo y el trabajo de guía; sobrestima el análisis por sí solo. En el A21s promedió unos 40 ms (con picos cercanos a 80 ms mientras se leía un código) y en el G9 Plus unos 25 ms. Nunca incluye contenido escaneado. El recorte de ZXing en vivo sigue limitado a 800 px en su lado mayor (un recorte más grande se submuestrea); una prueba decodifica un QR denso de vCard a través de ese límite. No cambia nada para el resultado que recibe su lanzador.

### Búsqueda de producto opcional

Desactivada por defecto. Cuando el usuario la activa en `ChannelSettingsActivity`, un código de barras GS1/minorista confirmado se consulta en Open Food Facts: solo se envían los dígitos del código, mediante HTTPS, con un tiempo de espera corto. No se envía nada mientras el interruptor esté desactivado, y no se registra nada más allá del tipo de resultado y la duración de la consulta, nunca el código de barras.

**Orden de un solo resultado.** Desde el 2026-11-12, cuando se muestra un solo código, `ScanActivity` y `ImageScanActivity` ordenan sus acciones de una sola manera, que es también el orden visual y el orden de foco (TalkBack recorre la pantalla de arriba abajo, sin alteraciones de recorrido): la oración del resultado, luego la **acción principal** (el botón grande y relleno), luego **Leer detalles** cuando hay detalles, luego las otras acciones propias del tipo de contenido, luego el enlace al **Prospecto** cuando llega, luego los botones de etiqueta personal y su confirmación, luego **Aceptar y volver** (donde se muestra hoy), luego **Copiar**, luego **Escanear de nuevo** en la cámara o **Elegir otra imagen o archivo** y **Pegar del portapapeles** en la pantalla de imagen y, al final, los "Detalles". La **acción principal** es la primera acción del contenido: **Abrir enlace** (o **Abrir en <app>**) para un enlace web, un producto GS1 con enlace y una factura argentina o española; **Conectarse** para una red Wi-Fi (**Mostrar contraseña** va después de **Leer detalles**); **Agregar a contactos** para un contacto (**Escribir por WhatsApp** va después de **Leer detalles**); **Agregar al calendario**; **Llamar**; **Iniciar sesión con este código** para un código de inicio de sesión con clave de paso, que se lo pasa a la pantalla de claves del propio sistema (`ACTION_VIEW` con la dirección `FIDO:/`). Un código para configurar la verificación en dos pasos ofrece **Mostrar clave secreta** después de **Leer detalles**, nunca como acción principal. Cualquier otro resultado no tiene una acción propia, así que la acción principal es **Escanear de nuevo** en la cámara y **Elegir otra imagen o archivo** en la pantalla de imagen, que entonces aparece una sola vez, justo después de la oración. El enlace al prospecto llega después de que se anuncia el resultado y nunca es la acción principal, así que el botón grande no cambia bajo los dedos de la persona. Si no se encuentra ningún código, o hay un error, **Elegir otra** es la acción principal y **Pegar** queda secundaria; la lista de varios códigos y la primera pantalla de elección conservan sus botones como estaban, todos secundarios. Cada botón de resultado tiene un área táctil de al menos 48dp y su texto se mide en `sp`. Los interruptores de linterna y sonidos de la cámara quedan donde estaban. El foco se comporta como antes: al leer un código va a la oración del resultado, **Escanear de nuevo** lo lleva al título de la pantalla, guardar, cambiar o borrar un nombre lo devuelve a la oración, y al volver de otra app queda en el mismo botón, porque los botones no se reconstruyen cuando la pantalla se reanuda. No cambia nada en `ScanResult`.


**Detalles plegables.** Desde el 2026-11-12 el encabezado "Detalles" de `ScanActivity` y `ImageScanActivity` es un interruptor. Sigue siendo un encabezado de accesibilidad, así que la navegación por encabezados sigue llegando a él, y se anuncia como un botón que dice "expandido" o "contraído" una sola vez. No ofrece acciones de accesibilidad aparte para expandir o contraer, porque TalkBack diría el estado dos veces; se alterna con un doble toque. Mide al menos 48dp de alto y termina con un chevron decorativo, hacia arriba cuando los detalles se ven y hacia abajo cuando están plegados. Al contraerlo se oculta todo lo que tiene debajo: la identidad, la búsqueda y las demás líneas de detalle, el aviso de búsqueda desactivada y **Activar en Configuración**. Las acciones de arriba nunca se ocultan ni se reconstruyen, así que el foco de TalkBack se queda en el interruptor. Los detalles empiezan expandidos y la última elección se recuerda en un pequeño archivo de preferencias privado (`details_expanded_state`, clave `expanded`) dentro de la aplicación anfitriona, que comparten las dos pantallas: vale para todos los resultados siguientes y sobrevive a la rotación y a los reinicios. Contraer no cambia nada más: **Leer detalles**, la lectura automática de Configuración y **Copiar** siguen usando todas las líneas de detalle, porque leen los datos, no las vistas. Un resultado sin detalles no tiene interruptor. `ScanResult` no cambia.

**Orden de los detalles del resultado.** En `ScanActivity` y `ImageScanActivity`, bajo el encabezado "Detalles", TalkBack lee: el formato y el código del producto, luego la búsqueda (nombre, marca o laboratorio, cantidad o receta, las advertencias del envase, fuente, o la única línea de estado: no encontrado, sin internet, la base no respondió, búsqueda desactivada, la etiqueta que puso la persona), y, al final, el resto de los detalles del contenido (vencimiento, lote, número de serie...). Desde el 2026-11-12 los botones de etiqueta personal ("Guardar un nombre para este producto" seguido de "Escanear el texto del producto", o "Cambiar nombre" y "Borrar nombre") y su confirmación ("Nombre guardado") ya no están en los detalles: están entre las acciones, arriba de los detalles (ver "Orden de un solo resultado" más abajo). El aviso de búsqueda desactivada y **Activar en Configuración** siguen en los detalles. **Copiar** sigue el orden de los detalles. Cuando el producto tiene nombre, las advertencias del envase también cierran la frase del resultado, así que `ScanResult.description` puede traerlas después de "Aceptar y volver"; no se agregan a `ScanResult.warnings`. Un producto que la base tiene pero sin nombre no es "no encontrado": la búsqueda muestra "La base tiene este producto, pero sin nombre", luego la marca y la cantidad que sí tiene y la fuente, y se ofrece el botón para guardar un nombre. También se ofrece cuando no hubo respuesta (sin internet, o la base no respondió), porque guardar un nombre y leer el texto del producto no necesitan conexión. "No se encontró el producto." queda solo para un código que la base no conoce. **Escanear el texto del producto** abre la pantalla de texto del producto (`PackageTextActivity`, interna) para convertir el texto impreso en el nombre: la cámara en la pantalla de cámara, la misma imagen en la pantalla de imagen (no con un documento, cuya imagen de página no se conserva). No se muestra cuando ya hay un nombre guardado. La pantalla dice "Nombre guardado" si se guardó un nombre, y la fecha de vencimiento que pueda leer se dice pero nunca se guarda. `ScanResult` no cambia. Desde el 2026-11-11 los dos botones dicen «Escanear» porque «leer» en el resto de la app significa leer en voz alta, y «texto» distingue «Escanear texto de nuevo» del «Escanear de nuevo» del resultado.

### Productos guardados

Un producto encontrado se guarda en el teléfono, de modo que un escaneo repetido se responde sin solicitud, también sin conexión y también con la búsqueda desactivada:

- Solo se guardan los resultados `Found`: el nombre, la marca, la cantidad y las advertencias del envase, con el número del código de barras, la preferencia de idioma del nombre y el **día** de la búsqueda como día de época (nunca una hora). No hay conteo de escaneos ni historial. Un producto no encontrado nunca se guarda.
- Con la búsqueda activada y conexión, una entrada de 30 días o menos responde sin solicitud; de lo contrario el producto se busca de nuevo. Sin conexión responde una entrada de cualquier antigüedad. Con la búsqueda desactivada responde una entrada de cualquier antigüedad y nunca se solicita ni se guarda nada.
- Se conservan como máximo 500 entradas; se descarta primero el día más antiguo.
- Los datos son un archivo JSON privado y pequeño en `Context.noBackupFilesDir`, que Android nunca respalda ni transfiere, por lo que sus reglas de copia de seguridad no necesitan cambios. Desinstalar la aplicación o borrar su almacenamiento lo elimina.
- `SenseScanSettings(context).clearSavedProducts()` lo borra, igual que «Borrar datos guardados» en `ChannelSettingsActivity`. También borra los nombres que guardó el usuario y los PDF que SenseScan descargó para abrir un enlace, pero no los guardados en Descargas. Llámelo, por ejemplo, desde su propia pantalla de privacidad. A propósito no hay ninguna API para leer los productos guardados.
- Si publica una política de privacidad, indique que estos productos se guardan en el teléfono; la página de política de SenseScan sirve de modelo.

### Notas sobre hilos

No necesita gestionar los hilos usted mismo para usar las pantallas: `ScanActivity` e `ImageScanActivity` ya ejecutan fuera del hilo principal el análisis de cámara, ML Kit, la alternativa ZXing y la llamada HTTP de búsqueda de producto, y entregan cada resultado al hilo principal antes de que llegue a su `ActivityResultCallback`. Si construye su propia interfaz de escaneo directamente sobre `CodeScanner` o `ImageCodeReader` de `:scanner-android` (ambos públicos), tenga en cuenta que sus callbacks ya se publican en el hilo principal, pero el trabajo de decodificación se realiza en ejecutores en segundo plano.

### Diagnósticos

Los registros de diagnóstico usan la etiqueta `SenseScanDiag` (más `SenseScanPerf` para el costo del análisis, ver arriba) (`CodeScanner`, `VibrationSettingsProbe`) y, para la búsqueda de producto, la etiqueta `ProductLookupClient`. Registran tipos de resultado, conteos, duraciones y, para un valor decodificado, un hash y una longitud (salvo para un DNI argentino o una licencia de conducir, que se registran solo como "personalData"), pero nunca un valor escaneado, un número de código de barras ni contenido personal.

### Límites conocidos

- El reintento con ZXing de `ImageScanActivity` (usado cuando la primera pasada de ML Kit no encuentra nada) decodifica la imagen elegida reducida a un máximo de 2048 px en su lado mayor antes de entregarla a ZXing.
- La cobertura de Open Food Facts es solo de alimentos y, según las propias pruebas del proyecto, escasa para productos de marca propia de tiendas en algunas regiones; una búsqueda puede devolver "no encontrado" para un producto real.
- Simbologías de código de barras admitidas (ML Kit, con la alternativa ZXing para un subconjunto que ML Kit no detecta): QR Code, EAN-13, EAN-8, UPC-A, UPC-E, Code 39, Code 93, Code 128, Codabar, ITF, Data Matrix, PDF417 y Aztec.
- DNI argentino: solo el código de barras del frente del documento vigente se lee como datos estructurados (véase "DNI argentino" más arriba). Los DNI anteriores se leen como texto.

## Lista de verificación

- [ ] `:ui-android` (y sus módulos transitivos `:guidance-core`, `:scanner-android`, `:feedback-android`) agregados como módulos Gradle locales.
- [ ] Lanzador de `ScanContract`/`ScanOutcomeContract` registrado como propiedad, antes de `STARTED`.
- [ ] `ImageScanContract`/`ImageScanOutcomeContract` ofrecidos en un lugar accesible, si `ScanContract` se incorpora directamente.
- [ ] `ScanOutcome.Used` / `ReadNotUsed` / `Cancelled` / `Error` manejados todos por separado.
- [ ] Si usa `returnAtOnce`: la pantalla siguiente se anuncia y nada se paga ni se abre sin confirmación.
- [ ] `ScanResult.warnings` mostrado o utilizado, y valores desconocidos de `ScanWarningKind` / `ScanErrorReason` manejados con una rama por defecto.
- [ ] Si su aplicación maneja `ScanResult.dni` (un DNI argentino vigente): tratado como dato personal, sin registrarlo ni guardarlo sin motivo.
- [ ] Manifiesto combinado revisado: los permisos `CAMERA`, `VIBRATE` e `INTERNET` son esperados y aceptables para su aplicación.
- [ ] Decidido si se recibirán imágenes compartidas desde otras aplicaciones (su propio filtro de intents `SEND` que reenvía a `ImageScanActivity.intentForSharedImage`, aceptando solo `content://`).
- [ ] Decidido si se expondrá `ChannelSettingsActivity` a sus usuarios.
- [ ] Decidido si se cambiarán los ajustes de SenseScan desde el código con `SenseScanSettings` (la búsqueda de producto solo se puede desactivar desde el código, nunca activar).
- [ ] Decidido si sus propias pantallas deben adoptar `SenseScanLanguage` y `SenseScanTheme`.
- [ ] Verificado con TalkBack activado: el contenido se anuncia y cualquier acción sigue requiriendo un toque explícito.

## Enlaces web

Los enlaces web (`http` y `https`) que SenseScan abre, como un enlace escaneado después de su confirmación, se abren en una Custom Tab: la página se muestra dentro de la aplicación, con un botón para cerrar y volver, y "Abrir en el navegador" en su menú. Si el teléfono no tiene un navegador con Custom Tabs, el enlace se abre en el navegador predeterminado, y si no hay ningún navegador, SenseScan lo avisa. WhatsApp, el marcador, el correo, Wi-Fi, los contactos y el calendario conservan sus propios intents del sistema. Para esto, `:ui-android` depende de `androidx.browser:browser`, que Gradle resuelve por usted.

Después de la confirmación y antes de abrir la página, SenseScan le pregunta al sitio qué hay en esa dirección. Un PDF de hasta 25 MB se descarga en la caché privada de su aplicación, en `cacheDir/pdf`, y se abre en el lector de PDF del teléfono. Sin un lector de PDF, la persona puede guardarlo en Descargas (Android 10 o posterior) o abrir el enlace en el navegador. Los PDF de más de un día se borran cuando se descarga otro, y `clearSavedProducts()` los borra todos.

Un enlace seguro a WhatsApp, Telegram, Instagram, Facebook, TikTok, X, LinkedIn o YouTube se anuncia por lo que abre y de quién es, igual en Android y en iOS: «Chat de WhatsApp con +5491112345678», con «, mensaje …» cuando el enlace trae un texto ya escrito, «Invitación a un grupo de WhatsApp», «Chat de Telegram con @usuario», «Perfil de Instagram @usuario», «Página de Facebook nombre», «Perfil de LinkedIn», «Canal de YouTube @usuario» o «Video de YouTube». Solo se reconoce el dominio propio de cada red, así que una imitación o un enlace no seguro conservan su oración y sus advertencias de siempre, y un enlace sin una forma clara (una publicación suelta, un enlace para compartir) sigue diciendo «Enlace a …». En estos enlaces la oración ya no nombra la app que los abre; los detalles, el botón **Abrir en …** y la confirmación sí lo hacen.
