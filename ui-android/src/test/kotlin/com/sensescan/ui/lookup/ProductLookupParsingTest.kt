package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.isLookupableBarcode
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [isLookupableBarcode], [productLookupUrl] and [parseProductLookupResponse]: pure
 * functions, no network -- exactly the digits/URL/JSON contract the client
 * (`ProductLookupClientTest`) is built on top of. Robolectric only because
 * [parseProductLookupResponse] uses `org.json`, which throws "Stub!" under a plain JVM
 * unit test; Robolectric swaps in the real implementation (see this feature's own
 * scope note on `org.json`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProductLookupParsingTest {

    // -- isLookupableBarcode / productLookupUrl ------------------------------------

    @Test
    fun `EAN-8, UPC-A, EAN-13 and a 14-digit GTIN are lookupable`() {
        assertTrue(isLookupableBarcode("12345678"))
        assertTrue(isLookupableBarcode("123456789012"))
        assertTrue(isLookupableBarcode("1234567890123"))
        assertTrue(isLookupableBarcode("12345678901234"))
    }

    @Test
    fun `a length OFF never assigns is never lookupable`() {
        assertTrue(!isLookupableBarcode("1234567"))
        assertTrue(!isLookupableBarcode("123456789"))
        assertTrue(!isLookupableBarcode(""))
    }

    @Test
    fun `non-digit content is never lookupable even at a valid length`() {
        assertTrue(!isLookupableBarcode("1234567A"))
    }

    @Test
    fun `productLookupUrl builds the exact request for a valid barcode`() {
        val url = productLookupUrl("7790895000997")
        assertEquals(
            "https://world.openfoodfacts.org/api/v2/product/7790895000997" +
                "?product_type=all&fields=code,product_name,product_name_es,brands,quantity,product_type,status,status_verbose",
            url,
        )
    }

    @Test
    fun `productLookupUrl is always https`() {
        val url = productLookupUrl("7790895000997")
        assertTrue(url != null && url.startsWith("https://"), "expected an https URL, got $url")
    }

    @Test
    fun `productLookupUrl refuses an invalid barcode outright, no request built`() {
        assertNull(productLookupUrl("123"))
        assertNull(productLookupUrl("not-a-barcode"))
    }

    // -- parseProductLookupResponse: found -------------------------------------------

    @Test
    fun `a full found response yields name, brand and quantity`() {
        val body = """{"code":"7790895000997","product":{"product_name":"coca cola","brands":"Coca-Cola","quantity":"2,25 L"},"status":1,"status_verbose":"product found"}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.Found(name = "coca cola", brand = "Coca-Cola", quantity = "2,25 L"), result)
    }

    @Test
    fun `a found response with only a name has a null brand and quantity`() {
        val body = """{"product":{"product_name":"Sparkling Water"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.Found(name = "Sparkling Water", brand = null, quantity = null), result)
    }

    @Test
    fun `a found response with only a brand has a null name and quantity`() {
        val body = """{"product":{"brands":"GenericCo"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.Found(name = null, brand = "GenericCo", quantity = null), result)
    }

    @Test
    fun `only the first brand of a comma-separated brands list is kept`() {
        val body = """{"product":{"product_name":"Diet Cola","brands":"Coca-Cola,The Coca-Cola Company"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.Found(name = "Diet Cola", brand = "Coca-Cola", quantity = null), result)
    }

    @Test
    fun `preferLocalizedName true prefers product_name_es when present and non-blank`() {
        val body = """{"product":{"product_name":"coca cola","product_name_es":"Coca Cola Original","brands":"Coca-Cola"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = true)
        assertEquals(ProductLookupResult.Found(name = "Coca Cola Original", brand = "Coca-Cola", quantity = null), result)
    }

    @Test
    fun `preferLocalizedName true falls back to product_name when product_name_es is blank`() {
        val body = """{"product":{"product_name":"coca cola","product_name_es":"   ","brands":"Coca-Cola"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = true)
        assertEquals(ProductLookupResult.Found(name = "coca cola", brand = "Coca-Cola", quantity = null), result)
    }

    @Test
    fun `preferLocalizedName false ignores product_name_es even when present`() {
        val body = """{"product":{"product_name":"coca cola","product_name_es":"Coca Cola Original","brands":"Coca-Cola"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.Found(name = "coca cola", brand = "Coca-Cola", quantity = null), result)
    }

    @Test
    fun `a found status with only a quantity is a Found without a name, not a not found`() {
        val body = """{"product":{"quantity":"500 ml"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.Found(name = null, brand = null, quantity = "500 ml"), result)
    }

    @Test
    fun `a found status with an empty product record is still a Found without a name`() {
        val body = """{"product":{"code":"7790895000997"},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.Found(name = null, brand = null, quantity = null), result)
    }

    @Test
    fun `a found status with blank names and no brand is a Found without a name`() {
        val body = """{"product":{"product_name":" ","product_name_es":""},"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = true)
        assertEquals(ProductLookupResult.Found(name = null, brand = null, quantity = null), result)
    }

    @Test
    fun `a found status with no product object at all is not found, there is no record to speak of`() {
        val body = """{"status":1}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.NotFound, result)
    }

    // -- parseProductLookupResponse: not found ---------------------------------------

    @Test
    fun `status 0 in an HTTP 200 body is not found -- the documented Open Food Facts shape`() {
        val body = """{"code":"9999999999993","status":0,"status_verbose":"no code or invalid code"}"""
        val result = parseProductLookupResponse(200, body, preferLocalizedName = false)
        assertEquals(ProductLookupResult.NotFound, result)
    }

    @Test
    fun `an HTTP 404 is treated as not found defensively too`() {
        val result = parseProductLookupResponse(404, "", preferLocalizedName = false)
        assertEquals(ProductLookupResult.NotFound, result)
    }

    // -- parseProductLookupResponse: no connection -----------------------------------

    @Test
    fun `an HTTP 500 is the service not answering, not a fabricated answer`() {
        val result = parseProductLookupResponse(500, "Internal Server Error", preferLocalizedName = false)
        assertEquals(ProductLookupResult.ServiceUnavailable, result)
    }

    @Test
    fun `an HTTP 503 is the service not answering`() {
        val result = parseProductLookupResponse(503, "", preferLocalizedName = false)
        assertEquals(ProductLookupResult.ServiceUnavailable, result)
    }

    @Test
    fun `malformed JSON on an HTTP 200 is the service not answering, never a fabricated Found or NotFound`() {
        val result = parseProductLookupResponse(200, "{not json at all", preferLocalizedName = false)
        assertEquals(ProductLookupResult.ServiceUnavailable, result)
    }

    @Test
    fun `a 200 body with no recognizable status field is the service not answering`() {
        val result = parseProductLookupResponse(200, """{"code":"123"}""", preferLocalizedName = false)
        assertEquals(ProductLookupResult.ServiceUnavailable, result)
    }

    // -- product_type -----------------------------------------------------------------

    @Test
    fun `the request asks the whole Open Food Facts family and the product type`() {
        val url = productLookupUrl("7790895000997")
        assertTrue(url != null && "product_type=all" in url && ",product_type," in url, "got $url")
    }

    @Test
    fun `each product_type value is parsed into its type`() {
        mapOf(
            "food" to ProductType.FOOD,
            "beauty" to ProductType.BEAUTY,
            "petfood" to ProductType.PET_FOOD,
            "product" to ProductType.PRODUCT,
        ).forEach { (value, expected) ->
            val body = """{"product":{"product_name":"X","product_type":"$value"},"status":1}"""
            val result = parseProductLookupResponse(200, body, preferLocalizedName = false) as ProductLookupResult.Found
            assertEquals(expected, result.productType, value)
        }
    }

    @Test
    fun `a missing or unknown product_type reads as food`() {
        listOf("""{"product":{"product_name":"X"},"status":1}""", """{"product":{"product_name":"X","product_type":"gadget"},"status":1}""")
            .forEach { body ->
                val result = parseProductLookupResponse(200, body, preferLocalizedName = false) as ProductLookupResult.Found
                assertEquals(ProductType.FOOD, result.productType)
            }
    }

    // -- productLookupUserAgent -------------------------------------------------------

    @Test
    fun `the user agent names the app and its version, per Open Food Facts' guidance`() {
        assertEquals("SenseScan/1.0 (Android; +https://github.com/MartinBalda/sensescan-privacy)", productLookupUserAgent("1.0"))
    }

    @Test
    fun `a missing version name still yields a descriptive user agent, never blank`() {
        assertEquals("SenseScan/unknown (Android; +https://github.com/MartinBalda/sensescan-privacy)", productLookupUserAgent(null))
    }
}
