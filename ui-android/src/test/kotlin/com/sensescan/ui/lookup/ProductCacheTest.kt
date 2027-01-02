package com.sensescan.ui.lookup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [ProductCache]: what is stored, how much, where, and what a damaged file does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProductCacheTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file = productCacheFile(context).also { it.deleteRecursively() }
    private val cola = ProductLookupResult.Found(name = "Coca Cola", brand = "Coca-Cola", quantity = "2,25 L")

    @Test
    fun `a stored product comes back with its day`() {
        val cache = ProductCache(file)
        cache.put("7790895000997", false, cola, 20_000)

        assertEquals(CachedProduct(cola, 20_000), cache.get("7790895000997", false))
    }

    @Test
    fun `a missing brand and quantity round trip as missing`() {
        val cache = ProductCache(file)
        val bare = ProductLookupResult.Found(name = "Yerba", brand = null, quantity = null)
        cache.put("7790001", false, bare, 5)

        assertEquals(bare, ProductCache(file).get("7790001", false)?.product)
    }

    @Test
    fun `a found product without a name round trips, with or without a brand and quantity`() {
        val cache = ProductCache(file)
        val quantityOnly = ProductLookupResult.Found(name = null, brand = null, quantity = "500 g")
        val empty = ProductLookupResult.Found(name = null, brand = null, quantity = null, productType = ProductType.PET_FOOD)
        cache.put("7790002", false, quantityOnly, 5)
        cache.put("7790003", false, empty, 5)

        assertEquals(quantityOnly, ProductCache(file).get("7790002", false)?.product)
        assertEquals(empty, ProductCache(file).get("7790003", false)?.product)
    }

    @Test
    fun `a new cache object reads what an earlier one wrote`() {
        ProductCache(file).put("7790895000997", true, cola, 20_000)

        assertEquals(cola, ProductCache(file).get("7790895000997", true)?.product)
    }

    @Test
    fun `entries are kept per name preference`() {
        val cache = ProductCache(file)
        val spanish = cola.copy(name = "Coca Cola Original")
        cache.put("7790895000997", false, cola, 1)
        assertNull(cache.get("7790895000997", true))

        cache.put("7790895000997", true, spanish, 2)
        assertEquals(cola, cache.get("7790895000997", false)?.product)
        assertEquals(spanish, cache.get("7790895000997", true)?.product)
    }

    @Test
    fun `storing the same key again replaces it and refreshes the day`() {
        val cache = ProductCache(file)
        cache.put("111", false, cola, 10)
        cache.put("111", false, cola.copy(quantity = "1 L"), 50)

        assertEquals(CachedProduct(cola.copy(quantity = "1 L"), 50), cache.get("111", false))
    }

    @Test
    fun `the cap evicts the smallest day first`() {
        val cache = ProductCache(file, maxEntries = 3)
        cache.put("a", false, cola, 10)
        cache.put("b", false, cola, 5)
        cache.put("c", false, cola, 30)
        cache.put("d", false, cola, 20)

        assertNull(cache.get("b", false), "the oldest day goes")
        assertNotNull(cache.get("a", false))
        assertNotNull(cache.get("c", false))
        assertNotNull(cache.get("d", false))
    }

    @Test
    fun `a refreshed entry survives the cap`() {
        val cache = ProductCache(file, maxEntries = 2)
        cache.put("a", false, cola, 1)
        cache.put("b", false, cola, 2)
        cache.put("a", false, cola, 9)
        cache.put("c", false, cola, 10)

        assertNull(cache.get("b", false))
        assertNotNull(cache.get("a", false))
    }

    @Test
    fun `the default cap is 500 entries`() {
        val cache = ProductCache(file)
        repeat(505) { cache.put("code$it", false, cola, it.toLong()) }

        val stored = JSONObject(file.readText()).getJSONArray("entries").length()
        assertEquals(500, stored)
        assertNull(cache.get("code0", false))
        assertNotNull(cache.get("code504", false))
    }

    @Test
    fun `a corrupt file reads as empty and is overwritten by the next put`() {
        file.writeText("{this is not json")
        val cache = ProductCache(file)

        assertNull(cache.get("111", false))
        cache.put("111", false, cola, 3)
        assertEquals(cola, cache.get("111", false)?.product)
    }

    @Test
    fun `a file with the wrong shape reads as empty`() {
        file.writeText("""{"v":1,"entries":[{"digits":"111"},{"nonsense":true}, 7]}""")

        assertNull(ProductCache(file).get("111", false))
    }

    @Test
    fun `an unreadable file never crashes`() {
        file.mkdirs() // a directory where the file should be
        val cache = ProductCache(file)

        assertNull(cache.get("111", false))
        cache.put("111", false, cola, 3) // must not throw
        file.deleteRecursively()
    }

    @Test
    fun `the file lives in no backup storage`() {
        assertEquals(context.noBackupFilesDir, productCacheFile(context).parentFile)
        ProductCache(file).put("111", false, cola, 3)
        assertTrue(file.exists())
    }

    @Test
    fun `the stored json holds only digits, name, brand, quantity, language and the day`() {
        ProductCache(file).put("7790895000997", true, cola, 20_000)

        val root = JSONObject(file.readText())
        assertEquals(setOf("v", "entries"), root.keys().asSequence().toSet())
        val entry = root.getJSONArray("entries").getJSONObject(0)
        assertEquals(setOf("digits", "local", "name", "brand", "quantity", "type", "day"), entry.keys().asSequence().toSet())
        assertTrue(entry.get("day") is Int || entry.get("day") is Long, "the day is a whole number")
        assertEquals(20_000L, entry.getLong("day"))
    }

    @Test
    fun `clear deletes the file and the products`() {
        val cache = ProductCache(file)
        cache.put("111", false, cola, 3)

        cache.clear()

        assertFalse(file.exists())
        assertNull(cache.get("111", false))
    }

    @Test
    fun `clear with nothing saved does nothing`() {
        ProductCache(File(file.parentFile, "absent.json")).clear()
    }

    @Test
    fun `a non-food product type round trips`() {
        val paper = ProductLookupResult.Found("Papel", null, null, ProductType.PRODUCT)
        ProductCache(file).put("3760044183738", false, paper, 7)

        assertEquals(ProductType.PRODUCT, (ProductCache(file).get("3760044183738", false)?.product as ProductLookupResult.Found).productType)
    }

    @Test
    fun `an entry saved before product types existed reads as food`() {
        file.writeText(
            """{"v":1,"entries":[{"digits":"7790895000997","local":false,"name":"Coca Cola","day":5}]}""",
        )

        assertEquals(ProductType.FOOD, (ProductCache(file).get("7790895000997", false)?.product as ProductLookupResult.Found).productType)
    }

    // -- one product, one entry, whichever GTIN form it was read in -------------------------

    @Test
    fun `an EAN-13 and its GTIN-14 are the same entry`() {
        val cache = ProductCache(file)
        cache.put("7790895000997", false, cola, 20_000)

        assertEquals(cola, cache.get("07790895000997", false)?.product)

        val newer = ProductLookupResult.Found(name = "Coca Cola Zero", brand = null, quantity = null)
        cache.put("07790895000997", false, newer, 20_001)
        assertEquals(newer, cache.get("7790895000997", false)?.product)
        assertEquals(1, JSONObject(file.readText()).getJSONArray("entries").length(), "replaced, not duplicated")
    }

    @Test
    fun `a UPC-A and the EAN-13 with a leading zero are the same entry`() {
        val cache = ProductCache(file)
        cache.put("036000291452", false, cola, 20_000)

        assertEquals(cola, cache.get("0036000291452", false)?.product)
        assertEquals(cola, cache.get("00036000291452", false)?.product)
    }

    @Test
    fun `the name preference still keeps two entries for one product`() {
        val cache = ProductCache(file)
        cache.put("7790895000997", false, cola, 20_000)
        val local = ProductLookupResult.Found(name = "Gaseosa", brand = null, quantity = null)
        cache.put("07790895000997", true, local, 20_000)

        assertEquals(cola, cache.get("7790895000997", false)?.product)
        assertEquals(local, cache.get("7790895000997", true)?.product)
    }

    @Test
    fun `an entry saved under the raw digits before keys were normalised is still found and replaced`() {
        file.writeText(
            """{"v":1,"entries":[{"digits":"036000291452","local":false,"name":"Viejo","day":5}]}""",
        )
        val cache = ProductCache(file)

        assertEquals("Viejo", (cache.get("00036000291452", false)?.product as ProductLookupResult.Found).name)

        cache.put("0036000291452", false, cola, 6)
        assertEquals(1, JSONObject(file.readText()).getJSONArray("entries").length())
        assertEquals(cola, cache.get("036000291452", false)?.product)
    }

    @Test
    fun `a medicine key is left as it is`() {
        val cache = ProductCache(file)
        val medicine = ProductLookupResult.MedicineFound("Enalapril", null, null, null, null)
        cache.put(medicineCacheKey("677381"), false, medicine, 5)

        assertEquals(medicine, cache.get(medicineCacheKey("677381"), false)?.product)
    }

    @Test
    fun `the warnings of the package are kept with the product`() {
        val juice = cola.copy(
            productType = ProductType.GS1_AR,
            packageWarnings = listOf(PackageWarning.EXCESS_SODIUM, PackageWarning.EXCESS_SUGARS),
        )
        ProductCache(file).put("7791854204067", false, juice, 5)

        assertEquals(juice, ProductCache(file).get("7791854204067", false)?.product)
    }

    @Test
    fun `a product saved before the warnings existed has none, and a warning of a later version is still one`() {
        fun saved(extra: String) =
            """{"v":1,"entries":[{"digits":"07791854204067","local":false,"name":"Jugo","type":"gs1ar"$extra,"day":5}]}"""

        fun warnings() = (ProductCache(file).get("7791854204067", false)?.product as ProductLookupResult.Found).packageWarnings

        file.writeText(saved(""))
        assertEquals(emptyList(), warnings())
        file.writeText(saved(""","warnings":["excess_sodium","from_a_later_version"]"""))
        assertEquals(listOf(PackageWarning.EXCESS_SODIUM, PackageWarning.OTHER), warnings())
    }
}
