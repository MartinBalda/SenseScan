package com.sensescan.guidance.wording

/**
 * What the screen that reads the text printed on a product package says: the guidance, the
 * camera permission, the count of lines found, how to turn the product, and the expiry date read
 * from the text. They used to be the `sensescan_package_*`
 * strings of `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each old name. The
 * screen's title, its buttons and the visible-only «Reading the text…» stay native.
 */
object PackageTextKeys {
    val guidance = PhraseKey("package.guidance", note = packageNote("al empezar a leer con la cámara, para indicar hacia dónde apuntarla"))
    val cameraRationale = PhraseKey("package.camera_permission.rationale", note = packageNote("antes de pedir el permiso de cámara, para explicar por qué se pide"))
    val cameraDenied = PhraseKey("package.camera_permission.denied", note = packageNote("cuando la persona rechazó el permiso de cámara"))
    val cameraError = PhraseKey("package.error.camera", note = packageNote("cuando la cámara no se pudo iniciar"))
    val readError = PhraseKey("package.error.read", note = packageNote("cuando no se pudo leer el texto de una foto del producto"))
    val none = PhraseKey("package.none", note = packageNote("cuando la lectura no encontró ningún texto"))
    val found = PluralKey(
        "package.found",
        note = packageNote("cuando se encontraron líneas de texto; la persona marca las que forman el nombre. %1\$d es cuántas líneas"),
    )
    val upsideDown = PhraseKey("package.orientation.upside_down", note = turnNote("al revés", "girar el producto"))
    val turnClockwise = PhraseKey("package.orientation.clockwise", note = turnNote("de costado", "girarlo un cuarto de vuelta en el sentido de las agujas del reloj"))
    val turnCounterclockwise = PhraseKey("package.orientation.counterclockwise", note = turnNote("de costado", "girarlo un cuarto de vuelta en sentido contrario a las agujas del reloj"))
    val checkOne = PhraseKey("package.check_one", note = packageNote("cuando la persona pide usar el texto como nombre sin marcar ninguna línea"))
    val expiryMonth = PhraseKey("package.expiry.month", note = expiryNote("solo mes y año, por ejemplo «agosto de 2027»; todavía no venció"))
    val expiryDay = PhraseKey("package.expiry.day", note = expiryNote("con día, mes y año, por ejemplo «31 de agosto de 2027»; todavía no venció"))
    val expiryMonthPast = PhraseKey("package.expiry.month_past", note = expiryNote("solo mes y año; ya venció"))
    val expiryDayPast = PhraseKey("package.expiry.day_past", note = expiryNote("con día, mes y año; ya venció"))

    internal val all: List<PhraseKey> = listOf(
        guidance, cameraRationale, cameraDenied, cameraError, readError, none, upsideDown, turnClockwise, turnCounterclockwise, checkOne,
        expiryMonth, expiryDay, expiryMonthPast, expiryDayPast,
    )

    internal val plurals: List<PluralKey> = listOf(found)

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        guidance.id to "sensescan_package_text_guidance",
        cameraRationale.id to "sensescan_package_text_camera_rationale",
        cameraDenied.id to "sensescan_package_text_camera_denied",
        cameraError.id to "sensescan_package_text_camera_error",
        readError.id to "sensescan_package_text_read_error",
        none.id to "sensescan_package_text_none",
        upsideDown.id to "sensescan_package_text_upside_down",
        turnClockwise.id to "sensescan_package_text_turn_clockwise",
        turnCounterclockwise.id to "sensescan_package_text_turn_counterclockwise",
        checkOne.id to "sensescan_package_text_check_one",
        expiryMonth.id to "sensescan_package_expiry_month",
        expiryDay.id to "sensescan_package_expiry_day",
        expiryMonthPast.id to "sensescan_package_expiry_month_past",
        expiryDayPast.id to "sensescan_package_expiry_day_past",
        found.id to "sensescan_package_text_found",
    )
}

private fun packageNote(case: String): String =
    "Pantalla que lee con la cámara el texto impreso en un producto, por ejemplo su nombre o la fecha de vencimiento; " +
        "se dice y se muestra $case."

private fun turnNote(how: String, turn: String): String =
    packageNote("después de la cantidad de líneas cuando el texto se leyó $how, para que la persona sepa que tiene que $turn")

private fun expiryNote(form: String): String =
    "Fecha de vencimiento leída del texto impreso en el producto; no se guarda. Se dice y se muestra arriba de la " +
        "lista de líneas. %1\$s es la fecha ya escrita en el idioma, $form."
