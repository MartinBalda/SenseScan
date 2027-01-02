package com.sensescan.guidance.wording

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        firstTime.id to "sensescan_first_time_hint",
        noCodeYet.id to "sensescan_no_code_found_yet_hint",
        zoomIn.id to "sensescan_zoom_in_hint",
        zoomOut.id to "sensescan_zoom_out_hint",
        zoomNormal.id to "sensescan_zoom_normal_hint",
        torchBattery.id to "sensescan_torch_battery_line",
        cameraPermissionRationale.id to "sensescan_camera_permission_rationale",
        cameraPermissionDenied.id to "sensescan_camera_permission_denied",
        volumeLow.id to "sensescan_volume_low",
        volumeZero.id to "sensescan_volume_zero",
        channelRefusal.id to "sensescan_channel_refusal_message",
        noCamera.id to "sensescan_error_no_camera",
    )
}

private fun zoomNote(what: String): String =
    "Aviso que se dice y se muestra cuando la cámara cambia el zoom sola: $what. Frase corta, sin punto final."

private fun volumeNote(level: String): String =
    "Línea que se muestra y se anuncia en la pantalla de escaneo cuando el volumen del teléfono está $level."
