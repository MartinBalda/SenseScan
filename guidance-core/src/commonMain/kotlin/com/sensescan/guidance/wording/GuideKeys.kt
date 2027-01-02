package com.sensescan.guidance.wording

import com.sensescan.guidance.speech.SpeechEvent
import com.sensescan.guidance.speech.VoiceDirection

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

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        codeFound.id to "sensescan_speech_code_sighted",
        holdStill.id to "sensescan_speech_code_aligned",
        scanned.id to "sensescan_speech_code_decoded",
        codeLost.id to "sensescan_speech_code_lost",
        codeUnreadable.id to "sensescan_speech_code_unreadable",
        tooClose.id to "sensescan_speech_code_too_close",
        voiceSample.id to "sensescan_speech_voice_sample",
        directionLeft.id to "sensescan_speech_direction_left",
        directionRight.id to "sensescan_speech_direction_right",
        directionUp.id to "sensescan_speech_direction_up",
        directionDown.id to "sensescan_speech_direction_down",
        directionCloser.id to "sensescan_speech_direction_closer",
        movePhoneLeft.id to "sensescan_speech_direction_phone_left",
        movePhoneRight.id to "sensescan_speech_direction_phone_right",
        movePhoneUp.id to "sensescan_speech_direction_phone_up",
        movePhoneDown.id to "sensescan_speech_direction_phone_down",
        movePhoneCloser.id to "sensescan_speech_direction_phone_closer",
        vibrationOff.id to "sensescan_speech_vibration_off_warning",
        torchOn.id to "sensescan_speech_torch_on",
    )
}

private fun directionNote(where: String): String =
    "Una sola palabra durante la guía: mover el teléfono hacia $where. Lo más corta posible."

private fun movePhoneNote(where: String): String =
    "Primera indicación de cada escaneo: mover el teléfono hacia $where. Nombra el teléfono para que se entienda qué se mueve."
