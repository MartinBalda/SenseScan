package com.sensescan.guidance.result.lookup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Reading the lookup services' JSON answers. One reading
 * on every platform: a value only counts when it has the expected JSON type, so a JSON null is
 * never the text "null" and a quoted "true" is never a boolean.
 */

/** [body] as a JSON object, or null when it is not valid JSON or not an object. */
internal fun jsonObjectOrNull(body: String): JsonObject? = try {
    Json.parseToJsonElement(body) as? JsonObject
} catch (_: IllegalArgumentException) {
    // kotlinx.serialization's SerializationException is an IllegalArgumentException.
    null
}

/** The text of a JSON string, exactly as sent; null for any other type. */
internal fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A JSON number, or a string holding one, truncated to a whole number; null for anything else. */
internal fun JsonElement?.wholeNumberOrNull(): Int? {
    val primitive = this as? JsonPrimitive ?: return null
    if (!primitive.isString && primitive.content in NON_NUMBER_LITERALS) return null
    return primitive.content.trim().toDoubleOrNull()?.toInt()
}

/** A JSON number as a whole number; null for a string or anything else. */
internal fun JsonElement?.longOrNull(): Long? {
    val primitive = (this as? JsonPrimitive)?.takeIf { !it.isString } ?: return null
    return primitive.content.toLongOrNull() ?: primitive.content.toDoubleOrNull()?.toLong()
}

/** A JSON `true` or `false`; null for a string such as "true", a number or anything else. */
internal fun JsonElement?.booleanOrNull(): Boolean? = when ((this as? JsonPrimitive)?.takeIf { !it.isString }?.content) {
    "true" -> true
    "false" -> false
    else -> null
}

private val NON_NUMBER_LITERALS = setOf("true", "false", "null")
