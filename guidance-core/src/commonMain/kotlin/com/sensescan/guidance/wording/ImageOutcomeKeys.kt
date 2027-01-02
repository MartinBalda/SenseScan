package com.sensescan.guidance.wording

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        cancelled.id to "sensescan_image_scan_cancelled",
        reading.id to "sensescan_image_scan_reading",
        noCode.id to "sensescan_image_scan_no_code_found",
        openFailed.id to "sensescan_image_scan_open_failed",
        noClipboardImage.id to "sensescan_image_scan_no_clipboard_image",
        sharedJoin.id to "sensescan_image_scan_shared_prefix_join",
        sharedCount.id to "sensescan_image_scan_shared_count_prefix",
    )
}

private fun imageNote(case: String): String =
    "Se dice y se muestra en la pantalla de leer un código de una imagen cuando $case."
