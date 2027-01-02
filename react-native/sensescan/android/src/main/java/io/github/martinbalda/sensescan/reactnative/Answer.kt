package io.github.martinbalda.sensescan.reactnative

import com.sensescan.ui.ScanOutcome

/** What JavaScript receives, the same on Android and iPhone: see `NativeOutcome` in NativeSenseScan.ts. */
internal fun ScanOutcome.toAnswer(): Map<String, Any> = when (this) {
    is ScanOutcome.Used -> buildMap {
        put("type", "used")
        put("value", result.value)
        put("format", result.formatName)
        result.description?.let { put("description", it) }
        put("warnings", result.warnings.map { mapOf("kind" to camelCase(it.kind.name), "message" to it.message) })
    }

    ScanOutcome.ReadNotUsed -> mapOf("type" to "readNotUsed")

    ScanOutcome.Cancelled -> mapOf("type" to "cancelled")

    is ScanOutcome.Error -> mapOf("type" to "error", "reason" to camelCase(reason.name), "message" to message)
}

/** `NOT_HTTPS` as `notHttps`, the way JavaScript and SenseScan for iPhone write it. */
private fun camelCase(name: String): String =
    name.lowercase().split('_').reduce { all, word -> all + word.replaceFirstChar(Char::uppercaseChar) }
