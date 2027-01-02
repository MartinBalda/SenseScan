package com.sensescan.guidance.content

private const val BASE = 36
private const val T_MIN = 1
private const val T_MAX = 26
private const val SKEW = 38
private const val DAMP = 700
private const val INITIAL_BIAS = 72
private const val INITIAL_N = 0x80

/**
 * [label] encoded with Punycode (RFC 3492), without the `xn--` prefix and without any IDNA
 * mapping (the caller lowercases and normalises first), or null when [label] holds a lone
 * surrogate or the encoding would overflow.
 */
internal fun punycodeOrNull(label: String): String? {
    val codePoints = codePointsOrNull(label) ?: return null
    val output = StringBuilder()
    for (codePoint in codePoints) if (codePoint < INITIAL_N) output.append(codePoint.toChar())
    val basicCount = output.length
    if (basicCount > 0) output.append('-')

    var n = INITIAL_N
    var delta = 0
    var bias = INITIAL_BIAS
    var handled = basicCount
    while (handled < codePoints.size) {
        val next = codePoints.filter { it >= n }.min()
        if (next - n > (Int.MAX_VALUE - delta) / (handled + 1)) return null
        delta += (next - n) * (handled + 1)
        n = next
        for (codePoint in codePoints) {
            if (codePoint < n) {
                delta++
                if (delta == 0) return null
            }
            if (codePoint == n) {
                var q = delta
                var k = BASE
                while (true) {
                    val t = when {
                        k <= bias -> T_MIN
                        k >= bias + T_MAX -> T_MAX
                        else -> k - bias
                    }
                    if (q < t) break
                    output.append(punycodeDigit(t + (q - t) % (BASE - t)))
                    q = (q - t) / (BASE - t)
                    k += BASE
                }
                output.append(punycodeDigit(q))
                bias = adaptBias(delta, handled + 1, firstTime = handled == basicCount)
                delta = 0
                handled++
            }
        }
        delta++
        n++
    }
    return output.toString()
}

/** The code points of [text], or null when it holds a lone surrogate. */
private fun codePointsOrNull(text: String): IntArray? {
    val result = ArrayList<Int>(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> {
                result.add(0x10000 + ((c.code - 0xD800) shl 10) + (text[i + 1].code - 0xDC00))
                i += 2
            }

            c.isSurrogate() -> return null

            else -> {
                result.add(c.code)
                i++
            }
        }
    }
    return result.toIntArray()
}

private fun punycodeDigit(digit: Int): Char = if (digit < 26) 'a' + digit else '0' + (digit - 26)

private fun adaptBias(delta: Int, pointCount: Int, firstTime: Boolean): Int {
    var d = if (firstTime) delta / DAMP else delta / 2
    d += d / pointCount
    var k = 0
    while (d > ((BASE - T_MIN) * T_MAX) / 2) {
        d /= BASE - T_MIN
        k += BASE
    }
    return k + (BASE - T_MIN + 1) * d / (d + SKEW)
}
