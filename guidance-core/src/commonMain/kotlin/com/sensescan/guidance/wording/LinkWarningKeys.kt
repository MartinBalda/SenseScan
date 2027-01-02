package com.sensescan.guidance.wording

/**
 * One sentence per reason a scanned link looks risky. They used to be the `sensescan_open_link_warning_*` strings of
 * `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each old name.
 */
object LinkWarningKeys {
    val notHttps = PhraseKey("notice.link_warning.not_https", note = linkWarningNote("el enlace no usa https"))
    val ipAddress = PhraseKey("notice.link_warning.ip_address", note = linkWarningNote("el enlace usa una dirección IP en lugar de un nombre de sitio"))
    val punycode = PhraseKey("notice.link_warning.punycode", note = linkWarningNote("el nombre del sitio usa caracteres de otro alfabeto que pueden imitar a otro sitio"))
    val userInfo = PhraseKey(
        "notice.link_warning.user_info",
        note = linkWarningNote("el enlace pone otra dirección antes de una arroba para esconder el sitio real; la arroba entre comillas se conserva"),
    )
    val unusualPort = PhraseKey("notice.link_warning.unusual_port", note = linkWarningNote("el enlace usa un puerto de red poco común"))
    val embeddedDomain = PhraseKey(
        "notice.link_warning.embedded_domain",
        note = linkWarningNote("el nombre del sitio incluye otro dominio delante del real. %1\$s es ese otro dominio, por ejemplo «paypal.com»"),
    )
    val lookalikeBrand = PhraseKey(
        "notice.link_warning.lookalike_brand",
        note = linkWarningNote("el nombre del sitio se parece al de una marca conocida. %1\$s es el nombre de la marca, por ejemplo «PayPal»"),
    )

    internal val all: List<PhraseKey> = listOf(notHttps, ipAddress, punycode, userInfo, unusualPort, embeddedDomain, lookalikeBrand)

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        notHttps.id to "sensescan_open_link_warning_not_https",
        ipAddress.id to "sensescan_open_link_warning_ip_address",
        punycode.id to "sensescan_open_link_warning_punycode",
        userInfo.id to "sensescan_open_link_warning_user_info",
        unusualPort.id to "sensescan_open_link_warning_unusual_port",
        embeddedDomain.id to "sensescan_open_link_warning_embedded_domain",
        lookalikeBrand.id to "sensescan_open_link_warning_lookalike_brand",
    )
}

private fun linkWarningNote(reason: String): String =
    "Advertencia de un enlace que parece riesgoso, porque $reason. Se dice en la frase del resultado, " +
        "aparece en los detalles y en el diálogo para abrir el enlace."
