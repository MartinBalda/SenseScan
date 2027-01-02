package com.sensescan.guidance.wording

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        checking.id to "sensescan_pdf_status_checking",
        downloading.id to "sensescan_pdf_status_downloading",
        opening.id to "sensescan_pdf_status_opening",
        tooLarge.id to "sensescan_pdf_error_too_large",
        downloadFailed.id to "sensescan_pdf_error_download",
        noReader.id to "sensescan_pdf_no_reader",
        saveFailed.id to "sensescan_pdf_save_failed",
        saved.id to "sensescan_pdf_saved",
    )
}

private fun pdfNote(case: String): String =
    "Mensaje del diálogo que abre un enlace a un documento PDF; se dice y se muestra $case."
