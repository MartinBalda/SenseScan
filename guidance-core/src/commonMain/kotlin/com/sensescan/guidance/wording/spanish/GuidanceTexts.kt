package com.sensescan.guidance.wording.spanish

import com.sensescan.guidance.wording.GuideKeys
import com.sensescan.guidance.wording.NoticeKeys
import com.sensescan.guidance.wording.PhraseKey

/** The live guidance and the camera notices, in Spanish. */
internal val guidanceTexts: Map<PhraseKey, String> = mapOf(
    GuideKeys.codeFound to "Código encontrado",
    GuideKeys.holdStill to "Mantén la posición",
    GuideKeys.scanned to "Escaneado",
    GuideKeys.codeLost to "Código perdido",
    GuideKeys.codeUnreadable to "Todavía no se puede leer. Si aquí no hay un código, prueba en otra parte del producto; si lo hay, aléjate un poco o cambia el ángulo.",
    GuideKeys.tooClose to "Aléjate un poco",
    GuideKeys.voiceSample to "Así suena la voz de la guía.",
    GuideKeys.directionLeft to "Izquierda",
    GuideKeys.directionRight to "Derecha",
    GuideKeys.directionUp to "Arriba",
    GuideKeys.directionDown to "Abajo",
    GuideKeys.directionCloser to "Más cerca",
    GuideKeys.movePhoneLeft to "Mueve el teléfono a la izquierda",
    GuideKeys.movePhoneRight to "Mueve el teléfono a la derecha",
    GuideKeys.movePhoneUp to "Mueve el teléfono hacia arriba",
    GuideKeys.movePhoneDown to "Mueve el teléfono hacia abajo",
    GuideKeys.movePhoneCloser to "Acerca el teléfono",
    GuideKeys.vibrationOff to "La vibración está desactivada en los ajustes del teléfono.",
    GuideKeys.torchOn to "Linterna encendida",
    NoticeKeys.firstTime to "Mueve el teléfono despacio; los sonidos te guían hacia el código.",
    NoticeKeys.noCodeYet to "Todavía no encuentro ningún código. Mueve el teléfono despacio o gira el producto.",
    NoticeKeys.zoomIn to "Acercando la imagen, mantén el teléfono quieto",
    NoticeKeys.zoomOut to "Alejando la imagen",
    NoticeKeys.zoomNormal to "Vista normal",
    NoticeKeys.torchBattery to "Batería baja: %1\$d %%",
    NoticeKeys.cameraPermissionRationale to "SenseScan necesita acceso a la cámara para encontrar y leer códigos.",
    NoticeKeys.cameraPermissionDenied to "Se denegó el permiso de cámara. Abre los ajustes del sistema de esta app y permite la cámara para usar la guía en vivo.",
    NoticeKeys.volumeLow to "El volumen está bajo.",
    NoticeKeys.volumeZero to "El volumen está en cero: súbelo para escuchar la guía.",
    NoticeKeys.channelRefusal to "Los tonos, la vibración y la guía por voz no pueden estar apagados a la vez. Te quedarías sin guía.",
    NoticeKeys.noCamera to "Este dispositivo no tiene cámara trasera. Puedes leer códigos desde una imagen.",
)
