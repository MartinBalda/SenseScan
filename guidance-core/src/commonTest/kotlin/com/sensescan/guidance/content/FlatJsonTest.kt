package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FlatJsonTest {

    @Test
    fun `a unicode escape is exactly four ASCII hex digits`() {
        val parsed = assertNotNull(parseFlatJsonObject("""{"a":"\u00e9\u00E9"}"""))

        assertEquals(JsonScalar.Str("\u00e9\u00e9"), parsed["a"])
    }

    @Test
    fun `a unicode escape with a sign - a short run or non ASCII digits is rejected`() {
        listOf(
            """{"a":"\u-fff"}""",
            """{"a":"\u+fff"}""",
            """{"a":"\u00"}""",
            """{"a":"\u00g0"}""",
            """{"a":"\u""" + "\uFF10\uFF10\uFF10\uFF10" + "\"}",
            """{"a":"\u""" + "\uFF21\uFF21\uFF21\uFF21" + "\"}",
        ).forEach { assertNull(parseFlatJsonObject(it), it) }
    }
}
