package com.sensescan.guidance.wording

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        qrCode.id to "sensescan_barcode_format_qr_code",
        ean13.id to "sensescan_barcode_format_ean_13",
        ean8.id to "sensescan_barcode_format_ean_8",
        upcA.id to "sensescan_barcode_format_upc_a",
        upcE.id to "sensescan_barcode_format_upc_e",
        code39.id to "sensescan_barcode_format_code_39",
        code93.id to "sensescan_barcode_format_code_93",
        code128.id to "sensescan_barcode_format_code_128",
        codabar.id to "sensescan_barcode_format_codabar",
        itf.id to "sensescan_barcode_format_itf",
        dataMatrix.id to "sensescan_barcode_format_data_matrix",
        pdf417.id to "sensescan_barcode_format_pdf417",
        aztec.id to "sensescan_barcode_format_aztec",
        gs1Databar.id to "sensescan_barcode_format_gs1_databar",
        gs1DatabarExpanded.id to "sensescan_barcode_format_gs1_databar_expanded",
        maxicode.id to "sensescan_barcode_format_maxicode",
        generic.id to "sensescan_barcode_format_generic",
    )
}

private fun linearNote(name: String, usedOn: String): String =
    "Nombre del formato que se dice después de leer un código de barras lineal, usado en $usedOn. " +
        "«$name» es un nombre propio y no se traduce; solo se traduce «código de barras»."

private fun twoDNote(name: String): String =
    "Nombre del formato que se dice después de leer un código bidimensional. " +
        "«$name» es un nombre propio y no se traduce; solo se traduce «código»."
