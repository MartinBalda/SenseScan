package com.sensescan.guidance.content

import java.io.IOException
import java.io.InputStream
import java.net.IDN

/** Where the vendored list lives, resolved relative to this file's own package. */
private const val RESOURCE_NAME = "public_suffix_list.dat"

internal actual fun loadBundledPslRules(): PslRules =
    loadRules { PslRulesHost::class.java.getResourceAsStream(RESOURCE_NAME) }

/**
 * Exists only to anchor [loadBundledPslRules]' class-loader lookup to this file's own
 * package: [Class.getResourceAsStream] with a name that has no leading `/` resolves
 * relative to the class's own package, which is exactly where the vendored resource
 * sits (`com/sensescan/guidance/content/public_suffix_list.dat`) -- and works
 * identically from a JVM unit test and from the packaged APK.
 */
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
    } catch (error: IllegalArgumentException) {
        null
    }
