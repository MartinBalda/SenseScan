package com.sensescan.guidance.result.lookup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

// The lookup responses are read in the core with the
// kotlinx-serialization JSON tree, on the JVM and on iOS alike.
class JsonTreeTest {

    @Test
    fun `the core reads a lookup shaped response as a JSON tree`() {
        val tree = Json.parseToJsonElement(
            """{"status":1,"product":{"product_name":"Café molido","brands":null},"tags":["a","b"]}""",
        ).jsonObject

        assertEquals(1, tree.getValue("status").jsonPrimitive.int)
        val product = tree.getValue("product").jsonObject
        assertEquals("Café molido", product.getValue("product_name").jsonPrimitive.contentOrNull)
        assertNull(product.getValue("brands").jsonPrimitive.contentOrNull)
        assertEquals(2, tree.getValue("tags").jsonArray.size)
    }

    @Test
    fun `a malformed response is rejected`() {
        assertFailsWith<IllegalArgumentException> { Json.parseToJsonElement("""{"status":""") }
    }
}
