package com.sensescan.guidance.wording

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        spoken.id to "sensescan_label_spoken",
        named.id to "sensescan_label_named",
        source.id to "sensescan_label_source",
        saved.id to "sensescan_label_saved",
        deleted.id to "sensescan_label_deleted",
        errorEmpty.id to "sensescan_label_error_empty",
        errorTooLong.id to "sensescan_label_error_too_long",
        errorSaveFailed.id to "sensescan_label_error_save_failed",
        errorDeleteFailed.id to "sensescan_label_error_delete_failed",
    )
}
