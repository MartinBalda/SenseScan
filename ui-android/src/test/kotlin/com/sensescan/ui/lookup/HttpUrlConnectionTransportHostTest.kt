package com.sensescan.ui.lookup

import java.net.URL
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpUrlConnectionTransportHostTest {

    @Test
    fun `the four sister databases over https are accepted`() {
        listOf(
            "https://world.openfoodfacts.org/api/v2/product/1",
            "https://world.openbeautyfacts.org/api/v2/product/1",
            "https://world.openpetfoodfacts.org/api/v2/product/1",
            "https://world.openproductsfacts.org/api/v2/product/1",
        ).forEach { assertTrue(it, HttpUrlConnectionTransport.isFamilyHost(URL(it))) }
    }

    @Test
    fun `plain http, other hosts and look-alike hosts are refused`() {
        listOf(
            "http://world.openproductsfacts.org/api/v2/product/1",
            "https://example.com/api/v2/product/1",
            "https://world.openfoodfacts.org.example.com/api/v2/product/1",
        ).forEach { assertFalse(it, HttpUrlConnectionTransport.isFamilyHost(URL(it))) }
    }
}
