@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.sensescan.guidance.content

import platform.Foundation.NSString
import platform.Foundation.precomposedStringWithCompatibilityMapping

/**
 * The rules of `public_suffix_list.dat`, compiled into the iOS binary as [BUNDLED_PSL_TEXT] by the
 * `generatePslSource` Gradle task, so tests and apps need no bundle resource.
 */
internal actual fun loadBundledPslRules(): PslRules = pslRulesOf(BUNDLED_PSL_TEXT.lineSequence())

/**
 * An approximation of IDNA 2003 `ToASCII`: lowercase and NFKC stand in for nameprep (which also
 * maps a few more characters and prohibits some), then [punycodeOrNull] with the `xn--` prefix,
 * with the 63-character label limit and the rejection of a non-ASCII label that already carries
 * the prefix, as the JDK does.
 */
internal actual fun idnToAsciiOrNull(label: String): String? {
    if (label.all { it.code < 0x80 }) return label.takeIf { it.length <= 63 }
    if (label.startsWith("xn--", ignoreCase = true)) return null
    @Suppress("CAST_NEVER_SUCCEEDS")
    val prepared = (label.lowercase() as NSString).precomposedStringWithCompatibilityMapping
    if (prepared.all { it.code < 0x80 }) return prepared.takeIf { it.length <= 63 }
    val encoded = "xn--" + (punycodeOrNull(prepared) ?: return null)
    return encoded.takeIf { it.length <= 63 }
}
