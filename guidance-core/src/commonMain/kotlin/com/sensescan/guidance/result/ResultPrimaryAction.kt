package com.sensescan.guidance.result

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.webLinkOf

/** One action a result can offer for what was read; the order of [contentActionKindsFor] is the order on screen. */
enum class ResultActionKind {
    OPEN_LINK,
    CONNECT_WIFI,
    SHOW_WIFI_PASSWORD,
    SHOW_TWO_FACTOR_SECRET,
    ADD_CONTACT,
    MESSAGE_WHATSAPP,
    ADD_CALENDAR,
    CALL,

    /** Hands a passkey sign-in code to the system, which asks before signing in. */
    SIGN_IN_WITH_PASSKEY,
}

/** The one action a single result puts first, in the Primary style. */
enum class PrimaryResultAction {
    OPEN_LINK,
    CONNECT_WIFI,
    ADD_CONTACT,
    ADD_CALENDAR,
    CALL,
    SIGN_IN_WITH_PASSKEY,

    /** «Escanear de nuevo» on the camera, «Elegir otra imagen o archivo» on the image screen. */
    SCAN_AGAIN,
}

/**
 * The web link [content] offers to open, or null: a web link itself, a GS1 Digital Link, or the
 * official page of an ARCA or Spanish invoice. The one place that says which kinds have a link;
 * pure, so the primary rule can be tested without Android.
 */
fun resultLinkOf(content: ScannedContent): ScannedContent.WebLink? = when (content) {
    is ScannedContent.WebLink -> content
    is ScannedContent.Gs1Product -> content.link?.let { webLinkOf(it) as? ScannedContent.WebLink }
    is ScannedContent.ArcaInvoice -> webLinkOf(content.url) as? ScannedContent.WebLink
    is ScannedContent.SpainInvoice -> webLinkOf(content.url) as? ScannedContent.WebLink
    else -> null
}

/**
 * The content actions [content] gets, in the order they show: «Abrir enlace» for a link, «Conectar»
 * (then «Mostrar contraseña» when [wifiPasswordAvailable]) for Wi-Fi, «Agregar contacto» (then
 * WhatsApp when [whatsAppAvailable]), «Agregar al calendario», «Llamar» and «Iniciar sesión con este
 * código» for a passkey sign-in code. Payment and the other
 * untyped kinds get none.
 */
fun contentActionKindsFor(
    content: ScannedContent,
    wifiPasswordAvailable: Boolean = false,
    whatsAppAvailable: Boolean = false,
    twoFactorSecretAvailable: Boolean = false,
): List<ResultActionKind> = when (content) {
    is ScannedContent.Wifi -> listOfNotNull(
        ResultActionKind.CONNECT_WIFI,
        ResultActionKind.SHOW_WIFI_PASSWORD.takeIf { wifiPasswordAvailable },
    )

    is ScannedContent.Contact -> listOfNotNull(
        ResultActionKind.ADD_CONTACT,
        ResultActionKind.MESSAGE_WHATSAPP.takeIf { whatsAppAvailable },
    )

    is ScannedContent.TwoFactorSetup -> listOfNotNull(ResultActionKind.SHOW_TWO_FACTOR_SECRET.takeIf { twoFactorSecretAvailable })

    is ScannedContent.CalendarEvent -> listOf(ResultActionKind.ADD_CALENDAR)

    is ScannedContent.Phone -> listOf(ResultActionKind.CALL)

    ScannedContent.PasskeySignIn -> listOf(ResultActionKind.SIGN_IN_WITH_PASSKEY)

    else -> if (resultLinkOf(content) != null) listOf(ResultActionKind.OPEN_LINK) else emptyList()
}

/**
 * The primary rule: the first content action when the content has one, otherwise scanning again.
 * The leaflet link arrives late and is never a content action here, so the large button never
 * changes after the result is announced.
 */
fun primaryActionFor(content: ScannedContent): PrimaryResultAction =
    when (contentActionKindsFor(content).firstOrNull()) {
        ResultActionKind.OPEN_LINK -> PrimaryResultAction.OPEN_LINK

        ResultActionKind.CONNECT_WIFI -> PrimaryResultAction.CONNECT_WIFI

        ResultActionKind.ADD_CONTACT -> PrimaryResultAction.ADD_CONTACT

        ResultActionKind.ADD_CALENDAR -> PrimaryResultAction.ADD_CALENDAR

        ResultActionKind.CALL -> PrimaryResultAction.CALL

        ResultActionKind.SIGN_IN_WITH_PASSKEY -> PrimaryResultAction.SIGN_IN_WITH_PASSKEY

        // Never first: Show password and Message on WhatsApp follow Connect / Add contact, and
        // Show secret key is kept behind Scan again on purpose.
        ResultActionKind.SHOW_WIFI_PASSWORD, ResultActionKind.SHOW_TWO_FACTOR_SECRET, ResultActionKind.MESSAGE_WHATSAPP, null ->
            PrimaryResultAction.SCAN_AGAIN
    }
