package com.sensescan.ui.lookup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [ProductLookupResult.Found] is a record the database has for the code. Every field may be
 * missing, the name included: the database can hold a product without saying what it is, and
 * that is told apart from a code it has never heard of ([ProductLookupResult.NotFound]).
 */
class ProductLookupResultTest {

    @Test
    fun `Found accepts a name with no brand or quantity`() {
        ProductLookupResult.Found(name = "Coca-Cola", brand = null, quantity = null)
    }

    @Test
    fun `Found accepts a brand with no name or quantity`() {
        ProductLookupResult.Found(name = null, brand = "Coca-Cola", quantity = null)
    }

    @Test
    fun `Found accepts a quantity alone`() {
        assertEquals("2.25 L", ProductLookupResult.Found(name = null, brand = null, quantity = "2.25 L").quantity)
    }

    @Test
    fun `Found accepts a record with nothing in it`() {
        assertNull(ProductLookupResult.Found(name = null, brand = null, quantity = null).name)
    }
}
