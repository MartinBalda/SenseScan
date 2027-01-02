package com.sensescan.guidance.wording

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        reading.id to "sensescan_document_reading",
        progressOpening.id to "sensescan_document_progress_opening",
        progressPage.id to "sensescan_document_progress_page",
        progressPageNoTotal.id to "sensescan_document_progress_page_unknown",
        progressSlide.id to "sensescan_document_progress_slide",
        progressSlideNoTotal.id to "sensescan_document_progress_slide_unknown",
        progressImage.id to "sensescan_document_progress_image",
        progressImageNoTotal.id to "sensescan_document_progress_image_unknown",
        foundPage.id to "sensescan_document_found_page",
        foundSlide.id to "sensescan_document_found_slide",
        foundImage.id to "sensescan_document_found_image",
        foundSheet.id to "sensescan_document_found_sheet",
        foundSheetCell.id to "sensescan_document_found_sheet_cell",
        noCode.id to "sensescan_document_no_code_found",
        noCodeFormFields.id to "sensescan_document_no_code_form_fields",
        noReadableImages.id to "sensescan_document_no_readable_images",
        errorPassword.id to "sensescan_document_error_password",
        errorUnreadable.id to "sensescan_document_error_unreadable",
        errorUnsupported.id to "sensescan_document_error_unsupported",
        errorTooLarge.id to "sensescan_document_error_too_large",
        skippedPages.id to "sensescan_document_skipped_pages",
        skippedImages.id to "sensescan_document_skipped_images",
        skippedOfLimit.id to "sensescan_document_skipped_of_limit",
        limitPages.id to "sensescan_document_limit_pages",
        limitImages.id to "sensescan_document_limit_images",
    )
}

private fun progressNote(item: String, total: Boolean): String =
    "Mensaje del cuadro de progreso mientras se lee un documento; TalkBack lo dice cada vez que cambia. " +
        "%1\$d es el número de la $item que se está leyendo" +
        (if (total) "; %2\$d es el total." else ". Se usa cuando todavía no se sabe el total.")

private fun foundNote(where: String): String =
    "Línea de detalle del resultado cuando un documento tenía un solo código: dónde estaba. %1\$d es el número de $where."
