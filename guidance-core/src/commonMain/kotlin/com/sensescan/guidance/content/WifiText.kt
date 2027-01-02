package com.sensescan.guidance.content

/**
 * Parses a `WIFI:...;;` text payload (the QR encoding for a Wi-Fi network) into a
 * [ScannedContent.Wifi], or null when it carries no usable network name. Never throws on
 * malformed or attacker-controlled text. The password itself is deliberately not read
 * here -- see [wifiPasswordOf] for the one place it is ever extracted.
 */
fun parseWifiContent(text: String): ScannedContent.Wifi? {
    val body = text.substringAfter(':', missingDelimiterValue = text)
    val ssid = capped(fieldValue(body, "S")?.let(::unescapeToken)) ?: return null
    val security = wifiSecurityOf(fieldValue(body, "T"))
    val hasPassword = fieldValue(body, "P")?.let(::unescapeToken)?.isNotEmpty() == true &&
        security != ScannedContent.WifiSecurity.OPEN
    return ScannedContent.Wifi(ssid = ssid, security = security, hasPassword = hasPassword)
}

/**
 * The password from a `WIFI:...;;` text, unescaped, or null when there is none. This is
 * the only place a Wi-Fi password is ever read out of a scanned code's text: no mapping,
 * screen or speech path may call it (see the feature's scope note on never speaking a
 * Wi-Fi password). It exists purely for an explicit "Connect" action to hand the raw
 * password straight to the system's own network dialog.
 */
fun wifiPasswordOf(text: String): String? {
    val body = text.substringAfter(':', missingDelimiterValue = text)
    return fieldValue(body, "P")?.let(::unescapeToken)?.takeIf { it.isNotEmpty() }
}

/**
 * Whether a `WIFI:...;;` text says its network is hidden (`H:true`). The system only finds
 * a hidden network when it is told to look for it by name.
 */
fun wifiIsHidden(text: String): Boolean {
    val body = text.substringAfter(':', missingDelimiterValue = text)
    return fieldValue(body, "H")?.let(::unescapeToken)?.trim().equals("true", ignoreCase = true)
}

/**
 * What `:ui-android`'s "Connect" action should do for a scanned Wi-Fi network:
 * [SUGGEST_OPEN] and [SUGGEST_WPA] mean it is safe to build a
 * `WifiNetworkSuggestion` and let the system's own add-network dialog offer it;
 * [OPEN_SETTINGS] means fall back to plain Wi-Fi settings and let the user pick the
 * network (and enter its password, if any) there instead.
 */
enum class WifiJoinPlan { SUGGEST_OPEN, SUGGEST_WPA, OPEN_SETTINGS }

/**
 * The critical rule behind [WifiJoinPlan]: a suggestion is built only for the two cases
 * that are genuinely safe --
 * ([security] is [ScannedContent.WifiSecurity.OPEN] and [hasPassword] is false) or
 * ([security] is [ScannedContent.WifiSecurity.WPA] and [passwordPresent] is true).
 * Everything else -- WPA with no password actually extracted, WEP, [UNKNOWN][ScannedContent.WifiSecurity.UNKNOWN],
 * or a security/password combination that does not match either safe case -- falls
 * back to [WifiJoinPlan.OPEN_SETTINGS] rather than building a suggestion that lies
 * about the network's security. This is the fix for the bug where a WPA network whose
 * password could not be read out of the raw text (`wifiPasswordOf` returning null) was
 * still offered to the system as if it were open, because only [security] was checked
 * and the missing password silently left the suggestion's `Builder` unconfigured.
 *
 * [passwordPresent] is deliberately the only password-related input: the password
 * itself is never passed to this function, so it can never be read, logged or
 * leaked from here -- only whether [wifiPasswordOf] managed to extract one.
 */
fun wifiJoinPlan(
    security: ScannedContent.WifiSecurity,
    hasPassword: Boolean,
    passwordPresent: Boolean,
): WifiJoinPlan = when {
    security == ScannedContent.WifiSecurity.OPEN && !hasPassword -> WifiJoinPlan.SUGGEST_OPEN
    security == ScannedContent.WifiSecurity.WPA && passwordPresent -> WifiJoinPlan.SUGGEST_WPA
    else -> WifiJoinPlan.OPEN_SETTINGS
}

/** Maps a WIFI `T:` field's raw (still-escaped) text to a [ScannedContent.WifiSecurity]. */
internal fun wifiSecurityOf(rawType: String?): ScannedContent.WifiSecurity {
    val type = rawType?.let(::unescapeToken)?.trim().orEmpty()
    return when {
        type.isEmpty() || type.equals("nopass", ignoreCase = true) -> ScannedContent.WifiSecurity.OPEN

        type.equals("WEP", ignoreCase = true) -> ScannedContent.WifiSecurity.WEP

        type.equals("WPA", ignoreCase = true) ||
            type.equals("WPA2", ignoreCase = true) ||
            type.equals("WPA3", ignoreCase = true) -> ScannedContent.WifiSecurity.WPA

        else -> ScannedContent.WifiSecurity.UNKNOWN
    }
}
