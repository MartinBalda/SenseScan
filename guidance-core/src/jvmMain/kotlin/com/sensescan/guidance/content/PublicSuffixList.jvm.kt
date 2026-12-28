package com.sensescan.guidance.content

import java.io.IOException
import java.io.InputStream
import java.net.IDN

/** Where the vendored list lives, from the root: R8 moves our classes to other packages, not this file. */
internal const val PSL_RESOURCE = "/com/sensescan/guidance/content/public_suffix_list.dat"

internal actual fun loadBundledPslRules(): PslRules =
    loadRules { PslRulesHost::class.java.getResourceAsStream(PSL_RESOURCE) }

/** Its class loader opens the list, the same in a JVM unit test and in the packaged APK. */
private object PslRulesHost

/**
 * Parses the Public Suffix List text [resourceStream] supplies with [pslRulesOf], or the
 * "resource missing/unreadable" fallback ([EMPTY_UNLOADED_RULES]) when [resourceStream]
 * itself returns null or reading it throws. Exposed (internal, not private) so a test can
 * inject a loader that returns null or a throwing [InputStream], the only way to
 * exercise the missing-resource path without touching the real vendored file.
 */
internal fun loadRules(resourceStream: () -> InputStream?): PslRules {
    val stream = try {
        resourceStream()
    } catch (error: IOException) {
        null
    } catch (error: SecurityException) {
        null
    } ?: return EMPTY_UNLOADED_RULES

    return try {
        stream.bufferedReader(Charsets.UTF_8).useLines { lines -> pslRulesOf(lines) }
    } catch (error: IOException) {
        EMPTY_UNLOADED_RULES
    }
}

/** The JVM side of [idnToAsciiOrNull]: [IDN.toASCII] with [IDN.ALLOW_UNASSIGNED], null where it throws. */
internal actual fun idnToAsciiOrNull(label: String): String? =
    try {
        IDN.toASCII(label, IDN.ALLOW_UNASSIGNED)
    } catch (error: RuntimeException) {
        // The documented IllegalArgumentException, or the plain one Java 21 has for a very long name.
        null
    }
