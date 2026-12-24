package com.sensescan.guidance.result.lookup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The Open Food Facts request and its response reading,
// moved from :ui-android's ProductLookupParsingTest so the iOS simulator runs them too.
class OpenFoodFactsTest {

    @Test
    fun `productLookupUrl builds the exact request for a valid barcode`() {
        assertEquals(
            "https://world.openfoodfacts.org/api/v2/product/7790895000997" +
                "?product_type=all&fields=code,product_name,product_name_es,brands,quantity,product_type,status,status_verbose",
            productLookupUrl("7790895000997"),
        )
    }

    @Test
    fun `productLookupUrl refuses an invalid barcode outright with no request built`() {
        assertNull(productLookupUrl("123"))
        assertNull(productLookupUrl("not-a-barcode"))
        assertNull(productLookupUrl("1234567A"))
    }

    @Test
    fun `the request asks the whole Open Food Facts family and the product type`() {
        val url = productLookupUrl("7790895000997")
        assertTrue(url != null && "product_type=all" in url && ",product_type," in url, "got $url")
    }

    @Test
    fun `a full found response yields name and brand and quantity`() {
        val body = """{"code":"7790895000997","product":{"product_name":"coca cola","brands":"Coca-Cola","quantity":"2,25 L"},"status":1,"status_verbose":"product found"}"""
        assertEquals(ProductLookupResult.Found(name = "coca cola", brand = "Coca-Cola", quantity = "2,25 L"), parse(body))
    }

    @Test
    fun `a found response with only a name has no brand or quantity`() {
        assertEquals(
            ProductLookupResult.Found(name = "Sparkling Water", brand = null, quantity = null),
            parse("""{"product":{"product_name":"Sparkling Water"},"status":1}"""),
        )
    }

    @Test
    fun `a found response with only a brand has no name or quantity`() {
        assertEquals(
            ProductLookupResult.Found(name = null, brand = "GenericCo", quantity = null),
            parse("""{"product":{"brands":"GenericCo"},"status":1}"""),
        )
    }

    @Test
    fun `only the first brand of a comma separated brands list is kept`() {
        assertEquals(
            ProductLookupResult.Found(name = "Diet Cola", brand = "Coca-Cola", quantity = null),
            parse("""{"product":{"product_name":"Diet Cola","brands":" ,Coca-Cola,The Coca-Cola Company"},"status":1}"""),
        )
    }

    @Test
    fun `the localized name is preferred when asked and present`() {
        val body = """{"product":{"product_name":"coca cola","product_name_es":"Coca Cola Original"},"status":1}"""
        assertEquals("Coca Cola Original", (parse(body, preferLocalizedName = true) as ProductLookupResult.Found).name)
        assertEquals("coca cola", (parse(body, preferLocalizedName = false) as ProductLookupResult.Found).name)
    }

    @Test
    fun `a blank localized name falls back to the plain name`() {
        val body = """{"product":{"product_name":"coca cola","product_name_es":"   "},"status":1}"""
        assertEquals("coca cola", (parse(body, preferLocalizedName = true) as ProductLookupResult.Found).name)
    }

    @Test
    fun `a found status with only a quantity or an empty record is a Found without a name`() {
        assertEquals(ProductLookupResult.Found(null, null, "500 ml"), parse("""{"product":{"quantity":"500 ml"},"status":1}"""))
        assertEquals(ProductLookupResult.Found(null, null, null), parse("""{"product":{"code":"7790895000997"},"status":1}"""))
        assertEquals(
            ProductLookupResult.Found(null, null, null),
            parse("""{"product":{"product_name":" ","product_name_es":""},"status":1}""", preferLocalizedName = true),
        )
    }

    @Test
    fun `a JSON null or a value that is not text is no value`() {
        assertEquals(
            ProductLookupResult.Found(null, null, null),
            parse("""{"product":{"product_name":null,"brands":null,"quantity":500},"status":1}"""),
        )
    }

    @Test
    fun `a found status with no product object is not found`() {
        assertEquals(ProductLookupResult.NotFound, parse("""{"status":1}"""))
        assertEquals(ProductLookupResult.NotFound, parse("""{"status":1,"product":"x"}"""))
    }

    @Test
    fun `status 0 in an HTTP 200 body is not found`() {
        assertEquals(ProductLookupResult.NotFound, parse("""{"code":"9999999999993","status":0,"status_verbose":"no code or invalid code"}"""))
    }

    @Test
    fun `a status written as text or as a decimal number is read as its whole number`() {
        assertEquals(ProductLookupResult.NotFound, parse("""{"status":"0"}"""))
        assertEquals(ProductLookupResult.NotFound, parse("""{"status":0.0}"""))
    }

    @Test
    fun `an HTTP 404 is not found`() {
        assertEquals(ProductLookupResult.NotFound, parseProductLookupResponse(404, "", preferLocalizedName = false))
    }

    @Test
    fun `any other failing status is the service not answering`() {
        listOf(500, 503, 429, 400, 302).forEach { status ->
            assertEquals(ProductLookupResult.ServiceUnavailable, parseProductLookupResponse(status, "", preferLocalizedName = false), "$status")
        }
    }

    @Test
    fun `a malformed body or one with no recognizable status is the service not answering`() {
        listOf("{not json at all", "", "[]", "\"text\"", """{"code":"123"}""", """{"status":true}""", """{"status":2}""")
            .forEach { body -> assertEquals(ProductLookupResult.ServiceUnavailable, parse(body), body) }
    }

    @Test
    fun `each product_type value is read as its type and anything else as food`() {
        mapOf(
            "food" to ProductType.FOOD,
            "beauty" to ProductType.BEAUTY,
            "petfood" to ProductType.PET_FOOD,
            "product" to ProductType.PRODUCT,
            "gadget" to ProductType.FOOD,
        ).forEach { (value, expected) ->
            val found = parse("""{"product":{"product_name":"X","product_type":"$value"},"status":1}""") as ProductLookupResult.Found
            assertEquals(expected, found.productType, value)
        }
        assertEquals(ProductType.FOOD, (parse("""{"product":{"product_name":"X"},"status":1}""") as ProductLookupResult.Found).productType)
    }

    private fun parse(body: String, preferLocalizedName: Boolean = false): ProductLookupResult =
        parseProductLookupResponse(200, body, preferLocalizedName)
}
