package com.sensescan.guidance.wording.spanish

import com.sensescan.guidance.wording.DocumentKeys
import com.sensescan.guidance.wording.ImageOutcomeKeys
import com.sensescan.guidance.wording.LinkWarningKeys
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.PdfStatusKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.PluralKey
import com.sensescan.guidance.wording.PluralText

/** How a read, a document, an image, a link or a PDF went, in Spanish. */
internal val outcomeTexts: Map<PhraseKey, String> = mapOf(
    DocumentKeys.reading to "Leyendo el documento…",
    DocumentKeys.progressOpening to "Abriendo el documento…",
    DocumentKeys.progressPage to "Leyendo página %1\$d de %2\$d",
    DocumentKeys.progressPageNoTotal to "Leyendo página %1\$d",
    DocumentKeys.progressSlide to "Leyendo diapositiva %1\$d de %2\$d",
    DocumentKeys.progressSlideNoTotal to "Leyendo diapositiva %1\$d",
    DocumentKeys.progressImage to "Leyendo imagen %1\$d de %2\$d",
    DocumentKeys.progressImageNoTotal to "Leyendo imagen %1\$d",
    DocumentKeys.foundPage to "Encontrado en la página %1\$d",
    DocumentKeys.foundSlide to "Encontrado en la diapositiva %1\$d",
    DocumentKeys.foundImage to "Encontrado en la imagen %1\$d del documento",
    DocumentKeys.foundSheet to "Encontrado en la hoja %1\$s",
    DocumentKeys.foundSheetCell to "Encontrado en la hoja %1\$s, celda %2\$s",
    DocumentKeys.noCode to "No se encontró ningún código en el documento.",
    DocumentKeys.noCodeFormFields to "No se encontró ningún código. El documento tiene campos de formulario que SenseScan todavía no puede leer, y un código podría estar ahí. Si lo tienes impreso, escanéalo con la cámara.",
    DocumentKeys.noReadableImages to "El documento no tiene imágenes que se puedan leer.",
    DocumentKeys.errorPassword to "El PDF tiene contraseña. Ábrelo en otra aplicación, quita la contraseña y vuelve a intentarlo.",
    DocumentKeys.errorUnreadable to "No se pudo leer el documento.",
    DocumentKeys.errorUnsupported to "Este tipo de archivo no se puede leer.",
    DocumentKeys.errorTooLarge to "El documento es demasiado grande para leerlo.",
    OutcomeKeys.decodedValue to "Escaneado: %1\$s",
    OutcomeKeys.imageScan to "Escaneado: %1\$s",
    OutcomeKeys.hiddenMarkerInvisible to "[espacio invisible]",
    OutcomeKeys.hiddenMarkerDirection to "[cambio de dirección]",
    OutcomeKeys.paymentNotice to "SenseScan no hace pagos ni transferencias. Para pagar, abre la app de tu banco o billetera y escanea el código desde ahí.",
    OutcomeKeys.wifiChooseNetwork to "Elige la red %1\$s en los ajustes de Wi-Fi.",
    OutcomeKeys.wifiAlreadySaved to "Esta red ya está guardada en el teléfono.",
    OutcomeKeys.wifiAddFailed to "No se pudo agregar la red.",
    OutcomeKeys.noApp to "No hay ninguna app en este teléfono para hacer esto.",
    OutcomeKeys.copiedToClipboard to "Copiado al portapapeles.",
    OutcomeKeys.detailLine to "%1\$s: %2\$s",
    LinkWarningKeys.notHttps to "No usa una conexión segura.",
    LinkWarningKeys.ipAddress to "Usa una dirección IP en lugar de un nombre.",
    LinkWarningKeys.punycode to "Su nombre usa caracteres inusuales que pueden imitar otro sitio.",
    LinkWarningKeys.userInfo to "Esconde otra dirección antes del '@'.",
    LinkWarningKeys.unusualPort to "Usa un puerto inusual.",
    LinkWarningKeys.embeddedDomain to "El nombre incluye otro dominio, %1\$s, antes del dominio real.",
    LinkWarningKeys.lookalikeBrand to "El nombre se parece a %1\$s, pero no es su sitio oficial.",
    ImageOutcomeKeys.cancelled to "Lectura cancelada.",
    ImageOutcomeKeys.reading to "Leyendo la imagen…",
    ImageOutcomeKeys.noCode to "No se encontró ningún código en la imagen.",
    ImageOutcomeKeys.openFailed to "No se pudo abrir la imagen.",
    ImageOutcomeKeys.noClipboardImage to "No hay ninguna imagen en el portapapeles.",
    ImageOutcomeKeys.sharedJoin to "%1\$s %2\$s",
    PdfStatusKeys.checking to "Revisando el enlace…",
    PdfStatusKeys.downloading to "El enlace lleva a un documento PDF. Descargando…",
    PdfStatusKeys.opening to "PDF descargado. Abriendo…",
    PdfStatusKeys.tooLarge to "El PDF es demasiado grande para descargarlo aquí (máximo %1\$d MB).",
    PdfStatusKeys.downloadFailed to "No se pudo descargar el PDF.",
    PdfStatusKeys.noReader to "No hay ninguna app para leer PDF instalada.",
    PdfStatusKeys.saveFailed to "No se pudo guardar el PDF en Descargas.",
    PdfStatusKeys.saved to "PDF guardado en Descargas.",
)

internal val outcomePlurals: Map<PluralKey, PluralText> = mapOf(
    DocumentKeys.skippedPages to PluralText(one = "No se pudo leer %1\$d página.", other = "No se pudieron leer %1\$d páginas."),
    DocumentKeys.skippedImages to PluralText(one = "No se pudo leer %1\$d imagen.", other = "No se pudieron leer %1\$d imágenes."),
    DocumentKeys.skippedOfLimit to PluralText(one = "No se pudo leer %1\$d de ellas.", other = "No se pudieron leer %1\$d de ellas."),
    DocumentKeys.limitPages to PluralText(one = "Solo se leyó la primera página.", other = "Se leyeron las primeras %1\$d páginas."),
    DocumentKeys.limitImages to PluralText(one = "Solo se leyó la primera imagen.", other = "Se leyeron las primeras %1\$d imágenes."),
    OutcomeKeys.multipleFound to PluralText(one = "Se encontró un código. Elige uno.", other = "Se encontraron %1\$d códigos. Elige uno."),
    ImageOutcomeKeys.sharedCount to PluralText(one = "Se compartió una imagen; se leyó.", other = "Se compartieron %1\$d imágenes; se leyó la primera."),
)
