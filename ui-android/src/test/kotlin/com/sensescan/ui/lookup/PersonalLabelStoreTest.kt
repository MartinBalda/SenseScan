package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.personalLabelKeyFor
import com.sensescan.guidance.result.lookup.PersonalLabelSave
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.ScannedContent
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [PersonalLabelStore]: what is stored, how much, where, and what a damaged file does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PersonalLabelStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file = personalLabelsFile(context).also { it.deleteRecursively() }
    private val digits = "7790895000997"

    @Test
    fun `a saved label comes back, also from a new instance`() {
        assertEquals(PersonalLabelSave.SAVED, PersonalLabelStore(file).put(digits, "Jabón Dove"))

        assertEquals("Jabón Dove", PersonalLabelStore(file).get(digits))
        assertNull(PersonalLabelStore(file).get("7790000000000"))
    }

    @Test
    fun `saving again replaces the name`() {
        val store = PersonalLabelStore(file)
        store.put(digits, "Jabón")
        store.put(digits, "Jabón Dove")

        assertEquals("Jabón Dove", store.get(digits))
        assertEquals(1, store.count())
    }

    @Test
    fun `deleting removes only that label`() {
        val store = PersonalLabelStore(file)
        store.put(digits, "Jabón")
        store.put("7790000000000", "Fideos")

        store.delete(digits)

        assertNull(store.get(digits))
        assertEquals("Fideos", store.get("7790000000000"))
    }

    @Test
    fun `the name is trimmed and must have 1 to 80 characters`() {
        val store = PersonalLabelStore(file)

        assertEquals(PersonalLabelSave.SAVED, store.put(digits, "  Jabón  "))
        assertEquals("Jabón", store.get(digits))
        assertEquals(PersonalLabelSave.EMPTY, store.put(digits, "   "))
        assertEquals(PersonalLabelSave.EMPTY, store.put(digits, ""))
        assertEquals(PersonalLabelSave.TOO_LONG, store.put(digits, "a".repeat(81)))
        assertEquals(PersonalLabelSave.SAVED, store.put(digits, "a".repeat(80)))
        assertEquals("a".repeat(80), store.get(digits))
    }

    @Test
    fun `a refused name leaves the saved one untouched`() {
        val store = PersonalLabelStore(file)
        store.put(digits, "Jabón")

        store.put(digits, "")

        assertEquals("Jabón", store.get(digits))
    }

    @Test
    fun `at most 1000 labels are kept, the least recently saved is dropped first`() {
        val store = PersonalLabelStore(file)
        for (index in 1..1001) store.put("1%07d".format(index), "Producto $index")

        assertEquals(1000, store.count())
        assertNull(store.get("1%07d".format(1)))
        assertEquals("Producto 1001", store.get("1%07d".format(1001)))
    }

    @Test
    fun `a corrupt or missing file is an empty store and saving still works`() {
        assertNull(PersonalLabelStore(file).get(digits))
        file.writeText("{not json", Charsets.UTF_8)

        val store = PersonalLabelStore(file)
        assertNull(store.get(digits))
        assertEquals(PersonalLabelSave.SAVED, store.put(digits, "Jabón"))
        assertEquals("Jabón", store.get(digits))
    }

    @Test
    fun `clear deletes the file and every label`() {
        val store = PersonalLabelStore(file)
        store.put(digits, "Jabón")

        store.clear()

        assertFalse(file.exists())
        assertNull(store.get(digits))
    }

    /** Makes every write fail: the temporary file the store writes first is a directory. */
    private fun breakWrites() {
        java.io.File(file.parentFile, file.name + ".tmp").mkdirs()
    }

    @Test
    fun `a failed write is reported, never as saved, and changes nothing`() {
        val store = PersonalLabelStore(file)
        store.put(digits, "Jabón")
        breakWrites()

        assertEquals(PersonalLabelSave.FAILED, store.put(digits, "Otro"))
        assertEquals(PersonalLabelSave.FAILED, store.put("7790000000000", "Fideos"))

        assertEquals("Jabón", store.get(digits))
        assertNull(store.get("7790000000000"))
    }

    @Test
    fun `a failed delete is reported and keeps the label`() {
        val store = PersonalLabelStore(file)
        store.put(digits, "Jabón")
        breakWrites()

        assertFalse(store.delete(digits))
        assertEquals("Jabón", store.get(digits))
    }

    @Test
    fun `a file that exists but cannot be read is never overwritten, saving or deleting`() {
        file.mkdirs() // present but unreadable as text: reading it throws an IOException
        val store = PersonalLabelStore(file)

        assertEquals(PersonalLabelSave.FAILED, store.put(digits, "Jabón"))
        assertFalse(store.delete(digits))
        assertNull(store.get(digits))
        assertEquals(0, store.count())
        assertTrue(file.isDirectory)

        store.clear()
        assertFalse(file.exists())
        assertEquals(PersonalLabelSave.SAVED, store.put(digits, "Jabón"))
    }

    @Test
    fun `a delete that works, or has nothing to delete, is a success`() {
        val store = PersonalLabelStore(file)
        store.put(digits, "Jabón")

        assertTrue(store.delete(digits))
        assertTrue(store.delete(digits))
        assertNull(store.get(digits))
    }

    @Test
    fun `EAN-13, GTIN-14 and UPC-A of the same product share one label`() {
        val store = PersonalLabelStore(file)
        store.put("0036000291452", "Pañuelos") // EAN-13

        assertEquals("Pañuelos", store.get("036000291452")) // UPC-A
        assertEquals("Pañuelos", store.get("00036000291452")) // GTIN-14 from a GS1 code
        assertEquals(1, store.count())

        store.put("036000291452", "Pañuelos de papel")
        assertEquals(1, store.count())
        assertEquals("Pañuelos de papel", store.get("0036000291452"))
        store.delete("00036000291452")
        assertNull(store.get("036000291452"))
    }

    @Test
    fun `the same product from an EAN-13 and from a GS1 code has the same key`() {
        val ean13 = personalLabelKeyFor(ScannedContent.ProductNumber("7790895000997"))
        val gs1 = personalLabelKeyFor(
            ScannedContent.Gs1Product(gtin = "07790895000997"),
        )
        val upcA = personalLabelKeyFor(ScannedContent.ProductNumber("036000291452"))
        assertEquals(ean13, gs1)
        assertEquals(personalLabelKeyFor(ScannedContent.ProductNumber("0036000291452")), upcA)
    }

    @Test
    fun `a UPC-E and its UPC-A have the same key, an EAN-8 with the same digits keeps its own`() {
        val upcA = personalLabelKeyFor(ScannedContent.ProductNumber("012345000065"))

        assertEquals(upcA, personalLabelKeyFor(ScannedContent.ProductNumber("01234565", upcE = true)))
        assertEquals("00000001234565", personalLabelKeyFor(ScannedContent.ProductNumber("01234565")))
        val store = PersonalLabelStore(file)
        store.put(personalLabelKeyFor(ScannedContent.ProductNumber("01234565", upcE = true))!!, "Té")
        assertEquals("Té", store.get("012345000065"))
        assertNull(store.get("01234565"))
    }

    @Test
    fun `labels saved before the key was normalised are still found and are replaced, not duplicated`() {
        file.writeText(
            """{"v":1,"labels":[{"digits":"036000291452","name":"Viejo"},{"digits":"7790895000997","name":"Jabón"}]}""",
            Charsets.UTF_8,
        )
        val store = PersonalLabelStore(file)

        assertEquals("Viejo", store.get("00036000291452"))
        assertEquals("Jabón", store.get("07790895000997"))
        store.put("0036000291452", "Nuevo")
        assertEquals(2, store.count())
        assertEquals("Nuevo", store.get("036000291452"))
    }

    @Test
    fun `the file lives in the no backup storage`() {
        assertEquals(context.noBackupFilesDir, file.parentFile)
        assertTrue(file.name.endsWith(".json"))
    }

    @Test
    fun `the key is the barcode digits of a product, a GS1 product and a medicine`() {
        assertEquals("07790895000997", personalLabelKeyFor(ScannedContent.ProductNumber(digits)))
        assertEquals(
            "07790895000997",
            personalLabelKeyFor(
                ScannedContent.Gs1Product(
                    gtin = "07790895000997",
                    expiry = null,
                    batch = null,
                    serial = null,
                    nationalMedicineAi = null,
                    nationalMedicineCode = null,
                ),
            ),
        )
        // A medicine GTIN (Spain 847000...) is a valid key too: labels never leave the phone.
        assertEquals("08470006773819", personalLabelKeyFor(ScannedContent.ProductNumber("8470006773819")))
        assertNull(personalLabelKeyFor(ScannedContent.PlainText("hola")))
        assertNull(personalLabelKeyFor(ScannedContent.ProductNumber("123")))
    }
}
