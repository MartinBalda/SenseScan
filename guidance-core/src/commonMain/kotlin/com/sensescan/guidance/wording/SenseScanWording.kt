package com.sensescan.guidance.wording

import com.sensescan.guidance.speech.SpeechEvent
import com.sensescan.guidance.speech.VoiceDirection
import com.sensescan.guidance.wording.english.englishWording
import com.sensescan.guidance.wording.spanish.spanishWording

/**
 * The live guidance cues: short phrases spoken while the user aims the camera, plus the voice
 * sample of the speech settings. They used to be the
 * `sensescan_speech_*` strings of `:feedback-android`; [SenseScanWording.legacyAndroidNames]
 * keeps each old name.
 *
 * The context notes are in Spanish, because the translators read Spanish; they
 * become the «Contexto» column of the translation spreadsheet.
 */
object GuideKeys {
    val codeFound = PhraseKey(
        "guide.code_found",
        note = "Se dice al ver un código en la cámara, antes de poder leerlo. Muy breve: suena mientras TalkBack habla.",
    )
    val holdStill = PhraseKey(
        "guide.hold_still",
        note = "Se dice cuando el código quedó bien encuadrado: la persona debe dejar quieto el teléfono para que se lea.",
    )
    val scanned = PhraseKey(
        "guide.scanned",
        note = "Se dice en cuanto el código se leyó; enseguida sigue lo que dice el código.",
    )
    val codeLost = PhraseKey(
        "guide.code_lost",
        note = "Se dice cuando el código que se estaba siguiendo salió de la cámara.",
    )
    val codeUnreadable = PhraseKey(
        "guide.code_unreadable",
        note = "Se dice cuando se siguió algo parecido a un código durante un rato sin poder leerlo. Puede no ser un código.",
    )
    val tooClose = PhraseKey(
        "guide.too_close",
        note = "Se dice cuando el código está alineado pero tan cerca que la cámara no logra enfocarlo.",
    )
    val voiceSample = PhraseKey(
        "guide.voice_sample",
        note = "Frase de prueba que se dice al cambiar la voz, la velocidad o el volumen en los ajustes.",
    )

    val directionLeft = PhraseKey("guide.direction.left", note = directionNote("la izquierda"))
    val directionRight = PhraseKey("guide.direction.right", note = directionNote("la derecha"))
    val directionUp = PhraseKey("guide.direction.up", note = directionNote("arriba"))
    val directionDown = PhraseKey("guide.direction.down", note = directionNote("abajo"))
    val directionCloser = PhraseKey("guide.direction.closer", note = directionNote("más cerca del código"))

    val movePhoneLeft = PhraseKey("guide.move_phone.left", note = movePhoneNote("la izquierda"))
    val movePhoneRight = PhraseKey("guide.move_phone.right", note = movePhoneNote("la derecha"))
    val movePhoneUp = PhraseKey("guide.move_phone.up", note = movePhoneNote("arriba"))
    val movePhoneDown = PhraseKey("guide.move_phone.down", note = movePhoneNote("abajo"))
    val movePhoneCloser = PhraseKey("guide.move_phone.closer", note = movePhoneNote("más cerca del código"))

    val vibrationOff = PhraseKey(
        "guide.vibration_off",
        note = "Aviso al abrir la cámara cuando la vibración del sistema está apagada y la app quiere guiar vibrando.",
    )
    val torchOn = PhraseKey(
        "guide.torch_on",
        note = "Se dice cuando la app enciende sola la linterna trasera porque hay poca luz.",
    )

    /** The cue for [event]. */
    fun of(event: SpeechEvent): PhraseKey = when (event) {
        SpeechEvent.CODE_SIGHTED -> codeFound
        SpeechEvent.CODE_ALIGNED -> holdStill
        SpeechEvent.CODE_DECODED -> scanned
        SpeechEvent.CODE_LOST -> codeLost
        SpeechEvent.CODE_UNREADABLE -> codeUnreadable
        SpeechEvent.CODE_TOO_CLOSE -> tooClose
    }

    /** The one-word direction: "move the phone this way". */
    fun direction(direction: VoiceDirection): PhraseKey = when (direction) {
        VoiceDirection.LEFT -> directionLeft
        VoiceDirection.RIGHT -> directionRight
        VoiceDirection.UP -> directionUp
        VoiceDirection.DOWN -> directionDown
        VoiceDirection.CLOSER -> directionCloser
    }

    /** The full phrase for the first direction of a scan, which names the phone. */
    fun movePhone(direction: VoiceDirection): PhraseKey = when (direction) {
        VoiceDirection.LEFT -> movePhoneLeft
        VoiceDirection.RIGHT -> movePhoneRight
        VoiceDirection.UP -> movePhoneUp
        VoiceDirection.DOWN -> movePhoneDown
        VoiceDirection.CLOSER -> movePhoneCloser
    }

    internal val all: List<PhraseKey> = listOf(
        codeFound, holdStill, scanned, codeLost, codeUnreadable, tooClose, voiceSample,
        directionLeft, directionRight, directionUp, directionDown, directionCloser,
        movePhoneLeft, movePhoneRight, movePhoneUp, movePhoneDown, movePhoneCloser,
        vibrationOff, torchOn,
    )
}

private fun directionNote(where: String): String =
    "Una sola palabra durante la guía: mover el teléfono hacia $where. Lo más corta posible."

private fun movePhoneNote(where: String): String =
    "Primera indicación de cada escaneo: mover el teléfono hacia $where. Nombra el teléfono para que se entienda qué se mueve."

/**
 * The names of the barcode symbologies, said after a scanned code's sentence ("<sentence>,
 * <format>") and returned as a scan result's format name. They used to be the `sensescan_barcode_format_*` strings of
 * `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each old name.
 *
 * A linear (1D) symbology is named "<format> barcode" ("Código de barras <formato>", T13); a 2D
 * or generic one keeps its plain name ("QR code", "Data Matrix code", "Code"). Most are proper
 * technical names and stay the same across languages; only the "barcode"/"code" wording and
 * the generic fallback differ.
 */
object FormatKeys {
    val qrCode = PhraseKey("format.qr_code", note = twoDNote("QR"))
    val ean13 = PhraseKey("format.ean_13", note = linearNote("EAN-13", "los productos del supermercado"))
    val ean8 = PhraseKey("format.ean_8", note = linearNote("EAN-8", "productos chicos"))
    val upcA = PhraseKey("format.upc_a", note = linearNote("UPC-A", "productos de Estados Unidos y Canadá"))
    val upcE = PhraseKey("format.upc_e", note = linearNote("UPC-E", "productos chicos de Estados Unidos y Canadá"))
    val code39 = PhraseKey("format.code_39", note = linearNote("Code 39", "etiquetas industriales"))
    val code93 = PhraseKey("format.code_93", note = linearNote("Code 93", "etiquetas de logística"))
    val code128 = PhraseKey("format.code_128", note = linearNote("Code 128", "envíos y etiquetas"))
    val codabar = PhraseKey("format.codabar", note = linearNote("Codabar", "bibliotecas y laboratorios"))
    val itf = PhraseKey("format.itf", note = linearNote("ITF", "cajas de embalaje"))
    val dataMatrix = PhraseKey("format.data_matrix", note = twoDNote("Data Matrix"))
    val pdf417 = PhraseKey("format.pdf417", note = twoDNote("PDF417"))
    val aztec = PhraseKey("format.aztec", note = twoDNote("Aztec"))
    val gs1Databar = PhraseKey("format.gs1_databar", note = linearNote("GS1 DataBar", "frutas, verduras y cupones"))
    val gs1DatabarExpanded = PhraseKey(
        "format.gs1_databar_expanded",
        note = linearNote("GS1 DataBar Expanded", "productos frescos con peso o vencimiento"),
    )
    val maxicode = PhraseKey("format.maxicode", note = twoDNote("MaxiCode"))
    val generic = PhraseKey(
        "format.generic",
        note = "Nombre de formato cuando no se sabe qué tipo de código se leyó. Una sola palabra: «código».",
    )

    internal val all: List<PhraseKey> = listOf(
        qrCode, ean13, ean8, upcA, upcE, code39, code93, code128, codabar, itf,
        dataMatrix, pdf417, aztec, gs1Databar, gs1DatabarExpanded, maxicode, generic,
    )
}

private fun linearNote(name: String, usedOn: String): String =
    "Nombre del formato que se dice después de leer un código de barras lineal, usado en $usedOn. " +
        "«$name» es un nombre propio y no se traduce; solo se traduce «código de barras»."

private fun twoDNote(name: String): String =
    "Nombre del formato que se dice después de leer un código bidimensional. " +
        "«$name» es un nombre propio y no se traduce; solo se traduce «código»."

/**
 * The names of ARCA's voucher types, said when an Argentine invoice's QR code is read ("Factura
 * B"). ARCA is Argentina's tax agency; the code printed in the QR (`tipoCmp`) follows its web
 * service `FEParamGetTiposCbte` ("Tipos de Comprobantes"), not verified against ARCA's own table
 * online. They used to be the `sensescan_arca_voucher_*` strings of `:ui-android`; [SenseScanWording.legacyAndroidNames]
 * keeps each old name.
 */
object ArcaKeys {
    val invoiceA = PhraseKey("arca.voucher.invoice_a", note = arcaNote("Factura A"))
    val debitNoteA = PhraseKey("arca.voucher.debit_note_a", note = arcaNote("Nota de débito A"))
    val creditNoteA = PhraseKey("arca.voucher.credit_note_a", note = arcaNote("Nota de crédito A"))
    val receiptA = PhraseKey("arca.voucher.receipt_a", note = arcaNote("Recibo A"))
    val invoiceB = PhraseKey("arca.voucher.invoice_b", note = arcaNote("Factura B"))
    val debitNoteB = PhraseKey("arca.voucher.debit_note_b", note = arcaNote("Nota de débito B"))
    val creditNoteB = PhraseKey("arca.voucher.credit_note_b", note = arcaNote("Nota de crédito B"))
    val receiptB = PhraseKey("arca.voucher.receipt_b", note = arcaNote("Recibo B"))
    val invoiceC = PhraseKey("arca.voucher.invoice_c", note = arcaNote("Factura C"))
    val debitNoteC = PhraseKey("arca.voucher.debit_note_c", note = arcaNote("Nota de débito C"))
    val creditNoteC = PhraseKey("arca.voucher.credit_note_c", note = arcaNote("Nota de crédito C"))
    val receiptC = PhraseKey("arca.voucher.receipt_c", note = arcaNote("Recibo C"))
    val invoiceE = PhraseKey("arca.voucher.invoice_e", note = arcaNote("Factura de exportación E"))
    val debitNoteE = PhraseKey("arca.voucher.debit_note_e", note = arcaNote("Nota de débito E"))
    val creditNoteE = PhraseKey("arca.voucher.credit_note_e", note = arcaNote("Nota de crédito E"))
    val invoiceM = PhraseKey("arca.voucher.invoice_m", note = arcaNote("Factura M"))
    val debitNoteM = PhraseKey("arca.voucher.debit_note_m", note = arcaNote("Nota de débito M"))
    val creditNoteM = PhraseKey("arca.voucher.credit_note_m", note = arcaNote("Nota de crédito M"))
    val receiptM = PhraseKey("arca.voucher.receipt_m", note = arcaNote("Recibo M"))
    val smeInvoiceA = PhraseKey("arca.voucher.sme_invoice_a", note = arcaNote("Factura de crédito electrónica MiPyME A", sme = true))
    val smeDebitNoteA = PhraseKey("arca.voucher.sme_debit_note_a", note = arcaNote("Nota de débito de factura de crédito electrónica MiPyME A", sme = true))
    val smeCreditNoteA = PhraseKey("arca.voucher.sme_credit_note_a", note = arcaNote("Nota de crédito de factura de crédito electrónica MiPyME A", sme = true))
    val smeInvoiceB = PhraseKey("arca.voucher.sme_invoice_b", note = arcaNote("Factura de crédito electrónica MiPyME B", sme = true))
    val smeDebitNoteB = PhraseKey("arca.voucher.sme_debit_note_b", note = arcaNote("Nota de débito de factura de crédito electrónica MiPyME B", sme = true))
    val smeCreditNoteB = PhraseKey("arca.voucher.sme_credit_note_b", note = arcaNote("Nota de crédito de factura de crédito electrónica MiPyME B", sme = true))
    val smeInvoiceC = PhraseKey("arca.voucher.sme_invoice_c", note = arcaNote("Factura de crédito electrónica MiPyME C", sme = true))
    val smeDebitNoteC = PhraseKey("arca.voucher.sme_debit_note_c", note = arcaNote("Nota de débito de factura de crédito electrónica MiPyME C", sme = true))
    val smeCreditNoteC = PhraseKey("arca.voucher.sme_credit_note_c", note = arcaNote("Nota de crédito de factura de crédito electrónica MiPyME C", sme = true))

    /** The voucher types by the code ARCA gives them; an unknown code has no entry. */
    val byVoucherCode: Map<String, PhraseKey> = mapOf(
        "1" to invoiceA,
        "2" to debitNoteA,
        "3" to creditNoteA,
        "4" to receiptA,
        "6" to invoiceB,
        "7" to debitNoteB,
        "8" to creditNoteB,
        "9" to receiptB,
        "11" to invoiceC,
        "12" to debitNoteC,
        "13" to creditNoteC,
        "15" to receiptC,
        "19" to invoiceE,
        "20" to debitNoteE,
        "21" to creditNoteE,
        "51" to invoiceM,
        "52" to debitNoteM,
        "53" to creditNoteM,
        "54" to receiptM,
        "201" to smeInvoiceA,
        "202" to smeDebitNoteA,
        "203" to smeCreditNoteA,
        "206" to smeInvoiceB,
        "207" to smeDebitNoteB,
        "208" to smeCreditNoteB,
        "211" to smeInvoiceC,
        "212" to smeDebitNoteC,
        "213" to smeCreditNoteC,
    )

    /** The voucher type of ARCA [code] ("6" -> [invoiceB]), or null when the code is unknown. */
    fun voucherType(code: String): PhraseKey? = byVoucherCode[code]

    internal val all: List<PhraseKey> = listOf(
        invoiceA, debitNoteA, creditNoteA, receiptA, invoiceB, debitNoteB,
        creditNoteB, receiptB, invoiceC, debitNoteC, creditNoteC, receiptC,
        invoiceE, debitNoteE, creditNoteE, invoiceM, debitNoteM, creditNoteM,
        receiptM, smeInvoiceA, smeDebitNoteA, smeCreditNoteA, smeInvoiceB, smeDebitNoteB,
        smeCreditNoteB, smeInvoiceC, smeDebitNoteC, smeCreditNoteC,
    )
}

private fun arcaNote(name: String, sme: Boolean = false): String =
    "Tipo de comprobante que se dice al leer el código QR de una factura argentina: «$name». " +
        "ARCA es la agencia de impuestos de Argentina y este es el nombre legal del comprobante. " +
        (if (sme) "MiPyME quiere decir micro, pequeña y mediana empresa. " else "") +
        "La letra final (A, B, C, E o M) es la clase del comprobante y no se traduce. " +
        "Si el idioma no tiene un nombre equivalente claro, puede convenir dejarlo como en Argentina."

/**
 * What reading a document (PDF, Word, PowerPoint, Excel, LibreOffice) says: its progress, where a
 * code was found, and why nothing or not everything was read. They used to be the announced `sensescan_document_*` strings of
 * `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each old name. The progress dialog's
 * title and the place prefix of each several-codes button are screen labels and stay native.
 *
 * The plurals in [plurals] pick their form by a count, as Android's `getQuantityString` does.
 */
object DocumentKeys {
    val reading = PhraseKey(
        "document.reading",
        note = "Se muestra y se dice en la pantalla de lectura mientras la app lee un documento que la persona eligió o compartió.",
    )
    val progressOpening = PhraseKey(
        "document.progress.opening",
        note = "Primer mensaje del cuadro de progreso al empezar a leer un documento, antes de llegar a la primera página. TalkBack lo dice al aparecer.",
    )
    val progressPage = PhraseKey("document.progress.page", note = progressNote("página de un PDF", total = true))
    val progressPageNoTotal = PhraseKey("document.progress.page_no_total", note = progressNote("página de un PDF", total = false))
    val progressSlide = PhraseKey("document.progress.slide", note = progressNote("diapositiva de una presentación", total = true))
    val progressSlideNoTotal = PhraseKey("document.progress.slide_no_total", note = progressNote("diapositiva de una presentación", total = false))
    val progressImage = PhraseKey("document.progress.image", note = progressNote("imagen dentro de un documento", total = true))
    val progressImageNoTotal = PhraseKey("document.progress.image_no_total", note = progressNote("imagen dentro de un documento", total = false))
    val foundPage = PhraseKey("document.found.page", note = foundNote("la página del PDF"))
    val foundSlide = PhraseKey("document.found.slide", note = foundNote("la diapositiva"))
    val foundImage = PhraseKey("document.found.image", note = foundNote("la imagen dentro del documento"))
    val foundSheet = PhraseKey(
        "document.found.sheet",
        note = "Línea de detalle del resultado cuando una planilla de cálculo tenía un solo código, en una imagen que no está " +
            "en ninguna celda: en qué hoja estaba. %1\$s es el nombre de la hoja, tal como lo escribió quien hizo la planilla.",
    )
    val foundSheetCell = PhraseKey(
        "document.found.sheet_cell",
        note = "Línea de detalle del resultado cuando una planilla de cálculo tenía un solo código: en qué hoja y en qué celda " +
            "empieza la imagen. %1\$s es el nombre de la hoja, tal como lo escribió quien hizo la planilla; %2\$s es la celda, como B3.",
    )
    val noCode = PhraseKey(
        "document.no_code",
        note = "Se dice cuando se terminó de leer un documento y no tenía ningún código.",
    )
    val noCodeFormFields = PhraseKey(
        "document.no_code_form_fields",
        note = "Se dice en lugar del mensaje anterior cuando el PDF no tenía ningún código legible pero tiene campos de formulario, " +
            "que la app no puede leer y donde podría haber un código. «SenseScan» es el nombre de la app y no se traduce.",
    )
    val noReadableImages = PhraseKey(
        "document.no_readable_images",
        note = "Se agrega después de «no se encontró ningún código» cuando no se pudo leer ni una página ni una imagen del documento.",
    )
    val errorPassword = PhraseKey(
        "document.error.password",
        note = "Se dice cuando el PDF elegido tiene contraseña y no se puede abrir.",
    )
    val errorUnreadable = PhraseKey(
        "document.error.unreadable",
        note = "Se dice cuando el documento está dañado o no se pudo abrir por otra razón.",
    )
    val errorUnsupported = PhraseKey(
        "document.error.unsupported",
        note = "Se dice cuando la persona eligió o compartió un tipo de archivo que la app no sabe leer.",
    )
    val errorTooLarge = PhraseKey(
        "document.error.too_large",
        note = "Se dice cuando el documento es demasiado grande para leerlo en el teléfono.",
    )

    val skippedPages = PluralKey(
        "document.skipped.pages",
        note = "Se agrega al resultado de un PDF cuando algunas páginas no se pudieron leer. %1\$d es la cantidad de páginas; " +
            "la forma «one» es para 1 y la forma «other» para el resto.",
    )
    val skippedImages = PluralKey(
        "document.skipped.images",
        note = "Se agrega al resultado de un documento que no es PDF cuando algunas imágenes no se pudieron leer. " +
            "%1\$d es la cantidad de imágenes; la forma «one» es para 1 y la forma «other» para el resto.",
    )
    val skippedOfLimit = PluralKey(
        "document.skipped.of_limit",
        note = "Se dice justo después de «se leyeron las primeras N páginas» o «imágenes» cuando algunas de ellas no se pudieron leer. " +
            "%1\$d es cuántas no se pudieron leer; «ellas» son esas páginas o imágenes. La forma «one» es para 1 y «other» para el resto.",
    )
    val limitPages = PluralKey(
        "document.limit.pages",
        note = "Se agrega al resultado cuando el PDF era tan largo que solo se leyó hasta un límite de páginas. " +
            "%1\$d es cuántas páginas se leyeron; la forma «one» (una sola página) no lo dice.",
    )
    val limitImages = PluralKey(
        "document.limit.images",
        note = "Se agrega al resultado cuando el documento tenía tantas imágenes, o tan pesadas, que solo se leyó hasta un límite. " +
            "%1\$d es cuántas imágenes se leyeron; la forma «one» (una sola imagen) no lo dice.",
    )

    internal val all: List<PhraseKey> = listOf(
        reading, progressOpening, progressPage, progressPageNoTotal, progressSlide, progressSlideNoTotal,
        progressImage, progressImageNoTotal, foundPage, foundSlide, foundImage, foundSheet, foundSheetCell, noCode, noCodeFormFields,
        noReadableImages, errorPassword, errorUnreadable, errorUnsupported, errorTooLarge,
    )

    internal val plurals: List<PluralKey> = listOf(skippedPages, skippedImages, skippedOfLimit, limitPages, limitImages)
}

private fun progressNote(item: String, total: Boolean): String =
    "Mensaje del cuadro de progreso mientras se lee un documento; TalkBack lo dice cada vez que cambia. " +
        "%1\$d es el número de la $item que se está leyendo" +
        (if (total) "; %2\$d es el total." else ". Se usa cuando todavía no se sabe el total.")

private fun foundNote(where: String): String =
    "Línea de detalle del resultado cuando un documento tenía un solo código: dónde estaba. %1\$d es el número de $where."

/**
 * What SenseScan says about a personal label: the name the user gives a product, saved only on
 * this phone, which the result says instead of a database lookup. They used to be the announced `sensescan_label_*` strings of
 * `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each old name. The buttons, the
 * dialog titles, the dialog message and the field's name are screen labels and stay native.
 */
object LabelKeys {
    val spoken = PhraseKey(
        "label.spoken",
        note = "Se dice como resultado al escanear un producto al que la persona le guardó un nombre en este teléfono. " +
            "%1\$s es ese nombre, tal como la persona lo escribió.",
    )
    val named = PhraseKey(
        "label.named",
        note = "Nombre del producto dentro de la frase del resultado, cuando viene de un nombre que la persona guardó en este teléfono. " +
            "%1\$s es ese nombre; el paréntesis aclara que no viene de una base de datos.",
    )
    val source = PhraseKey(
        "label.source",
        note = "Última línea de los detalles del resultado: el nombre del producto lo puso la persona, no una base de datos. " +
            "Se lee con los demás detalles.",
    )
    val saved = PhraseKey(
        "label.saved",
        note = "Se muestra y se dice cuando la persona guardó o cambió el nombre de un producto.",
    )
    val deleted = PhraseKey(
        "label.deleted",
        note = "Se muestra y se dice cuando la persona borró el nombre que había guardado para un producto.",
    )
    val errorEmpty = PhraseKey(
        "label.error.empty",
        note = "Error del cuadro para nombrar un producto: se tocó Guardar con el campo vacío. Se muestra bajo el campo y se dice.",
    )
    val errorTooLong = PhraseKey(
        "label.error.too_long",
        note = "Error del cuadro para nombrar un producto: el nombre escrito pasa el máximo de 80 caracteres. Se muestra bajo el campo y se dice.",
    )
    val errorSaveFailed = PhraseKey(
        "label.error.save_failed",
        note = "Error del cuadro para nombrar un producto: el teléfono no pudo guardar el nombre. El cuadro sigue abierto para reintentar.",
    )
    val errorDeleteFailed = PhraseKey(
        "label.error.delete_failed",
        note = "Se muestra y se dice cuando el teléfono no pudo borrar el nombre guardado; el nombre sigue guardado.",
    )

    internal val all: List<PhraseKey> = listOf(
        spoken, named, source, saved, deleted, errorEmpty, errorTooLong, errorSaveFailed, errorDeleteFailed,
    )
}

/**
 * What SenseScan says about a product lookup: the app looks a product barcode up in a product
 * database (Open Food Facts and its sister databases, or CIMA for Spanish medicines) to say the
 * product's name. They used to be the announced
 * `sensescan_lookup_*` strings of `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each
 * old name. The settings switch and its summary, the buttons, the confirmation dialog and the
 * hint shown when lookup is off are screen labels and stay native.
 */
object LookupKeys {
    val detailProduct = PhraseKey("lookup.detail.product", note = detailNote("el nombre del producto"))
    val detailBrand = PhraseKey("lookup.detail.brand", note = detailNote("la marca del producto"))
    val detailQuantity = PhraseKey("lookup.detail.quantity", note = detailNote("la cantidad del envase, por ejemplo 500 g"))
    val detailLaboratory = PhraseKey("lookup.detail.laboratory", note = detailNote("el laboratorio que fabrica el medicamento"))
    val prescriptionRequired = PhraseKey(
        "lookup.prescription.required",
        note = "Se dice y se muestra en el resultado de un medicamento español cuando la base CIMA indica que necesita receta.",
    )
    val prescriptionNotRequired = PhraseKey(
        "lookup.prescription.not_required",
        note = "Se dice y se muestra en el resultado de un medicamento español cuando la base CIMA indica que no necesita receta.",
    )
    val sourceFood = PhraseKey(
        "lookup.source.food",
        note = "Última línea de los detalles: la base que respondió fue Open Food Facts (alimentos). Es la atribución que pide su licencia.",
    )
    val sourceNamed = PhraseKey(
        "lookup.source.named",
        note = "Última línea de los detalles: la base que respondió. %1\$s es el nombre de esa base, por ejemplo Open Beauty Facts; no se traduce.",
    )
    val sourceCima = PhraseKey(
        "lookup.source.cima",
        note = "Última línea de los detalles de un medicamento: la fuente es CIMA, la base de la agencia española de medicamentos (AEMPS).",
    )
    val sourceCimaDated = PhraseKey(
        "lookup.source.cima_dated",
        note = "Como la fuente CIMA, con la fecha de la última actualización del prospecto. " +
            "%1\$s es esa fecha en formato largo del idioma, por ejemplo 3 de mayo de 2025.",
    )
    val foundWithoutName = PhraseKey(
        "lookup.found_without_name",
        note = "Se dice y se muestra cuando la base de productos tiene el código pero no el nombre del producto.",
    )
    val notFound = PhraseKey(
        "lookup.not_found",
        note = "Se dice y se muestra cuando ninguna base de productos tiene el código escaneado.",
    )
    val licenseeOnly = PhraseKey(
        "lookup.licensee_only",
        note = "Se dice y se muestra cuando el producto no está registrado, pero se sabe a qué empresa corresponde el prefijo del código. " +
            "%1\$s es el nombre de esa empresa.",
    )
    val noConnection = PhraseKey(
        "lookup.no_connection",
        note = "Se dice y se muestra cuando no se pudo buscar el producto porque el teléfono no tiene internet.",
    )
    val serviceUnavailable = PhraseKey(
        "lookup.service_unavailable",
        note = "Se dice y se muestra cuando la base de productos no respondió; se puede volver a intentar.",
    )
    val medicineNotFound = PhraseKey(
        "lookup.medicine.not_found",
        note = "Se dice y se muestra cuando el código de un medicamento español no está en la base CIMA.",
    )
    val medicineNotSearchable = PhraseKey(
        "lookup.medicine.not_searchable",
        note = "Se dice y se muestra cuando el código es de un medicamento de otro país: solo hay base de medicamentos de España.",
    )
    val productNotSearchable = PhraseKey(
        "lookup.product_not_searchable",
        note = "Se dice y se muestra cuando el código es de un tipo de producto que todavía no tiene base donde buscarlo.",
    )

    val packageWarnings = PhraseKey(
        "lookup.package.warnings",
        note = detailNote("las advertencias de los octógonos negros del envase, separadas por comas; también se dice en voz alta"),
    )
    val warningSodium = PhraseKey(
        "lookup.package.sodium",
        note = warningNote("EXCESO EN SODIO"),
    )
    val warningSugars = PhraseKey(
        "lookup.package.sugars",
        note = warningNote("EXCESO EN AZÚCARES"),
    )
    val warningSaturatedFat = PhraseKey(
        "lookup.package.saturated_fat",
        note = warningNote("EXCESO EN GRASAS SATURADAS"),
    )
    val warningTotalFat = PhraseKey(
        "lookup.package.total_fat",
        note = warningNote("EXCESO EN GRASAS TOTALES"),
    )
    val warningCalories = PhraseKey(
        "lookup.package.calories",
        note = warningNote("EXCESO EN CALORÍAS"),
    )
    val warningSweeteners = PhraseKey(
        "lookup.package.sweeteners",
        note = warningNote("CONTIENE EDULCORANTES"),
    )
    val warningCaffeine = PhraseKey(
        "lookup.package.caffeine",
        note = warningNote("CONTIENE CAFEÍNA"),
    )
    val warningOther = PhraseKey(
        "lookup.package.other",
        note = "Va en la lista de advertencias del envase cuando la base informa una que esta versión de la app no conoce.",
    )
    val labelLawExempt = PhraseKey(
        "lookup.package.law_exempt",
        note = "Se dice y se muestra cuando la ley argentina de octógonos exceptúa al producto. No es un elogio: solo informa.",
    )
    val labelLawNotCovered = PhraseKey(
        "lookup.package.law_not_covered",
        note = "Se dice y se muestra cuando la ley argentina de octógonos no alcanza al producto. No es un elogio: solo informa.",
    )

    val cleared = PhraseKey(
        "lookup.cleared",
        note = "Se dice después de que el usuario confirma borrar, desde Ajustes, los productos y nombres guardados en el teléfono.",
    )

    internal val all: List<PhraseKey> = listOf(
        detailProduct, detailBrand, detailQuantity, detailLaboratory, prescriptionRequired, prescriptionNotRequired,
        sourceFood, sourceNamed, sourceCima, sourceCimaDated, foundWithoutName, notFound, licenseeOnly, noConnection,
        serviceUnavailable, medicineNotFound, medicineNotSearchable, productNotSearchable, cleared,
        packageWarnings, warningSodium, warningSugars, warningSaturatedFat, warningTotalFat, warningCalories,
        warningSweeteners, warningCaffeine, warningOther, labelLawExempt, labelLawNotCovered,
    )

    private fun warningNote(octagon: String) =
        "Una de las advertencias del envase, en una lista separada por comas. En el octógono dice: $octagon."
}

/**
 * What a scan result says, starting with payments: EMV,
 * Pix, UPI, pagoPA, SEPA and Swiss payment requests, crypto links, and amounts with their currency.
 * They were the `sensescan_content_{payment,crypto,amount,pagopa}_*` strings of `:ui-android`;
 * [SenseScanWording.legacyAndroidNames] keeps each old name. Clauses appended to a sentence keep
 * their leading comma or space. W9b added links, Wi-Fi, phone, email, text messages, map locations,
 * contacts, calendar events, the hidden-character warnings, the encoded-data and barcode notes and
 * the templates that join a sentence with its format, note and warnings. W9c added GS1 product data,
 * identity documents and invoices. W9d added two-step verification codes, transport tickets, binary
 * data and the province names of a health card's details.
 */
object ResultKeys {
    val paymentTo = PhraseKey("result.payment.to", note = "Comienzo de la frase de un código QR de pago, por ejemplo de Mercado Pago. %1\$s es el comercio que cobra; pueden seguir la ciudad y el monto.")
    val paymentPix = PhraseKey("result.payment.pix", note = "Como «Pago a», para un código Pix de Brasil. %1\$s es el comercio que cobra; la clave Pix nunca se dice.")
    val paymentUpi = PhraseKey("result.payment.upi", note = "Comienzo de la frase de un código de pago UPI de India. %1\$s es el nombre de quien cobra; puede seguir el monto.")
    val paymentUpiUnnamed = PhraseKey("result.payment.upi_unnamed", note = "Frase de un código de pago UPI de India que no trae el nombre de quien cobra; puede seguir el monto.")
    val pagoPaNotice = PhraseKey("result.payment.pagopa_notice", note = "Frase de un aviso de pago pagoPA de Italia, que no nombra a quien cobra; puede seguir el monto. pagoPA no se traduce.")
    val paymentCity = PhraseKey("result.payment.city", note = clauseNote("a la frase de pago, después del comercio, cuando el código trae la ciudad", "la ciudad"))
    val paymentAmount = PhraseKey("result.payment.amount", note = clauseNote("al final de una frase de pago (QR de pago, Pix, UPI, pagoPA o cripto) cuando trae monto", "el monto con su moneda, por ejemplo 1.500,50 pesos", "un espacio"))
    val paymentRequest = PhraseKey("result.payment.request", note = "Frase de una solicitud de pago SEPA (EPC) o de una factura QR suiza; solo se anuncia, SenseScan nunca paga. %1\$s es quien cobra.")
    val paymentRequestAmount = PhraseKey("result.payment.request_amount", note = clauseNote("a la solicitud de pago cuando trae monto", "el monto con su moneda"))
    val cryptoPayment = PhraseKey("result.crypto.payment", note = cryptoNote("Frase de un enlace de pago con criptomoneda sin destinatario nombrado."))
    val cryptoPaymentTo = PhraseKey("result.crypto.payment_to", note = cryptoNote("Frase de un enlace de pago con criptomoneda.", "%2\$s es el nombre del destinatario que trae el enlace."))
    val cryptoAddressEnding = PhraseKey("result.crypto.address_ending", note = endingNote("la dirección de destino"))
    val cryptoAddressInvalidEnding = PhraseKey("result.crypto.address_invalid_ending", note = endingNote("la dirección de destino, cuando sus dígitos de control no coinciden"))
    val cryptoTokenTransfer = PhraseKey("result.crypto.token_transfer", note = cryptoNote("Frase de un enlace que transfiere un token."))
    val cryptoContractCall = PhraseKey("result.crypto.contract_call", note = cryptoNote("Frase de un enlace que pide autorizar un contrato; aclara que no es un pago."))
    val cryptoContractEnding = PhraseKey("result.crypto.contract_ending", note = endingNote("la dirección del contrato"))
    val cryptoWebsiteRequest = PhraseKey("result.crypto.website_request", note = cryptoNote("Frase de un pago que arma un sitio web.", "%2\$s es ese sitio, por ejemplo shop.example."))
    val cryptoPaymentOtherChain = PhraseKey("result.crypto.payment_other_chain", note = "Frase de un pago en otra red compatible con Ethereum. %1\$s es el número de esa cadena (chain ID).")
    val cryptoAddressName = PhraseKey("result.crypto.address_name", note = clauseNote("a la frase de cripto cuando el destino es un nombre (ENS) y no una dirección", "ese nombre"))
    val cryptoContractFunction = PhraseKey("result.crypto.contract_function", note = cryptoNote("Frase de un enlace que llama a un contrato; aclara que no es un pago."))
    val cryptoContractInvalidEnding = PhraseKey("result.crypto.contract_invalid_ending", note = endingNote("la dirección del contrato, cuando sus dígitos de control no coinciden"))
    val cryptoNetworkChain = PhraseKey("result.crypto.network_chain", note = "Valor del dato de la red en los detalles de un enlace cripto en otra cadena. %1\$s es la red y %2\$s el número de cadena.")
    val amountChileanPesos = PhraseKey("result.amount.chilean_pesos", note = amountNote("pesos chilenos"))
    val amountPesos = PhraseKey("result.amount.pesos", note = amountNote("pesos argentinos"))
    val amountUsDollars = PhraseKey("result.amount.us_dollars", note = amountNote("dólares estadounidenses"))
    val amountBrazilianReais = PhraseKey("result.amount.brazilian_reais", note = amountNote("reales de Brasil"))
    val amountIndianRupees = PhraseKey("result.amount.indian_rupees", note = amountNote("rupias indias"))
    val amountEuros = PhraseKey("result.amount.euros", note = amountNote("euros"))
    val amountSwissFrancs = PhraseKey("result.amount.swiss_francs", note = amountNote("francos suizos"))
    val amountCode = PhraseKey("result.amount.code", note = "Un monto con una moneda que SenseScan no nombra. %1\$s es el monto y %2\$s el código de moneda tal como viene, por ejemplo 060 o BTC.")
    val linkSecure = PhraseKey("result.link.secure", note = "Frase de un enlace web seguro (https). %1\$s es el dominio, por ejemplo mercadopago.com.ar.")
    val linkInsecure = PhraseKey("result.link.insecure", note = "Como «Enlace a», para un enlace web no seguro (http). %1\$s es el dominio.")
    val linkSecureInApp = PhraseKey("result.link.secure_in_app", note = "Como «Enlace a», cuando Android abre el enlace en una app y no en el navegador. %1\$s es el dominio y %2\$s el nombre de la app, por ejemplo WhatsApp.")
    val linkInsecureInApp = PhraseKey("result.link.insecure_in_app", note = "Como «Enlace no seguro a», cuando Android abre el enlace en una app. %1\$s es el dominio y %2\$s el nombre de la app.")
    val opensInApp = PhraseKey("result.opens_in_app", note = clauseNote("a la frase de un GS1 Digital Link o del QR de una factura cuando su dirección se abre en una app y no en el navegador", "el nombre de la app"))
    val wifiSecured = PhraseKey("result.wifi.secured", note = "Frase de un código de red Wi-Fi con contraseña; la contraseña nunca se dice. %1\$s es el nombre de la red.")
    val wifiOpen = PhraseKey("result.wifi.open", note = "Frase de un código de red Wi-Fi abierta, sin contraseña. %1\$s es el nombre de la red.")
    val phone = PhraseKey("result.phone", note = "Frase de un código con un número de teléfono. %1\$s es el número.")
    val email = PhraseKey("result.email", note = "Frase de un código con una dirección de correo; pueden seguir el asunto y el mensaje. %1\$s es la dirección.")
    val sms = PhraseKey("result.sms", note = "Frase de un código que prepara un mensaje de texto (SMS); puede seguir el mensaje. %1\$s es el número.")
    val messageSubject = PhraseKey("result.message.subject", note = clauseNote("a la frase de correo cuando el código trae un asunto", "el asunto"))
    val messageBody = PhraseKey("result.message.body", note = clauseNote("a la frase de correo o de mensaje de texto cuando el código trae el texto del mensaje", "ese texto"))
    val geoPoint = PhraseKey("result.geo_point", note = "Frase de un código con una ubicación en un mapa; las coordenadas no se dicen.")
    val contactNamed = PhraseKey("result.contact.named", note = "Frase de un código con una tarjeta de contacto. %1\$s es el nombre de la persona.")
    val contactNameless = PhraseKey("result.contact.nameless", note = "Frase de un código con una tarjeta de contacto que no trae nombre.")
    val calendarEventNamed = PhraseKey("result.calendar_event.named", note = "Frase de un código con un evento de calendario. %1\$s es el título del evento.")
    val calendarEventNameless = PhraseKey("result.calendar_event.nameless", note = "Frase de un código con un evento de calendario sin título.")
    val unreadablePayment = PhraseKey("result.unreadable_payment", note = "Frase de un código de pago que SenseScan no puede leer; advierte que no se sabe a quién va el dinero.")
    val paymentAmountInvalid = PhraseKey("result.payment.amount_invalid", note = "Advertencia que sigue a «Atención:» cuando un código de pago trae un monto que no se puede leer. Empieza en minúscula y termina en punto.")
    val hiddenInvisible = PhraseKey("result.hidden.invisible", note = "Advertencia que sigue a «Atención:» cuando un texto o un enlace tiene caracteres invisibles. Empieza en minúscula y termina en punto.")
    val hiddenDirection = PhraseKey("result.hidden.direction", note = "Advertencia que sigue a «Atención:» cuando un texto o un enlace tiene caracteres que cambian la dirección de lectura. Empieza en minúscula y termina en punto.")
    val withFormat = PhraseKey("result.with_format", note = "Une la frase del resultado (%1\$s) con el nombre del formato del código (%2\$s), por ejemplo «Enlace a example.com, código QR». Solo cambia si el idioma separa con otro signo.")
    val withNote = PhraseKey("result.with_note", note = "Une el resultado (%1\$s) con una oración que lo explica (%2\$s), que ya termina en punto.")
    val withWarnings = PhraseKey("result.with_warnings", note = "Agrega al resultado (%1\$s) sus advertencias (%2\$s), cada una ya terminada en punto, después de la palabra «Atención».")
    val noteItfPayment = PhraseKey("result.note.itf_payment", note = "Oración que sigue a un código de barras de solo dígitos que parece el código de pago de una factura (ITF o Code 128).")
    val noteTextBarcode = PhraseKey("result.note.text_barcode", note = "Oración que sigue al texto leído de un código de barras de texto (Code 128, Code 39, Code 93, Codabar o ITF): aclara que no es un producto.")
    val encoded = PhraseKey("result.encoded", note = "Se dice en lugar de un texto que parece datos codificados, por ejemplo un QR para iniciar sesión; el texto no se dicta.")
    val noteEncoded = PhraseKey("result.note.encoded", note = "Oración que sigue a «Datos codificados»: explica para qué suele servir ese código.")
    val gs1Product = PhraseKey("result.gs1.product", note = "Comienzo de la frase de un código GS1 de producto (DataMatrix o Digital Link) leído sin conexión; nunca dice «medicamento». Pueden seguir el vencimiento y el lote.")
    val gs1Expires = PhraseKey("result.gs1.expires", note = clauseNote("a la frase de producto GS1 cuando su fecha de vencimiento todavía no pasó", "la fecha"))
    val gs1Expired = PhraseKey("result.gs1.expired", note = clauseNote("a la frase de producto GS1 cuando su fecha de vencimiento ya pasó", "la fecha"))
    val gs1ExpiredWarning = PhraseKey("result.gs1.expired_warning", note = "Advertencia para otra aplicación que usa SenseScan, cuando la fecha de vencimiento del producto ya pasó. %1\$s es la fecha.")
    val gs1BestBefore = PhraseKey("result.gs1.best_before", note = clauseNote("a la frase de producto GS1 cuando trae fecha de consumo preferente", "la fecha"))
    val gs1Batch = PhraseKey("result.gs1.batch", note = clauseNote("a la frase de producto GS1 cuando trae lote", "el lote"))
    val gs1NetWeight = PhraseKey("result.gs1.net_weight", note = clauseNote("al final de la frase de producto GS1 cuando trae peso neto en kilos (DataBar Expanded de alimentos pesados)", "el peso, con todos sus decimales"))
    val gs1Price = PhraseKey("result.gs1.price", note = clauseNote("al final de la frase de producto GS1 cuando trae precio, después del peso", "el precio ya formateado, con la moneda solo si el código la trae"))
    val gs1WithBatchOnly = PhraseKey("result.gs1.with_batch_only", note = "Frase de un producto GS1 con lote y sin ninguna fecha. %1\$s es el lote. En español se arma igual que con fecha: «Producto, lote …».")
    val gs1Unreadable = PhraseKey("result.gs1.unreadable", note = "Frase de un código con forma de GS1 cuyos datos no pasaron la validación; no se dice ninguno de sus datos.")
    val dniType = PhraseKey("result.dni.type", note = typeNote("un DNI argentino", "los nombres"))
    val dni = PhraseKey("result.dni.named", note = "Frase de un DNI argentino leído del código PDF417 del frente. %1\$s son los apellidos y %2\$s los nombres, tal como vienen en el código.")
    val arcaInvoice = PhraseKey("result.invoice.arca", note = invoiceNote("el QR de una factura electrónica argentina (ARCA)", "el CUIT"))
    val spainInvoice = PhraseKey("result.invoice.spain", note = invoiceNote("el QR de verificación de una factura española (VERI*FACTU)", "el NIF"))
    val chileReceipt = PhraseKey("result.chile.receipt", note = invoiceNote("el timbre electrónico del SII (PDF417) de una boleta chilena", "el RUT"))
    val chileInvoice = PhraseKey("result.chile.invoice", note = invoiceNote("el timbre electrónico del SII (PDF417) de una factura chilena", "el RUT"))
    val chileDocument = PhraseKey("result.chile.document", note = invoiceNote("el timbre electrónico del SII (PDF417) de otro documento tributario chileno", "el RUT"))
    val driverLicenseType = PhraseKey("result.driver_license.type", note = typeNote("una licencia de conducir de EE. UU. o Canadá", "el nombre"))
    val driverLicense = PhraseKey("result.driver_license.named", note = personNote("una licencia de conducir de EE. UU. o Canadá"))
    val healthCardType = PhraseKey("result.health_card.type", note = typeNote("una tarjeta de salud de Canadá", "la provincia ni el nombre"))
    val healthCardOntario = PhraseKey("result.health_card.ontario", note = personNote("una tarjeta de salud de Ontario, Canadá"))
    val healthCardQuebec = PhraseKey("result.health_card.quebec", note = personNote("una tarjeta de salud de Quebec, Canadá"))
    val italianTaxCode = PhraseKey("result.italian_tax_code", note = "Frase de un código fiscal italiano (codice fiscale); el código es un dato personal y solo está en los detalles.")
    val twoFactorIssuerAccount = PhraseKey("result.two_factor.issuer_account", note = twoFactorNote("%1\$s es el servicio, por ejemplo GitHub, y %2\$s la cuenta, tal como vienen en el código."))
    val twoFactorIssuer = PhraseKey("result.two_factor.issuer", note = twoFactorNote("Trae solo el servicio: %1\$s es el servicio, por ejemplo GitHub."))
    val twoFactorAccount = PhraseKey("result.two_factor.account", note = twoFactorNote("Trae solo la cuenta: %1\$s es la cuenta, tal como viene en el código."))
    val twoFactorPlain = PhraseKey("result.two_factor.plain", note = twoFactorNote("No trae ni el servicio ni la cuenta. También la usa la ayuda."))
    val twoFactorExport = PhraseKey("result.two_factor.export", note = "Frase de un QR de exportación de Google Authenticator, que lleva varias cuentas y sus claves secretas; no se dice ninguna.")
    val socialChat = PhraseKey("result.social.chat", note = "Frase de un enlace de WhatsApp o Telegram que abre un chat. %1\$s es la app (WhatsApp, Telegram) y %2\$s el número (+ y dígitos) o el usuario (@usuario).")
    val socialChatNameless = PhraseKey("result.social.chat_nameless", note = "Como la anterior, cuando el enlace no dice con quién. %1\$s es la app.")
    val socialGroupInvite = PhraseKey("result.social.group_invite", note = "Frase de un enlace de invitación a un grupo de WhatsApp o Telegram. %1\$s es la app.")
    val socialProfile = PhraseKey("result.social.profile", note = "Frase de un enlace al perfil de una red social. %1\$s es la red (Instagram, TikTok, X) y %2\$s el usuario, por ejemplo @panaderia.lola.")
    val socialProfileNameless = PhraseKey("result.social.profile_nameless", note = "Como la anterior, cuando el enlace no trae un nombre legible, por ejemplo LinkedIn. %1\$s es la red.")
    val socialPage = PhraseKey("result.social.page", note = "Frase de un enlace a la página de una red social. %1\$s es la red (Facebook) y %2\$s el nombre de la página.")
    val socialPageNameless = PhraseKey("result.social.page_nameless", note = "Como la anterior, sin nombre, por ejemplo una página de empresa en LinkedIn. %1\$s es la red.")
    val socialChannel = PhraseKey("result.social.channel", note = "Frase de un enlace a un canal de YouTube. %1\$s es la red y %2\$s el usuario del canal, por ejemplo @panaderialola.")
    val socialChannelNameless = PhraseKey("result.social.channel_nameless", note = "Como la anterior, sin nombre. %1\$s es la red.")
    val socialVideo = PhraseKey("result.social.video", note = "Frase de un enlace a un video de YouTube o TikTok. %1\$s es la red.")
    val socialVideoBy = PhraseKey("result.social.video_by", note = "Como la anterior, cuando el enlace dice de quién es. %1\$s es la red y %2\$s el usuario.")
    val passkeySignIn = PhraseKey("result.passkey_sign_in", note = "Frase del QR que muestra una computadora para iniciar sesión con una clave de paso desde el teléfono; sus números no se dicen. Son tres oraciones: qué es, para qué sirve y que vence.")
    val transportTicket = PhraseKey("result.transport_ticket.data", note = "Frase de un boleto o pasaje de transporte cuyo código guarda datos binarios; esos datos no se dicen.")
    val transportTicketType = PhraseKey("result.transport_ticket.type", note = "Solo el tipo de código, boleto o pasaje de transporte, sin sus datos; lo usa la ayuda.")
    val binaryData = PhraseKey("result.binary_data", note = "Frase de un código que guarda datos binarios, no texto; los datos no se dicen porque no tienen sentido como texto y pueden llevar un nombre.")
    val provinceOntario = PhraseKey("result.province.ontario", note = provinceNote("Ontario"))
    val provinceQuebec = PhraseKey("result.province.quebec", note = provinceNote("Quebec"))

    internal val all: List<PhraseKey> = listOf(
        paymentTo, paymentPix, paymentUpi, paymentUpiUnnamed, pagoPaNotice, paymentCity, paymentAmount,
        paymentRequest, paymentRequestAmount, cryptoPayment, cryptoPaymentTo, cryptoAddressEnding,
        cryptoAddressInvalidEnding, cryptoTokenTransfer, cryptoContractCall, cryptoContractEnding,
        cryptoWebsiteRequest, cryptoPaymentOtherChain, cryptoAddressName, cryptoContractFunction,
        cryptoContractInvalidEnding, cryptoNetworkChain, amountChileanPesos, amountPesos, amountUsDollars,
        amountBrazilianReais, amountIndianRupees, amountEuros, amountSwissFrancs, amountCode,
        linkSecure, linkInsecure, linkSecureInApp, linkInsecureInApp, opensInApp, wifiSecured, wifiOpen, phone,
        email, sms, messageSubject, messageBody, geoPoint, contactNamed, contactNameless, calendarEventNamed,
        calendarEventNameless, unreadablePayment, paymentAmountInvalid, hiddenInvisible, hiddenDirection, withFormat, withNote,
        withWarnings, noteItfPayment, noteTextBarcode, encoded, noteEncoded,
        gs1Product, gs1Expires, gs1Expired, gs1ExpiredWarning, gs1BestBefore, gs1Batch, gs1NetWeight, gs1Price, gs1WithBatchOnly, gs1Unreadable, dniType, dni,
        arcaInvoice, spainInvoice, chileReceipt, chileInvoice, chileDocument, driverLicenseType, driverLicense,
        healthCardType, healthCardOntario, healthCardQuebec, italianTaxCode,
        twoFactorIssuerAccount, twoFactorIssuer, twoFactorAccount, twoFactorPlain, twoFactorExport, passkeySignIn,
        socialChat, socialChatNameless, socialGroupInvite, socialProfile, socialProfileNameless, socialPage, socialPageNameless, socialChannel, socialChannelNameless, socialVideo, socialVideoBy,
        transportTicket, transportTicketType, binaryData, provinceOntario, provinceQuebec,
    )
}

private fun clauseNote(where: String, value: String, starts: String = "coma y espacio"): String =
    "Se agrega $where. %1\$s es $value. Empieza con $starts, que se conserva."

private fun cryptoNote(what: String, more: String = ""): String =
    "$what %1\$s es la red, por ejemplo Bitcoin o Ethereum; no se traduce. $more".trim()

private fun endingNote(address: String): String =
    "Se agrega a la frase de cripto: solo se dicen los últimos 4 caracteres de $address, como con una tarjeta. " +
        "%1\$s son esos 4 caracteres. Empieza con coma y espacio, que se conserva."

private fun amountNote(currency: String): String =
    "Un monto en $currency, dentro de la frase o de los detalles de un pago o una factura. %1\$s es el monto con los separadores del idioma."

private fun invoiceNote(what: String, issuer: String): String =
    "Frase de $what. %1\$s es la fecha, %2\$s el total con su moneda y %3\$s $issuer del emisor; el receptor nunca se dice."

private fun typeNote(what: String, without: String): String =
    "Solo el tipo de documento de $what, sin $without; lo usa la ayuda."

private fun personNote(what: String): String =
    "Frase de $what. %1\$s es el nombre tal como viene en el código; los números y las fechas solo están en los detalles."

private fun twoFactorNote(arguments: String): String =
    "Frase de un código QR que configura una app de autenticación (verificación en dos pasos). " +
        "La clave secreta nunca se dice. $arguments"

private fun provinceNote(name: String): String =
    "Nombre de la provincia canadiense $name, valor del dato «Provincia» en los detalles de una tarjeta de salud."

private fun detailNote(value: String): String =
    "Nombre de un dato en los detalles del resultado de una búsqueda de producto, antes de los dos puntos y del valor, " +
        "que es $value. Se lee con los demás detalles."

/**
 * The field names of a scan result's details, one "Name: value" line per field, each read by the
 * screen reader as its own stop. They used to be the
 * `sensescan_content_detail_*` strings of `:ui-android`; [SenseScanWording.legacyAndroidNames]
 * keeps each old name. W10a moved the names from account to the DNI, W10a2 those up to the
 * longitude and W10b the rest, with the Wi-Fi security values. W12 moved the shared `%1$s: %2$s` line template into [OutcomeKeys.detailLine].
 */
object DetailKeys {
    val account = PhraseKey("detail.account", note = fieldNote("la cuenta de un código de verificación en dos pasos, por ejemplo un correo"))
    val address = PhraseKey("detail.address", note = fieldNote("una dirección postal o web, en contactos, enlaces, facturas y licencias de conducir"))
    val amount = PhraseKey("detail.amount", note = fieldNote("un monto con su moneda, en pagos y facturas"))
    val batch = PhraseKey("detail.batch", note = fieldNote("el lote de un producto con código GS1"))
    val beneficiary = PhraseKey("detail.beneficiary", note = fieldNote("quien recibe un pago SEPA o suizo"))
    val bestBefore = PhraseKey("detail.best_before", note = fieldNote("la fecha de consumo preferente de un producto con código GS1"))
    val birthday = PhraseKey("detail.birthday", note = fieldNote("el cumpleaños de un contacto"))
    val city = PhraseKey("detail.city", note = fieldNote("la ciudad del comercio de un código QR de pago"))
    val content = PhraseKey("detail.content", note = fieldNote("el contenido del código tal como se leyó, cuando no hay otro dato"))
    val creditorTaxCode = PhraseKey("detail.creditor_tax_code", note = fieldNote("el código fiscal del ente que cobra un aviso pagoPA de Italia"))
    val cryptoNetwork = PhraseKey("detail.crypto.network", note = fieldNote("la red de un pago con cripto, por ejemplo Bitcoin"))
    val cryptoAddress = PhraseKey("detail.crypto.address", note = fieldNote("la dirección de la billetera que recibe un pago con cripto"))
    val cryptoAddressInvalid = PhraseKey(
        "detail.crypto.address_invalid",
        note = "Valor del dato «Dirección» de un pago con cripto cuando la dirección no es válida. %1\$s es la dirección; no se traduce.",
    )
    val cryptoName = PhraseKey("detail.crypto.name", note = fieldNote("el nombre de quien cobra un pago con cripto"))
    val cryptoWebsite = PhraseKey("detail.crypto.website", note = fieldNote("el sitio web que pide un pago con cripto"))
    val date = PhraseKey("detail.date", note = fieldNote("la fecha de una factura"))
    val description = PhraseKey("detail.description", note = fieldNote("la descripción de un evento de calendario"))
    val dniProcedureNumber = PhraseKey("detail.dni.procedure_number", note = fieldNote("el número de trámite de un DNI argentino"))
    val dniSurnames = PhraseKey("detail.dni.surnames", note = fieldNote("los apellidos de un DNI argentino"))
    val dniGivenNames = PhraseKey("detail.dni.given_names", note = fieldNote("los nombres de un DNI argentino"))
    val dniSex = PhraseKey("detail.dni.sex", note = fieldNote("el sexo, en un DNI, una licencia de conducir, una tarjeta de salud o un código fiscal italiano"))
    val dniDocumentNumber = PhraseKey("detail.dni.document_number", note = fieldNote("el número de documento de un DNI argentino"))
    val dniCopy = PhraseKey("detail.dni.copy", note = fieldNote("el ejemplar de un DNI argentino, una letra como A o B"))
    val dniBirthDate = PhraseKey("detail.dni.birth_date", note = fieldNote("la fecha de nacimiento, en un DNI, una licencia, una tarjeta de salud o un código fiscal italiano"))
    val dniIssueDate = PhraseKey("detail.dni.issue_date", note = fieldNote("la fecha de emisión de un DNI, una licencia de conducir o una tarjeta de salud"))
    val documentType = PhraseKey("detail.document_type", note = fieldNote("el tipo de documento tributario de un timbre chileno, por ejemplo factura o boleta"))
    val domain = PhraseKey("detail.domain", note = fieldNote("el dominio de un enlace, por ejemplo ejemplo.com"))
    val email = PhraseKey("detail.email", note = fieldNote("una dirección de correo electrónico, en contactos y correos"))
    val ends = PhraseKey("detail.ends", note = fieldNote("la fecha y hora en que termina un evento de calendario"))
    val eventTitle = PhraseKey("detail.event_title", note = fieldNote("el título de un evento de calendario"))
    val expires = PhraseKey("detail.expires", note = fieldNote("la fecha de vencimiento de un producto con código GS1"))
    val expiredDate = PhraseKey(
        "detail.expired_date",
        note = "Valor del dato «Vence» de un producto con código GS1 cuando ya venció. %1\$s es la fecha; " +
            "«vencido» se lee justo después.",
    )
    val folio = PhraseKey("detail.folio", note = fieldNote("el folio, o número, de un documento tributario chileno"))
    val format = PhraseKey("detail.format", note = fieldNote("el nombre del formato del código, por ejemplo QR; es la primera línea de todo resultado"))
    val healthNumber = PhraseKey("detail.health_number", note = fieldNote("el número de salud de una tarjeta de salud de Canadá"))
    val healthCardNumber = PhraseKey("detail.health_card_number", note = fieldNote("el número de la tarjeta, en una tarjeta de salud de Canadá"))
    val iban = PhraseKey("detail.iban", note = fieldNote("la cuenta bancaria IBAN de un pago SEPA o suizo"))
    val invoiceNumber = PhraseKey("detail.invoice_number", note = fieldNote("el número de una factura de España"))
    val issuerCuit = PhraseKey("detail.issuer.cuit", note = fieldNote("el CUIT de quien emite una factura de ARCA, en Argentina"))
    val issuerNif = PhraseKey("detail.issuer.nif", note = fieldNote("el NIF de quien emite una factura de España"))
    val issuerRut = PhraseKey("detail.issuer.rut", note = fieldNote("el RUT de quien emite un documento tributario chileno"))
    val italianTaxCode = PhraseKey("detail.italian_tax_code", note = fieldNote("el código fiscal italiano, de letras y números"))
    val item = PhraseKey("detail.item", note = fieldNote("el primer ítem comprado de un documento tributario chileno"))
    val jobTitle = PhraseKey("detail.job_title", note = fieldNote("el cargo de un contacto en su empresa"))
    val latitude = PhraseKey("detail.latitude", note = fieldNote("la latitud de un punto geográfico, un número"))
    val licenseLastName = PhraseKey("detail.license.last_name", note = fieldNote("el apellido en una licencia de conducir"))
    val licenseFirstName = PhraseKey("detail.license.first_name", note = fieldNote("el primer nombre en una licencia de conducir"))
    val licenseMiddleName = PhraseKey("detail.license.middle_name", note = fieldNote("el segundo nombre en una licencia de conducir"))
    val licenseNumber = PhraseKey("detail.license.number", note = fieldNote("el número de una licencia de conducir"))
    val licenseExpiryDate = PhraseKey("detail.license.expiry_date", note = fieldNote("la fecha de vencimiento de una licencia de conducir o una tarjeta de salud"))
    val licenseIssuer = PhraseKey("detail.license.issuer", note = fieldNote("el estado o la provincia que emite una licencia de conducir"))
    val licenseCountry = PhraseKey("detail.license.country", note = fieldNote("el país que emite una licencia de conducir"))
    val location = PhraseKey("detail.location", note = fieldNote("el lugar de un evento de calendario"))
    val longitude = PhraseKey("detail.longitude", note = fieldNote("la longitud de un punto geográfico, un número"))
    val merchant = PhraseKey("detail.merchant", note = fieldNote("el comercio que cobra un pago con código QR"))
    val message = PhraseKey("detail.message", note = fieldNote("un mensaje, en SMS, correos, pagos con cripto o UPI y facturas suizas"))
    val name = PhraseKey("detail.name", note = fieldNote("el nombre de un contacto o de quien tiene una tarjeta de salud"))
    val nationalMedicineCode = PhraseKey("detail.national_medicine_code", note = fieldNote("el código nacional de un medicamento con código GS1"))
    val netWeight = PhraseKey("detail.net_weight", note = fieldNote("el peso neto de un alimento pesado con GS1 DataBar Expanded"))
    val price = PhraseKey("detail.price", note = fieldNote("el precio de un alimento pesado con GS1 DataBar Expanded"))
    val kilograms = PhraseKey("detail.kilograms", note = "Un peso en kilogramos en los detalles. %1\$s es el número, con todos sus decimales. La frase usa su propia unidad en «, peso neto … kg».")
    val network = PhraseKey("detail.network", note = fieldNote("el nombre de una red Wi-Fi"))
    val note = PhraseKey("detail.note", note = fieldNote("una nota guardada en un contacto"))
    val number = PhraseKey("detail.number", note = fieldNote("el número de comprobante de una factura de ARCA, en Argentina"))
    val opensIn = PhraseKey("detail.opens_in", note = fieldNote("el nombre de la app que abre el enlace o el código"))
    val organization = PhraseKey("detail.organization", note = fieldNote("la empresa de un contacto"))
    val pagopaNoticeCode = PhraseKey("detail.pagopa_notice_code", note = fieldNote("el código de aviso de un pago pagoPA de Italia"))
    val phone = PhraseKey("detail.phone", note = fieldNote("un número de teléfono, en contactos, llamadas y SMS"))
    val pointOfSale = PhraseKey("detail.point_of_sale", note = fieldNote("el punto de venta de una factura de ARCA, en Argentina"))
    val productCode = PhraseKey("detail.product_code", note = fieldNote("el código GTIN de un producto con código GS1"))
    val province = PhraseKey("detail.province", note = fieldNote("la provincia que emite una tarjeta de salud de Canadá"))
    val reference = PhraseKey("detail.reference", note = fieldNote("la referencia de un pago SEPA o suizo"))
    val security = PhraseKey("detail.security", note = fieldNote("el tipo de seguridad de una red Wi-Fi, por ejemplo WPA"))
    val serial = PhraseKey("detail.serial", note = fieldNote("el número de serie de un producto con código GS1"))
    val service = PhraseKey("detail.service", note = fieldNote("el servicio de un código de verificación en dos pasos, por ejemplo Google"))
    val starts = PhraseKey("detail.starts", note = fieldNote("la fecha y hora en que empieza un evento de calendario"))
    val subject = PhraseKey("detail.subject", note = fieldNote("el asunto de un correo"))
    val voucherType = PhraseKey("detail.voucher_type", note = fieldNote("el tipo de comprobante de una factura de ARCA, por ejemplo Factura A"))
    val warning = PhraseKey("detail.warning", note = fieldNote("una advertencia sobre un enlace, por ejemplo que no es seguro"))
    val web = PhraseKey("detail.web", note = fieldNote("el sitio web de un contacto"))
    val wifiSecurityOpen = PhraseKey("detail.wifi_security.open", note = wifiSecurityNote("una red sin contraseña"))
    val wifiSecurityWpa = PhraseKey("detail.wifi_security.wpa", note = wifiSecurityNote("una red protegida con WPA; es una sigla"))
    val wifiSecurityWep = PhraseKey("detail.wifi_security.wep", note = wifiSecurityNote("una red protegida con WEP; es una sigla"))
    val wifiSecurityUnknown = PhraseKey("detail.wifi_security.unknown", note = wifiSecurityNote("una red cuya seguridad no se reconoce"))

    internal val all: List<PhraseKey> = listOf(
        account, address, amount, batch, beneficiary, bestBefore, birthday, city, content, creditorTaxCode,
        cryptoNetwork, cryptoAddress, cryptoAddressInvalid, cryptoName, cryptoWebsite, date, description,
        dniProcedureNumber, dniSurnames, dniGivenNames, dniSex, dniDocumentNumber, dniCopy, dniBirthDate, dniIssueDate,
        documentType, domain, email, ends, eventTitle, expires, expiredDate, folio, format, healthNumber, healthCardNumber,
        iban, invoiceNumber, issuerCuit, issuerNif, issuerRut, italianTaxCode, item, jobTitle, latitude,
        licenseLastName, licenseFirstName, licenseMiddleName, licenseNumber, licenseExpiryDate, licenseIssuer, licenseCountry,
        location, longitude, merchant, message, name, nationalMedicineCode, netWeight, price, kilograms, network, note, number, opensIn, organization,
        pagopaNoticeCode, phone, pointOfSale, productCode, province, reference, security, serial, service, starts, subject,
        voucherType, warning, web, wifiSecurityOpen, wifiSecurityWpa, wifiSecurityWep, wifiSecurityUnknown,
    )
}

private fun fieldNote(value: String): String =
    "Nombre de un dato en los detalles del resultado, antes de los dos puntos y del valor, que es $value. " +
        "Se lee con los demás detalles."

private fun wifiSecurityNote(network: String): String =
    "Valor del dato «Seguridad» de una red Wi-Fi, después de los dos puntos, para $network. Se lee con los demás detalles."

/**
 * The hints and notices of the live camera screen and the guidance settings: said by the app
 * voice or the screen reader, and most of them also shown as text. They used to be `:ui-android` strings; [SenseScanWording.legacyAndroidNames]
 * keeps each old name. The camera error notices are also the message a host app receives.
 */
object NoticeKeys {
    val firstTime = PhraseKey(
        "hint.first_time",
        note = "Consejo que se dice una sola vez, la primera vez que se abre la pantalla de escaneo con la cámara.",
    )
    val noCodeYet = PhraseKey(
        "hint.no_code_yet",
        note = "Consejo que se dice y se muestra cuando pasa un rato sin que la cámara encuentre ningún código.",
    )
    val zoomIn = PhraseKey("hint.zoom.in", note = zoomNote("acerca la imagen; pide no mover el teléfono"))
    val zoomOut = PhraseKey("hint.zoom.out", note = zoomNote("aleja la imagen"))
    val zoomNormal = PhraseKey("hint.zoom.normal", note = zoomNote("vuelve a la vista sin acercar"))
    val torchBattery = PhraseKey(
        "notice.torch_battery",
        note = "Línea que se muestra y se anuncia junto al interruptor de la linterna cuando la batería está baja; " +
            "%1\$d es el porcentaje de batería, un número entero, seguido del signo de porcentaje.",
    )
    val cameraPermissionRationale = PhraseKey(
        "notice.camera_permission.rationale",
        note = "Explicación que se muestra y se anuncia antes de que el sistema pida el permiso de la cámara.",
    )
    val cameraPermissionDenied = PhraseKey(
        "notice.camera_permission.denied",
        note = "Aviso que se muestra y se anuncia cuando se negó el permiso de la cámara; también es el mensaje de error que recibe la app que pidió el escaneo.",
    )
    val volumeLow = PhraseKey("notice.volume.low", note = volumeNote("bajo"))
    val volumeZero = PhraseKey("notice.volume.zero", note = volumeNote("en cero; pide subirlo"))
    val channelRefusal = PhraseKey(
        "notice.channel_refusal",
        note = "Aviso que se dice cuando se intenta apagar el último canal de guía (tonos, vibración o voz); el interruptor vuelve a encenderse.",
    )
    val noCamera = PhraseKey(
        "notice.error.no_camera",
        note = "Aviso de la pantalla de la cámara cuando el dispositivo no tiene cámara trasera; también es el mensaje de error que recibe la app que pidió el escaneo.",
    )

    internal val all: List<PhraseKey> = listOf(
        firstTime, noCodeYet, zoomIn, zoomOut, zoomNormal, torchBattery, cameraPermissionRationale, cameraPermissionDenied,
        volumeLow, volumeZero, channelRefusal, noCamera,
    )
}

private fun zoomNote(what: String): String =
    "Aviso que se dice y se muestra cuando la cámara cambia el zoom sola: $what. Frase corta, sin punto final."

private fun volumeNote(level: String): String =
    "Línea que se muestra y se anuncia en la pantalla de escaneo cuando el volumen del teléfono está $level."

/**
 * The sentence that frames a scan outcome, its markers and detail template, and the feedback
 * after an action the person tapped. They used to be
 * `:ui-android` strings; [SenseScanWording.legacyAndroidNames] keeps each old name.
 */
object OutcomeKeys {
    val decodedValue = PhraseKey("result.decoded_value", note = outcomeNote("la cámara en vivo"))
    val imageScan = PhraseKey("result.image_scan", note = outcomeNote("una imagen o un documento compartido"))
    val multipleFound = PluralKey(
        "result.multiple_found",
        note = "Se dice y se muestra cuando se leyeron varios códigos y la persona debe elegir uno con los botones que siguen. " +
            "%1\$d es cuántos códigos; la forma «one» (un solo código) no lo dice.",
    )
    val hiddenMarkerInvisible = PhraseKey("result.hidden.marker.invisible", note = markerNote("un carácter invisible, por ejemplo un espacio de ancho cero"))
    val hiddenMarkerDirection = PhraseKey("result.hidden.marker.direction", note = markerNote("un carácter que cambia la dirección del texto"))
    val paymentNotice = PhraseKey(
        "notice.payment",
        note = "Se dice después del resultado de un código de pago o una solicitud de pago, y se copia con él; SenseScan nunca paga.",
    )
    val wifiChooseNetwork = PhraseKey(
        "notice.wifi.choose_network",
        note = actionNote("«Conectarse» a una red Wi-Fi cuando la app no puede agregarla sola y abre los ajustes de Wi-Fi. %1\$s es el nombre de la red"),
    )
    val wifiAlreadySaved = PhraseKey("notice.wifi.already_saved", note = actionNote("«Conectarse» a una red Wi-Fi que el teléfono ya tenía guardada"))
    val wifiAddFailed = PhraseKey("notice.wifi.add_failed", note = actionNote("«Conectarse» a una red Wi-Fi cuando el sistema no pudo agregarla"))
    val noApp = PhraseKey("notice.action.no_app", note = actionNote("cualquier acción cuando ninguna app instalada puede hacerla"))
    val copiedToClipboard = PhraseKey("notice.copied_to_clipboard", note = actionNote("«Copiar», o al copiar una contraseña o una clave"))
    val detailLine = PhraseKey(
        "detail.line",
        note = "Forma de cada línea de los detalles del resultado. %1\$s es el nombre del dato y %2\$s su valor; " +
            "cambia solo si el idioma separa el nombre y el valor de otra forma.",
    )

    internal val all: List<PhraseKey> = listOf(
        decodedValue, imageScan, hiddenMarkerInvisible, hiddenMarkerDirection, paymentNotice, wifiChooseNetwork,
        wifiAlreadySaved, wifiAddFailed, noApp, copiedToClipboard, detailLine,
    )

    internal val plurals: List<PluralKey> = listOf(multipleFound)
}

private fun outcomeNote(source: String): String =
    "Frase de un código leído desde $source. %1\$s es la descripción del contenido, por ejemplo «Enlace a example.com, código QR»."

private fun markerNote(what: String): String =
    "Marca que reemplaza, dentro del texto leído, a $what, para que se escuche. Los corchetes se conservan."

private fun actionNote(what: String): String =
    "Se dice y se muestra un momento después de tocar $what."

/**
 * One sentence per reason a scanned link looks risky. They used to be the `sensescan_open_link_warning_*` strings of
 * `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each old name.
 */
object LinkWarningKeys {
    val notHttps = PhraseKey("notice.link_warning.not_https", note = linkWarningNote("el enlace no usa https"))
    val ipAddress = PhraseKey("notice.link_warning.ip_address", note = linkWarningNote("el enlace usa una dirección IP en lugar de un nombre de sitio"))
    val punycode = PhraseKey("notice.link_warning.punycode", note = linkWarningNote("el nombre del sitio usa caracteres de otro alfabeto que pueden imitar a otro sitio"))
    val userInfo = PhraseKey(
        "notice.link_warning.user_info",
        note = linkWarningNote("el enlace pone otra dirección antes de una arroba para esconder el sitio real; la arroba entre comillas se conserva"),
    )
    val unusualPort = PhraseKey("notice.link_warning.unusual_port", note = linkWarningNote("el enlace usa un puerto de red poco común"))
    val embeddedDomain = PhraseKey(
        "notice.link_warning.embedded_domain",
        note = linkWarningNote("el nombre del sitio incluye otro dominio delante del real. %1\$s es ese otro dominio, por ejemplo «paypal.com»"),
    )
    val lookalikeBrand = PhraseKey(
        "notice.link_warning.lookalike_brand",
        note = linkWarningNote("el nombre del sitio se parece al de una marca conocida. %1\$s es el nombre de la marca, por ejemplo «PayPal»"),
    )

    internal val all: List<PhraseKey> = listOf(notHttps, ipAddress, punycode, userInfo, unusualPort, embeddedDomain, lookalikeBrand)
}

private fun linkWarningNote(reason: String): String =
    "Advertencia de un enlace que parece riesgoso, porque $reason. Se dice en la frase del resultado, " +
        "aparece en los detalles y en el diálogo para abrir el enlace."

/**
 * What the screen that reads a code from an image or a shared file says while it reads and
 * when no code comes out. They used to be the
 * `sensescan_image_scan_*` strings of `:ui-android`; [SenseScanWording.legacyAndroidNames]
 * keeps each old name. [noCode] and [openFailed] are also the messages a host app receives.
 */
object ImageOutcomeKeys {
    val cancelled = PhraseKey("image.cancelled", note = imageNote("la persona cancela la lectura de un documento en curso"))
    val reading = PhraseKey("image.reading", note = imageNote("empieza a leer una imagen; se reemplaza por el resultado"))
    val noCode = PhraseKey("image.no_code", note = imageNote("la imagen se abrió pero no tiene ningún código legible"))
    val openFailed = PhraseKey("image.open_failed", note = imageNote("la imagen no se pudo abrir, por ejemplo porque el archivo está dañado"))
    val noClipboardImage = PhraseKey("image.no_clipboard_image", note = imageNote("la persona pide pegar del portapapeles y no hay ninguna imagen copiada"))
    val sharedCount = PluralKey(
        "image.shared_count",
        note = imageNote("otra app compartió varias imágenes a la vez; solo se lee la primera. Va antes del resultado. %1\$d es cuántas imágenes; la forma «one» no lo dice"),
    )
    val sharedJoin = PhraseKey(
        "image.shared_join",
        note = "Une la frase de cuántas imágenes se compartieron (%1\$s) con el resultado (%2\$s). Cambia solo si el idioma separa frases de otra forma.",
    )

    internal val all: List<PhraseKey> = listOf(cancelled, reading, noCode, openFailed, noClipboardImage, sharedJoin)

    internal val plurals: List<PluralKey> = listOf(sharedCount)
}

private fun imageNote(case: String): String =
    "Se dice y se muestra en la pantalla de leer un código de una imagen cuando $case."

/**
 * The status lines of the dialog that downloads and opens a PDF link. They used to be the `sensescan_pdf_*` strings of `:ui-android`;
 * [SenseScanWording.legacyAndroidNames] keeps each old name. The dialog's title and buttons stay native.
 */
object PdfStatusKeys {
    val checking = PhraseKey("pdf.status.checking", note = pdfNote("mientras se revisa adónde lleva el enlace"))
    val downloading = PhraseKey("pdf.status.downloading", note = pdfNote("cuando el enlace lleva a un PDF y empieza la descarga"))
    val opening = PhraseKey("pdf.status.opening", note = pdfNote("cuando el PDF terminó de descargarse, justo antes de abrir la app lectora"))
    val tooLarge = PhraseKey("pdf.error.too_large", note = pdfNote("cuando el PDF pasa el tamaño máximo. %1\$d es ese máximo en megabytes"))
    val downloadFailed = PhraseKey("pdf.error.download", note = pdfNote("cuando la descarga del PDF falla"))
    val noReader = PhraseKey("pdf.no_reader", note = pdfNote("cuando el teléfono no tiene ninguna app que abra PDF"))
    val saveFailed = PhraseKey("pdf.save_failed", note = pdfNote("cuando no se pudo guardar el PDF en la carpeta Descargas"))
    val saved = PhraseKey("pdf.saved", note = pdfNote("después de guardar el PDF en la carpeta Descargas"))

    internal val all: List<PhraseKey> = listOf(checking, downloading, opening, tooLarge, downloadFailed, noReader, saveFailed, saved)
}

private fun pdfNote(case: String): String =
    "Mensaje del diálogo que abre un enlace a un documento PDF; se dice y se muestra $case."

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
}

private fun packageNote(case: String): String =
    "Pantalla que lee con la cámara el texto impreso en un producto, por ejemplo su nombre o la fecha de vencimiento; " +
        "se dice y se muestra $case."

private fun turnNote(how: String, turn: String): String =
    packageNote("después de la cantidad de líneas cuando el texto se leyó $how, para que la persona sepa que tiene que $turn")

private fun expiryNote(form: String): String =
    "Fecha de vencimiento leída del texto impreso en el producto; no se guarda. Se dice y se muestra arriba de la " +
        "lista de líneas. %1\$s es la fecha ya escrita en el idioma, $form."

/** The wording SenseScan announces, in every language it speaks. */
object SenseScanWording {

    val catalog: WordingCatalog = WordingCatalog(
        phraseKeys = GuideKeys.all + FormatKeys.all + ArcaKeys.all + DocumentKeys.all + LabelKeys.all + LookupKeys.all +
            ResultKeys.all + DetailKeys.all + NoticeKeys.all + OutcomeKeys.all + LinkWarningKeys.all +
            ImageOutcomeKeys.all + PdfStatusKeys.all + PackageTextKeys.all,
        pluralKeys = DocumentKeys.plurals + OutcomeKeys.plurals + ImageOutcomeKeys.plurals + PackageTextKeys.plurals,
        tables = listOf(englishWording, spanishWording),
    )

    /**
     * The Android string name each key had before it moved here, by key id. The spreadsheet
     * tool reads it to carry over translations keyed to the old names («Nombre en Android»).
     */
    val legacyAndroidNames: Map<String, String> = mapOf(
        GuideKeys.codeFound to "sensescan_speech_code_sighted",
        GuideKeys.holdStill to "sensescan_speech_code_aligned",
        GuideKeys.scanned to "sensescan_speech_code_decoded",
        GuideKeys.codeLost to "sensescan_speech_code_lost",
        GuideKeys.codeUnreadable to "sensescan_speech_code_unreadable",
        GuideKeys.tooClose to "sensescan_speech_code_too_close",
        GuideKeys.voiceSample to "sensescan_speech_voice_sample",
        GuideKeys.directionLeft to "sensescan_speech_direction_left",
        GuideKeys.directionRight to "sensescan_speech_direction_right",
        GuideKeys.directionUp to "sensescan_speech_direction_up",
        GuideKeys.directionDown to "sensescan_speech_direction_down",
        GuideKeys.directionCloser to "sensescan_speech_direction_closer",
        GuideKeys.movePhoneLeft to "sensescan_speech_direction_phone_left",
        GuideKeys.movePhoneRight to "sensescan_speech_direction_phone_right",
        GuideKeys.movePhoneUp to "sensescan_speech_direction_phone_up",
        GuideKeys.movePhoneDown to "sensescan_speech_direction_phone_down",
        GuideKeys.movePhoneCloser to "sensescan_speech_direction_phone_closer",
        GuideKeys.vibrationOff to "sensescan_speech_vibration_off_warning",
        GuideKeys.torchOn to "sensescan_speech_torch_on",
        FormatKeys.qrCode to "sensescan_barcode_format_qr_code",
        FormatKeys.ean13 to "sensescan_barcode_format_ean_13",
        FormatKeys.ean8 to "sensescan_barcode_format_ean_8",
        FormatKeys.upcA to "sensescan_barcode_format_upc_a",
        FormatKeys.upcE to "sensescan_barcode_format_upc_e",
        FormatKeys.code39 to "sensescan_barcode_format_code_39",
        FormatKeys.code93 to "sensescan_barcode_format_code_93",
        FormatKeys.code128 to "sensescan_barcode_format_code_128",
        FormatKeys.codabar to "sensescan_barcode_format_codabar",
        FormatKeys.itf to "sensescan_barcode_format_itf",
        FormatKeys.dataMatrix to "sensescan_barcode_format_data_matrix",
        FormatKeys.pdf417 to "sensescan_barcode_format_pdf417",
        FormatKeys.aztec to "sensescan_barcode_format_aztec",
        FormatKeys.gs1Databar to "sensescan_barcode_format_gs1_databar",
        FormatKeys.gs1DatabarExpanded to "sensescan_barcode_format_gs1_databar_expanded",
        FormatKeys.maxicode to "sensescan_barcode_format_maxicode",
        FormatKeys.generic to "sensescan_barcode_format_generic",
        ArcaKeys.invoiceA to "sensescan_arca_voucher_invoice_a",
        ArcaKeys.debitNoteA to "sensescan_arca_voucher_debit_note_a",
        ArcaKeys.creditNoteA to "sensescan_arca_voucher_credit_note_a",
        ArcaKeys.receiptA to "sensescan_arca_voucher_receipt_a",
        ArcaKeys.invoiceB to "sensescan_arca_voucher_invoice_b",
        ArcaKeys.debitNoteB to "sensescan_arca_voucher_debit_note_b",
        ArcaKeys.creditNoteB to "sensescan_arca_voucher_credit_note_b",
        ArcaKeys.receiptB to "sensescan_arca_voucher_receipt_b",
        ArcaKeys.invoiceC to "sensescan_arca_voucher_invoice_c",
        ArcaKeys.debitNoteC to "sensescan_arca_voucher_debit_note_c",
        ArcaKeys.creditNoteC to "sensescan_arca_voucher_credit_note_c",
        ArcaKeys.receiptC to "sensescan_arca_voucher_receipt_c",
        ArcaKeys.invoiceE to "sensescan_arca_voucher_invoice_e",
        ArcaKeys.debitNoteE to "sensescan_arca_voucher_debit_note_e",
        ArcaKeys.creditNoteE to "sensescan_arca_voucher_credit_note_e",
        ArcaKeys.invoiceM to "sensescan_arca_voucher_invoice_m",
        ArcaKeys.debitNoteM to "sensescan_arca_voucher_debit_note_m",
        ArcaKeys.creditNoteM to "sensescan_arca_voucher_credit_note_m",
        ArcaKeys.receiptM to "sensescan_arca_voucher_receipt_m",
        ArcaKeys.smeInvoiceA to "sensescan_arca_voucher_sme_invoice_a",
        ArcaKeys.smeDebitNoteA to "sensescan_arca_voucher_sme_debit_note_a",
        ArcaKeys.smeCreditNoteA to "sensescan_arca_voucher_sme_credit_note_a",
        ArcaKeys.smeInvoiceB to "sensescan_arca_voucher_sme_invoice_b",
        ArcaKeys.smeDebitNoteB to "sensescan_arca_voucher_sme_debit_note_b",
        ArcaKeys.smeCreditNoteB to "sensescan_arca_voucher_sme_credit_note_b",
        ArcaKeys.smeInvoiceC to "sensescan_arca_voucher_sme_invoice_c",
        ArcaKeys.smeDebitNoteC to "sensescan_arca_voucher_sme_debit_note_c",
        ArcaKeys.smeCreditNoteC to "sensescan_arca_voucher_sme_credit_note_c",
        DocumentKeys.reading to "sensescan_document_reading",
        DocumentKeys.progressOpening to "sensescan_document_progress_opening",
        DocumentKeys.progressPage to "sensescan_document_progress_page",
        DocumentKeys.progressPageNoTotal to "sensescan_document_progress_page_unknown",
        DocumentKeys.progressSlide to "sensescan_document_progress_slide",
        DocumentKeys.progressSlideNoTotal to "sensescan_document_progress_slide_unknown",
        DocumentKeys.progressImage to "sensescan_document_progress_image",
        DocumentKeys.progressImageNoTotal to "sensescan_document_progress_image_unknown",
        DocumentKeys.foundPage to "sensescan_document_found_page",
        DocumentKeys.foundSlide to "sensescan_document_found_slide",
        DocumentKeys.foundImage to "sensescan_document_found_image",
        DocumentKeys.foundSheet to "sensescan_document_found_sheet",
        DocumentKeys.foundSheetCell to "sensescan_document_found_sheet_cell",
        DocumentKeys.noCode to "sensescan_document_no_code_found",
        DocumentKeys.noCodeFormFields to "sensescan_document_no_code_form_fields",
        DocumentKeys.noReadableImages to "sensescan_document_no_readable_images",
        DocumentKeys.errorPassword to "sensescan_document_error_password",
        DocumentKeys.errorUnreadable to "sensescan_document_error_unreadable",
        DocumentKeys.errorUnsupported to "sensescan_document_error_unsupported",
        DocumentKeys.errorTooLarge to "sensescan_document_error_too_large",
        DocumentKeys.skippedPages to "sensescan_document_skipped_pages",
        DocumentKeys.skippedImages to "sensescan_document_skipped_images",
        DocumentKeys.skippedOfLimit to "sensescan_document_skipped_of_limit",
        DocumentKeys.limitPages to "sensescan_document_limit_pages",
        DocumentKeys.limitImages to "sensescan_document_limit_images",
        LabelKeys.spoken to "sensescan_label_spoken",
        LabelKeys.named to "sensescan_label_named",
        LabelKeys.source to "sensescan_label_source",
        LabelKeys.saved to "sensescan_label_saved",
        LabelKeys.deleted to "sensescan_label_deleted",
        LabelKeys.errorEmpty to "sensescan_label_error_empty",
        LabelKeys.errorTooLong to "sensescan_label_error_too_long",
        LabelKeys.errorSaveFailed to "sensescan_label_error_save_failed",
        LabelKeys.errorDeleteFailed to "sensescan_label_error_delete_failed",
        LookupKeys.detailProduct to "sensescan_lookup_label_product",
        LookupKeys.detailBrand to "sensescan_lookup_label_brand",
        LookupKeys.detailQuantity to "sensescan_lookup_label_quantity",
        LookupKeys.detailLaboratory to "sensescan_lookup_label_laboratory",
        LookupKeys.prescriptionRequired to "sensescan_lookup_prescription_required",
        LookupKeys.prescriptionNotRequired to "sensescan_lookup_prescription_not_required",
        LookupKeys.sourceFood to "sensescan_lookup_detail_source",
        LookupKeys.sourceNamed to "sensescan_lookup_detail_source_named",
        LookupKeys.sourceCima to "sensescan_lookup_detail_source_cima",
        LookupKeys.sourceCimaDated to "sensescan_lookup_detail_source_cima_dated",
        LookupKeys.foundWithoutName to "sensescan_lookup_found_without_name",
        LookupKeys.notFound to "sensescan_lookup_not_found",
        LookupKeys.cleared to "sensescan_lookup_clear_done",
        LookupKeys.licenseeOnly to "sensescan_lookup_licensee_only",
        LookupKeys.noConnection to "sensescan_lookup_no_connection",
        LookupKeys.serviceUnavailable to "sensescan_lookup_service_unavailable",
        LookupKeys.medicineNotFound to "sensescan_lookup_medicine_not_found",
        LookupKeys.medicineNotSearchable to "sensescan_lookup_medicine_not_searchable",
        LookupKeys.productNotSearchable to "sensescan_lookup_product_not_searchable",
        LookupKeys.packageWarnings to "sensescan_lookup_package_warnings",
        LookupKeys.warningSodium to "sensescan_lookup_package_sodium",
        LookupKeys.warningSugars to "sensescan_lookup_package_sugars",
        LookupKeys.warningSaturatedFat to "sensescan_lookup_package_saturated_fat",
        LookupKeys.warningTotalFat to "sensescan_lookup_package_total_fat",
        LookupKeys.warningCalories to "sensescan_lookup_package_calories",
        LookupKeys.warningSweeteners to "sensescan_lookup_package_sweeteners",
        LookupKeys.warningCaffeine to "sensescan_lookup_package_caffeine",
        LookupKeys.warningOther to "sensescan_lookup_package_other",
        LookupKeys.labelLawExempt to "sensescan_lookup_package_law_exempt",
        LookupKeys.labelLawNotCovered to "sensescan_lookup_package_law_not_covered",
        ResultKeys.paymentTo to "sensescan_content_payment",
        ResultKeys.paymentPix to "sensescan_content_payment_pix",
        ResultKeys.paymentUpi to "sensescan_content_payment_upi",
        ResultKeys.paymentUpiUnnamed to "sensescan_content_payment_upi_unnamed",
        ResultKeys.pagoPaNotice to "sensescan_content_pagopa_notice",
        ResultKeys.paymentCity to "sensescan_content_payment_city",
        ResultKeys.paymentAmount to "sensescan_content_payment_amount_generic",
        ResultKeys.paymentRequest to "sensescan_content_payment_request",
        ResultKeys.paymentRequestAmount to "sensescan_content_payment_request_amount",
        ResultKeys.cryptoPayment to "sensescan_content_crypto_payment",
        ResultKeys.cryptoPaymentTo to "sensescan_content_crypto_payment_to",
        ResultKeys.cryptoAddressEnding to "sensescan_content_crypto_address_ending",
        ResultKeys.cryptoAddressInvalidEnding to "sensescan_content_crypto_address_invalid_ending",
        ResultKeys.cryptoTokenTransfer to "sensescan_content_crypto_token_transfer",
        ResultKeys.cryptoContractCall to "sensescan_content_crypto_contract_call",
        ResultKeys.cryptoContractEnding to "sensescan_content_crypto_contract_ending",
        ResultKeys.cryptoWebsiteRequest to "sensescan_content_crypto_website_request",
        ResultKeys.cryptoPaymentOtherChain to "sensescan_content_crypto_payment_other_chain",
        ResultKeys.cryptoAddressName to "sensescan_content_crypto_address_name",
        ResultKeys.cryptoContractFunction to "sensescan_content_crypto_contract_function",
        ResultKeys.cryptoContractInvalidEnding to "sensescan_content_crypto_contract_invalid_ending",
        ResultKeys.cryptoNetworkChain to "sensescan_content_crypto_network_chain",
        ResultKeys.amountChileanPesos to "sensescan_content_amount_chilean_pesos",
        ResultKeys.amountPesos to "sensescan_content_amount_pesos",
        ResultKeys.amountUsDollars to "sensescan_content_amount_us_dollars",
        ResultKeys.amountBrazilianReais to "sensescan_content_amount_brazilian_reais",
        ResultKeys.amountIndianRupees to "sensescan_content_amount_indian_rupees",
        ResultKeys.amountEuros to "sensescan_content_amount_euros",
        ResultKeys.amountSwissFrancs to "sensescan_content_amount_swiss_francs",
        ResultKeys.amountCode to "sensescan_content_amount_code",
        ResultKeys.linkSecure to "sensescan_content_link_secure",
        ResultKeys.linkInsecure to "sensescan_content_link_insecure",
        ResultKeys.linkSecureInApp to "sensescan_content_link_secure_in_app",
        ResultKeys.linkInsecureInApp to "sensescan_content_link_insecure_in_app",
        ResultKeys.opensInApp to "sensescan_content_opens_in_app",
        ResultKeys.wifiSecured to "sensescan_content_wifi_secured",
        ResultKeys.wifiOpen to "sensescan_content_wifi_open",
        ResultKeys.phone to "sensescan_content_phone",
        ResultKeys.email to "sensescan_content_email",
        ResultKeys.sms to "sensescan_content_sms",
        ResultKeys.messageSubject to "sensescan_content_message_subject",
        ResultKeys.messageBody to "sensescan_content_message_body",
        ResultKeys.geoPoint to "sensescan_content_geo_point",
        ResultKeys.contactNamed to "sensescan_content_contact_named",
        ResultKeys.contactNameless to "sensescan_content_contact_nameless",
        ResultKeys.calendarEventNamed to "sensescan_content_calendar_event_named",
        ResultKeys.calendarEventNameless to "sensescan_content_calendar_event_nameless",
        ResultKeys.unreadablePayment to "sensescan_content_unreadable_payment",
        ResultKeys.paymentAmountInvalid to "sensescan_content_payment_amount_invalid",
        ResultKeys.hiddenInvisible to "sensescan_content_hidden_invisible_warning",
        ResultKeys.hiddenDirection to "sensescan_content_hidden_direction_warning",
        ResultKeys.withFormat to "sensescan_content_with_format",
        ResultKeys.withNote to "sensescan_content_with_note",
        ResultKeys.withWarnings to "sensescan_content_with_warnings",
        ResultKeys.noteItfPayment to "sensescan_content_itf_payment_note",
        ResultKeys.noteTextBarcode to "sensescan_content_text_barcode_note",
        ResultKeys.encoded to "sensescan_content_encoded",
        ResultKeys.noteEncoded to "sensescan_content_encoded_note",
        ResultKeys.gs1Product to "sensescan_content_gs1_product",
        ResultKeys.gs1Expires to "sensescan_content_gs1_expires",
        ResultKeys.gs1Expired to "sensescan_content_gs1_expired",
        ResultKeys.gs1ExpiredWarning to "sensescan_content_gs1_expired_warning",
        ResultKeys.gs1BestBefore to "sensescan_content_gs1_best_before",
        ResultKeys.gs1Batch to "sensescan_content_gs1_batch",
        ResultKeys.gs1NetWeight to "sensescan_content_gs1_net_weight",
        ResultKeys.gs1Price to "sensescan_content_gs1_price",
        ResultKeys.gs1WithBatchOnly to "sensescan_content_gs1_with_batch_only",
        ResultKeys.gs1Unreadable to "sensescan_content_gs1_unreadable",
        ResultKeys.dniType to "sensescan_content_dni_type",
        ResultKeys.dni to "sensescan_content_dni",
        ResultKeys.arcaInvoice to "sensescan_content_arca_invoice",
        ResultKeys.spainInvoice to "sensescan_content_spain_invoice",
        ResultKeys.chileReceipt to "sensescan_content_chile_receipt",
        ResultKeys.chileInvoice to "sensescan_content_chile_invoice",
        ResultKeys.chileDocument to "sensescan_content_chile_document",
        ResultKeys.driverLicenseType to "sensescan_content_driver_license_type",
        ResultKeys.driverLicense to "sensescan_content_driver_license",
        ResultKeys.healthCardType to "sensescan_content_health_card_type",
        ResultKeys.healthCardOntario to "sensescan_content_health_card_ontario",
        ResultKeys.healthCardQuebec to "sensescan_content_health_card_quebec",
        ResultKeys.italianTaxCode to "sensescan_content_italian_tax_code",
        ResultKeys.twoFactorIssuerAccount to "sensescan_content_two_factor_issuer_account",
        ResultKeys.twoFactorIssuer to "sensescan_content_two_factor_issuer",
        ResultKeys.twoFactorAccount to "sensescan_content_two_factor_account",
        ResultKeys.twoFactorPlain to "sensescan_content_two_factor",
        ResultKeys.twoFactorExport to "sensescan_content_two_factor_export",
        ResultKeys.transportTicket to "sensescan_content_transport_ticket",
        ResultKeys.transportTicketType to "sensescan_content_transport_ticket_type",
        ResultKeys.binaryData to "sensescan_content_binary_data",
        ResultKeys.passkeySignIn to "sensescan_content_passkey_sign_in",
        ResultKeys.socialChat to "sensescan_content_social_chat",
        ResultKeys.socialChatNameless to "sensescan_content_social_chat_nameless",
        ResultKeys.socialGroupInvite to "sensescan_content_social_group_invite",
        ResultKeys.socialProfile to "sensescan_content_social_profile",
        ResultKeys.socialProfileNameless to "sensescan_content_social_profile_nameless",
        ResultKeys.socialPage to "sensescan_content_social_page",
        ResultKeys.socialPageNameless to "sensescan_content_social_page_nameless",
        ResultKeys.socialChannel to "sensescan_content_social_channel",
        ResultKeys.socialChannelNameless to "sensescan_content_social_channel_nameless",
        ResultKeys.socialVideo to "sensescan_content_social_video",
        ResultKeys.socialVideoBy to "sensescan_content_social_video_by",
        ResultKeys.provinceOntario to "sensescan_content_province_ontario",
        ResultKeys.provinceQuebec to "sensescan_content_province_quebec",
        DetailKeys.account to "sensescan_content_detail_account",
        DetailKeys.address to "sensescan_content_detail_address",
        DetailKeys.amount to "sensescan_content_detail_amount",
        DetailKeys.batch to "sensescan_content_detail_batch",
        DetailKeys.beneficiary to "sensescan_content_detail_beneficiary",
        DetailKeys.bestBefore to "sensescan_content_detail_best_before",
        DetailKeys.birthday to "sensescan_content_detail_birthday",
        DetailKeys.city to "sensescan_content_detail_city",
        DetailKeys.content to "sensescan_content_detail_content",
        DetailKeys.creditorTaxCode to "sensescan_content_detail_creditor_tax_code",
        DetailKeys.cryptoNetwork to "sensescan_content_detail_crypto_network",
        DetailKeys.cryptoAddress to "sensescan_content_detail_crypto_address",
        DetailKeys.cryptoAddressInvalid to "sensescan_content_detail_crypto_address_invalid",
        DetailKeys.cryptoName to "sensescan_content_detail_crypto_name",
        DetailKeys.cryptoWebsite to "sensescan_content_detail_crypto_website",
        DetailKeys.date to "sensescan_content_detail_date",
        DetailKeys.description to "sensescan_content_detail_description",
        DetailKeys.dniProcedureNumber to "sensescan_content_detail_dni_procedure_number",
        DetailKeys.dniSurnames to "sensescan_content_detail_dni_surnames",
        DetailKeys.dniGivenNames to "sensescan_content_detail_dni_given_names",
        DetailKeys.dniSex to "sensescan_content_detail_dni_sex",
        DetailKeys.dniDocumentNumber to "sensescan_content_detail_dni_document_number",
        DetailKeys.dniCopy to "sensescan_content_detail_dni_copy",
        DetailKeys.dniBirthDate to "sensescan_content_detail_dni_birth_date",
        DetailKeys.dniIssueDate to "sensescan_content_detail_dni_issue_date",
        DetailKeys.documentType to "sensescan_content_detail_document_type",
        DetailKeys.domain to "sensescan_content_detail_domain",
        DetailKeys.email to "sensescan_content_detail_email",
        DetailKeys.ends to "sensescan_content_detail_ends",
        DetailKeys.eventTitle to "sensescan_content_detail_event_title",
        DetailKeys.expires to "sensescan_content_detail_expires",
        DetailKeys.expiredDate to "sensescan_content_detail_expired_date",
        DetailKeys.folio to "sensescan_content_detail_folio",
        DetailKeys.format to "sensescan_content_detail_format",
        DetailKeys.healthNumber to "sensescan_content_detail_health_number",
        DetailKeys.healthCardNumber to "sensescan_content_detail_health_card_number",
        DetailKeys.iban to "sensescan_content_detail_iban",
        DetailKeys.invoiceNumber to "sensescan_content_detail_invoice_number",
        DetailKeys.issuerCuit to "sensescan_content_detail_issuer_cuit",
        DetailKeys.issuerNif to "sensescan_content_detail_issuer_nif",
        DetailKeys.issuerRut to "sensescan_content_detail_issuer_rut",
        DetailKeys.italianTaxCode to "sensescan_content_detail_italian_tax_code",
        DetailKeys.item to "sensescan_content_detail_item",
        DetailKeys.jobTitle to "sensescan_content_detail_job_title",
        DetailKeys.latitude to "sensescan_content_detail_latitude",
        DetailKeys.licenseLastName to "sensescan_content_detail_license_last_name",
        DetailKeys.licenseFirstName to "sensescan_content_detail_license_first_name",
        DetailKeys.licenseMiddleName to "sensescan_content_detail_license_middle_name",
        DetailKeys.licenseNumber to "sensescan_content_detail_license_number",
        DetailKeys.licenseExpiryDate to "sensescan_content_detail_license_expiry_date",
        DetailKeys.licenseIssuer to "sensescan_content_detail_license_issuer",
        DetailKeys.licenseCountry to "sensescan_content_detail_license_country",
        DetailKeys.location to "sensescan_content_detail_location",
        DetailKeys.longitude to "sensescan_content_detail_longitude",
        DetailKeys.merchant to "sensescan_content_detail_merchant",
        DetailKeys.message to "sensescan_content_detail_message",
        DetailKeys.name to "sensescan_content_detail_name",
        DetailKeys.nationalMedicineCode to "sensescan_content_detail_national_medicine_code",
        DetailKeys.netWeight to "sensescan_content_detail_net_weight",
        DetailKeys.price to "sensescan_content_detail_price",
        DetailKeys.kilograms to "sensescan_content_detail_kilograms",
        DetailKeys.network to "sensescan_content_detail_network",
        DetailKeys.note to "sensescan_content_detail_note",
        DetailKeys.number to "sensescan_content_detail_number",
        DetailKeys.opensIn to "sensescan_content_detail_opens_in",
        DetailKeys.organization to "sensescan_content_detail_organization",
        DetailKeys.pagopaNoticeCode to "sensescan_content_detail_pagopa_notice_code",
        DetailKeys.phone to "sensescan_content_detail_phone",
        DetailKeys.pointOfSale to "sensescan_content_detail_point_of_sale",
        DetailKeys.productCode to "sensescan_content_detail_product_code",
        DetailKeys.province to "sensescan_content_detail_province",
        DetailKeys.reference to "sensescan_content_detail_reference",
        DetailKeys.security to "sensescan_content_detail_security",
        DetailKeys.serial to "sensescan_content_detail_serial",
        DetailKeys.service to "sensescan_content_detail_service",
        DetailKeys.starts to "sensescan_content_detail_starts",
        DetailKeys.subject to "sensescan_content_detail_subject",
        DetailKeys.voucherType to "sensescan_content_detail_voucher_type",
        DetailKeys.warning to "sensescan_content_detail_warning",
        DetailKeys.web to "sensescan_content_detail_web",
        DetailKeys.wifiSecurityOpen to "sensescan_content_detail_wifi_security_open",
        DetailKeys.wifiSecurityWpa to "sensescan_content_detail_wifi_security_wpa",
        DetailKeys.wifiSecurityWep to "sensescan_content_detail_wifi_security_wep",
        DetailKeys.wifiSecurityUnknown to "sensescan_content_detail_wifi_security_unknown",
        NoticeKeys.firstTime to "sensescan_first_time_hint",
        NoticeKeys.noCodeYet to "sensescan_no_code_found_yet_hint",
        NoticeKeys.zoomIn to "sensescan_zoom_in_hint",
        NoticeKeys.zoomOut to "sensescan_zoom_out_hint",
        NoticeKeys.zoomNormal to "sensescan_zoom_normal_hint",
        NoticeKeys.torchBattery to "sensescan_torch_battery_line",
        NoticeKeys.cameraPermissionRationale to "sensescan_camera_permission_rationale",
        NoticeKeys.cameraPermissionDenied to "sensescan_camera_permission_denied",
        NoticeKeys.volumeLow to "sensescan_volume_low",
        NoticeKeys.volumeZero to "sensescan_volume_zero",
        NoticeKeys.channelRefusal to "sensescan_channel_refusal_message",
        NoticeKeys.noCamera to "sensescan_error_no_camera",
        OutcomeKeys.decodedValue to "sensescan_decoded_value",
        OutcomeKeys.imageScan to "sensescan_image_scan_result",
        OutcomeKeys.hiddenMarkerInvisible to "sensescan_hidden_character_invisible",
        OutcomeKeys.hiddenMarkerDirection to "sensescan_hidden_character_direction",
        OutcomeKeys.paymentNotice to "sensescan_payment_notice",
        OutcomeKeys.wifiChooseNetwork to "sensescan_wifi_choose_network_message",
        OutcomeKeys.wifiAlreadySaved to "sensescan_wifi_already_saved_message",
        OutcomeKeys.wifiAddFailed to "sensescan_wifi_add_failed_message",
        OutcomeKeys.noApp to "sensescan_action_no_app",
        OutcomeKeys.copiedToClipboard to "sensescan_image_scan_copied_to_clipboard",
        OutcomeKeys.detailLine to "sensescan_content_detail_line",
        OutcomeKeys.multipleFound to "sensescan_image_scan_multiple_found",
        LinkWarningKeys.notHttps to "sensescan_open_link_warning_not_https",
        LinkWarningKeys.ipAddress to "sensescan_open_link_warning_ip_address",
        LinkWarningKeys.punycode to "sensescan_open_link_warning_punycode",
        LinkWarningKeys.userInfo to "sensescan_open_link_warning_user_info",
        LinkWarningKeys.unusualPort to "sensescan_open_link_warning_unusual_port",
        LinkWarningKeys.embeddedDomain to "sensescan_open_link_warning_embedded_domain",
        LinkWarningKeys.lookalikeBrand to "sensescan_open_link_warning_lookalike_brand",
        ImageOutcomeKeys.cancelled to "sensescan_image_scan_cancelled",
        ImageOutcomeKeys.reading to "sensescan_image_scan_reading",
        ImageOutcomeKeys.noCode to "sensescan_image_scan_no_code_found",
        ImageOutcomeKeys.openFailed to "sensescan_image_scan_open_failed",
        ImageOutcomeKeys.noClipboardImage to "sensescan_image_scan_no_clipboard_image",
        ImageOutcomeKeys.sharedJoin to "sensescan_image_scan_shared_prefix_join",
        PdfStatusKeys.checking to "sensescan_pdf_status_checking",
        PdfStatusKeys.downloading to "sensescan_pdf_status_downloading",
        PdfStatusKeys.opening to "sensescan_pdf_status_opening",
        PdfStatusKeys.tooLarge to "sensescan_pdf_error_too_large",
        PdfStatusKeys.downloadFailed to "sensescan_pdf_error_download",
        PdfStatusKeys.noReader to "sensescan_pdf_no_reader",
        PdfStatusKeys.saveFailed to "sensescan_pdf_save_failed",
        PdfStatusKeys.saved to "sensescan_pdf_saved",
        ImageOutcomeKeys.sharedCount to "sensescan_image_scan_shared_count_prefix",
        PackageTextKeys.guidance to "sensescan_package_text_guidance",
        PackageTextKeys.cameraRationale to "sensescan_package_text_camera_rationale",
        PackageTextKeys.cameraDenied to "sensescan_package_text_camera_denied",
        PackageTextKeys.cameraError to "sensescan_package_text_camera_error",
        PackageTextKeys.readError to "sensescan_package_text_read_error",
        PackageTextKeys.none to "sensescan_package_text_none",
        PackageTextKeys.upsideDown to "sensescan_package_text_upside_down",
        PackageTextKeys.turnClockwise to "sensescan_package_text_turn_clockwise",
        PackageTextKeys.turnCounterclockwise to "sensescan_package_text_turn_counterclockwise",
        PackageTextKeys.checkOne to "sensescan_package_text_check_one",
        PackageTextKeys.expiryMonth to "sensescan_package_expiry_month",
        PackageTextKeys.expiryDay to "sensescan_package_expiry_day",
        PackageTextKeys.expiryMonthPast to "sensescan_package_expiry_month_past",
        PackageTextKeys.expiryDayPast to "sensescan_package_expiry_day_past",
        PackageTextKeys.found to "sensescan_package_text_found",
    ).mapKeys { (key, _) -> if (key is PluralKey) key.id else (key as PhraseKey).id }
}
