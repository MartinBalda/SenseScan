package com.sensescan.guidance.wording

/*
 * The placeholders SenseScan's announced wording uses, in Android's own syntax: `%1$s`, `%2$d`
 * and the literal `%%`. Those are the only specifiers in the `values` and `values-es` strings of
 * `:ui-android` and `:feedback-android` (counted: `%1$s`..`%3$s`, `%1$d`, `%2$d`,
 * `%%`). Android formats them with `String.format(resourcesLocale, text, args)`; for these
 * specifiers the result does not depend on the locale for English and Spanish, and this
 * formatter gives the same characters (see `PositionalFormatJvmTest`). Anything else, such as a
 * non-positional `%s`, a width or a lone `%`, is rejected so it cannot slip into the catalog.
 */

/**
 * Fills [template]'s positional placeholders from [args], as `java.lang.String.format` does:
 * `%n$s` prints `toString()` (or `null`), `%n$d` prints an integer (or `null`), `%%` prints `%`.
 * Unused arguments are ignored, as Android ignores them in a plural's "one" form.
 *
 * @throws IllegalArgumentException for an unsupported specifier, a missing argument, or `%d`
 *   given something other than an integer.
 */
internal fun formatPositional(template: String, args: Array<out Any?>): String = buildString {
    parse(template, onText = { append(it) }) { index, conversion ->
        require(index <= args.size) { "\"$template\" needs argument $index but got ${args.size}" }
        val value = args[index - 1]
        if (conversion == 'd') {
            require(value == null || value is Int || value is Long || value is Short || value is Byte) {
                "\"$template\" formats argument $index with %d, which needs an integer, not $value"
            }
        }
        append(value.toString())
    }
}

/**
 * The placeholders [template] uses, as argument index to conversion (`s` or `d`).
 *
 * @throws IllegalArgumentException for an unsupported specifier, or one index used with two
 *   conversions.
 */
internal fun placeholdersOf(template: String): Map<Int, Char> {
    val placeholders = mutableMapOf<Int, Char>()
    parse(template, onText = {}) { index, conversion ->
        val previous = placeholders.put(index, conversion)
        require(previous == null || previous == conversion) {
            "\"$template\" uses argument $index as both %$previous and %$conversion"
        }
    }
    return placeholders.entries.sortedBy { it.key }.associate { it.key to it.value }
}

private fun parse(template: String, onText: (CharSequence) -> Unit, onPlaceholder: (index: Int, conversion: Char) -> Unit) {
    var start = 0
    var i = template.indexOf('%')
    while (i >= 0) {
        onText(template.subSequence(start, i))
        val next = template.getOrNull(i + 1)
        if (next == '%') {
            onText("%")
            start = i + 2
        } else {
            var end = i + 1
            while (end < template.length && template[end] in '0'..'9') end++
            val digits = template.substring(i + 1, end)
            val conversion = template.getOrNull(end + 1)
            require(
                digits.isNotEmpty() && digits[0] != '0' && template.getOrNull(end) == '$' &&
                    (conversion == 's' || conversion == 'd'),
            ) { "\"$template\" has an unsupported specifier at ${i}: only %n\$s, %n\$d and %% are allowed" }
            onPlaceholder(digits.toInt(), conversion!!)
            start = end + 2
        }
        i = template.indexOf('%', start)
    }
    onText(template.subSequence(start, template.length))
}
