package com.sensescan.guidance.wording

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        decodedValue.id to "sensescan_decoded_value",
        imageScan.id to "sensescan_image_scan_result",
        hiddenMarkerInvisible.id to "sensescan_hidden_character_invisible",
        hiddenMarkerDirection.id to "sensescan_hidden_character_direction",
        paymentNotice.id to "sensescan_payment_notice",
        wifiChooseNetwork.id to "sensescan_wifi_choose_network_message",
        wifiAlreadySaved.id to "sensescan_wifi_already_saved_message",
        wifiAddFailed.id to "sensescan_wifi_add_failed_message",
        noApp.id to "sensescan_action_no_app",
        copiedToClipboard.id to "sensescan_image_scan_copied_to_clipboard",
        detailLine.id to "sensescan_content_detail_line",
        multipleFound.id to "sensescan_image_scan_multiple_found",
    )
}

private fun outcomeNote(source: String): String =
    "Frase de un código leído desde $source. %1\$s es la descripción del contenido, por ejemplo «Enlace a example.com, código QR»."

private fun markerNote(what: String): String =
    "Marca que reemplaza, dentro del texto leído, a $what, para que se escuche. Los corchetes se conservan."

private fun actionNote(what: String): String =
    "Se dice y se muestra un momento después de tocar $what."
