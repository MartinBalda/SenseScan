package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.formatLongDate
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.wording.LookupKeys
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The product lookup wording, copied from `ProductLookupWordingTest`, `MedicineLookupWordingTest`,
 * `ProductNameSentenceTest`, `Gs1WordingTest`, `PersonalLabelWordingTest`, `MedicineNotSearchableWordingTest`
 * and `ProductNotSearchableWordingTest` in `:ui-android`. The leaflet's long date is platform data, so the
 * dated line is checked here through [formatLongDate] and pinned literally in the JVM tests.
 */
class ProductLookupWordingTest {

    private val today = Gs1Date(2026, 11, 26)
    private val english = ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today)
    private val spanish = ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", ""), today)

    private val enalapril = ProductLookupResult.MedicineFound(
        name = "Enalapril Cinfa 10 mg comprimidos",
        laboratory = "Laboratorios Cinfa S.A.",
        requiresPrescription = true,
        leafletUrl = "https://cima.aemps.es/cima/dochtml/p/73300/P_73300.html",
        leafletDateMillis = 1752877813000L,
    )
    private val gs1 = ProductLookupResult.Found(
        name = "Colonia caricia fresca",
        brand = "Caricia",
        quantity = "200 centimetros cubicos",
        productType = ProductType.GS1_AR,
    )
    private val licensee = ProductLookupResult.LicenseeOnly("Editorial Albatros")
    private val label = ProductLookupResult.PersonalLabel("Jabón Dove")

    // -- the joined spoken text --------------------------------------------------------

    @Test
    fun `name brand and quantity join with commas when the brand is not redundant`() {
        assertEquals("Sprite Zero, Coca-Cola, 2.25 L", productLookupSpokenText("Sprite Zero", "Coca-Cola", "2.25 L"))
        assertEquals("Sprite Zero, Coca-Cola", productLookupSpokenText("Sprite Zero", "Coca-Cola", null))
    }

    @Test
    fun `a brand the name already holds is not repeated`() {
        assertEquals("Coca-Cola, 2.25 L", productLookupSpokenText("Coca-Cola", "Coca-Cola", "2.25 L"))
        assertEquals("coca cola, 2.25 L", productLookupSpokenText("coca cola", "Coca-Cola", "2.25 L"))
    }

    @Test
    fun `a name or a brand alone is spoken alone`() {
        assertEquals("Sparkling Water", productLookupSpokenText("Sparkling Water", null, null))
        assertEquals("GenericCo", productLookupSpokenText(null, "GenericCo", null))
    }

    // -- found products -----------------------------------------------------------------

    @Test
    fun `found detail lines in English and Spanish`() {
        assertEquals(
            listOf("Product: Sprite Zero", "Brand: Coca-Cola", "Quantity: 2.25 L", "Source: Open Food Facts"),
            productLookupDetailLines(english, ProductLookupResult.Found("Sprite Zero", "Coca-Cola", "2.25 L")),
        )
        assertEquals(
            listOf("Product: Sparkling Water", "Source: Open Food Facts"),
            productLookupDetailLines(english, ProductLookupResult.Found("Sparkling Water", null, null)),
        )
        assertEquals(
            listOf("Producto: Sprite Zero", "Marca: Coca-Cola", "Cantidad: 2,25 L", "Fuente: Open Food Facts"),
            productLookupDetailLines(spanish, ProductLookupResult.Found("Sprite Zero", "Coca-Cola", "2,25 L")),
        )
    }

    @Test
    fun `a found product without a name says so in both languages`() {
        val noName = ProductLookupResult.Found(name = null, brand = "Dove", quantity = "500 g")
        assertEquals(
            listOf("The database has this product, but without a name", "Brand: Dove", "Quantity: 500 g", "Source: Open Food Facts"),
            productLookupDetailLines(english, noName),
        )
        assertEquals("The database has this product, but without a name. Dove, 500 g", productLookupSpokenTextFor(english, noName))

        val bare = ProductLookupResult.Found(name = " ", brand = null, quantity = null, productType = ProductType.PET_FOOD)
        assertEquals(
            listOf("The database has this product, but without a name", "Source: Open Pet Food Facts"),
            productLookupDetailLines(english, bare),
        )
        assertEquals("The database has this product, but without a name", productLookupSpokenTextFor(english, bare))

        val quantityOnly = ProductLookupResult.Found(name = null, brand = null, quantity = "500 g")
        assertEquals(
            listOf("La base tiene este producto, pero sin nombre", "Cantidad: 500 g", "Fuente: Open Food Facts"),
            productLookupDetailLines(spanish, quantityOnly),
        )
        assertEquals("La base tiene este producto, pero sin nombre. 500 g", productLookupSpokenTextFor(spanish, quantityOnly))
    }

    @Test
    fun `a found product with a name never carries the no-name line`() {
        val found = ProductLookupResult.Found(name = "Sprite Zero", brand = null, quantity = "2 L")
        assertFalse(productLookupDetailLines(english, found).any { it.contains("without a name") })
        assertEquals("Sprite Zero, 2 L", productLookupSpokenTextFor(english, found))
    }

    @Test
    fun `the source line names the real database for each product type in both languages`() {
        mapOf(
            ProductType.FOOD to "Open Food Facts",
            ProductType.BEAUTY to "Open Beauty Facts",
            ProductType.PET_FOOD to "Open Pet Food Facts",
            ProductType.PRODUCT to "Open Products Facts",
        ).forEach { (type, database) ->
            val found = ProductLookupResult.Found(name = "X", brand = null, quantity = null, productType = type)
            assertEquals("Source: $database", productLookupDetailLines(english, found).last())
            assertEquals("Fuente: $database", productLookupDetailLines(spanish, found).last())
        }
    }

    @Test
    fun `an unknown or missing product type is food`() {
        assertEquals(ProductType.PET_FOOD, ProductType.fromApiValue("petfood"))
        assertEquals(ProductType.FOOD, ProductType.fromApiValue("other"))
        assertEquals(ProductType.FOOD, ProductType.fromApiValue(null))
    }

    // -- fixed outcomes -------------------------------------------------------------------

    @Test
    fun `each fixed outcome is shown and spoken as the same sentence in English`() {
        mapOf(
            ProductLookupResult.NotFound to "Product not found.",
            ProductLookupResult.NoConnection to "No internet connection, the product could not be looked up.",
            ProductLookupResult.ServiceUnavailable to "The product database did not respond. Try again in a moment.",
            ProductLookupResult.MedicineNotFound to "The medicine was not found in CIMA.",
            ProductLookupResult.MedicineNotSearchable to
                "This medicine cannot be looked up for now: there is only a database of Spanish medicines.",
            ProductLookupResult.ProductNotSearchable to "This product cannot be looked up for now.",
        ).forEach { (result, sentence) ->
            assertEquals(listOf(sentence), productLookupDetailLines(english, result))
            assertEquals(sentence, productLookupSpokenTextFor(english, result))
        }
    }

    @Test
    fun `each fixed outcome is shown and spoken as the same sentence in Spanish`() {
        mapOf(
            ProductLookupResult.NotFound to "No se encontró el producto.",
            ProductLookupResult.NoConnection to "Sin conexión a internet, no se pudo buscar el producto.",
            ProductLookupResult.ServiceUnavailable to "La base de productos no respondió. Intenta de nuevo en un momento.",
            ProductLookupResult.MedicineNotFound to "No se encontró el medicamento en CIMA.",
            ProductLookupResult.MedicineNotSearchable to
                "Por ahora no se puede buscar este medicamento: solo hay una base de medicamentos de España.",
            ProductLookupResult.ProductNotSearchable to "Por ahora no se puede buscar este producto.",
        ).forEach { (result, sentence) ->
            assertEquals(listOf(sentence), productLookupDetailLines(spanish, result))
            assertEquals(sentence, productLookupSpokenTextFor(spanish, result))
        }
    }

    // -- medicines --------------------------------------------------------------------------

    @Test
    fun `a found medicine shows product laboratory prescription and the dated source`() {
        val date = formatLongDate(1752877813000L, "Europe/Madrid", english.locale)
        assertEquals(
            listOf(
                "Product: Enalapril Cinfa 10 mg comprimidos",
                "Laboratory: Laboratorios Cinfa S.A.",
                "With prescription",
                english.text(LookupKeys.sourceCimaDated, date),
            ),
            productLookupDetailLines(english, enalapril),
        )
        val spanishLines = productLookupDetailLines(spanish, enalapril)
        assertEquals(
            listOf("Producto: Enalapril Cinfa 10 mg comprimidos", "Laboratorio: Laboratorios Cinfa S.A.", "Con receta"),
            spanishLines.dropLast(1),
        )
        assertTrue(spanishLines.last().startsWith("Fuente: CIMA (AEMPS), prospecto actualizado el "), spanishLines.last())
    }

    @Test
    fun `without a leaflet date the source is only the source and unknown fields are left out`() {
        val bare = ProductLookupResult.MedicineFound("Dolor 5 mg", null, false, null, null)
        assertEquals(listOf("Product: Dolor 5 mg", "Without prescription", "Source: CIMA (AEMPS)"), productLookupDetailLines(english, bare))
        val unknown = bare.copy(requiresPrescription = null)
        assertEquals(listOf("Product: Dolor 5 mg", "Source: CIMA (AEMPS)"), productLookupDetailLines(english, unknown))
    }

    @Test
    fun `a medicine is spoken as its name laboratory and prescription`() {
        assertEquals(
            "Enalapril Cinfa 10 mg comprimidos, Laboratorios Cinfa S.A., With prescription",
            productLookupSpokenTextFor(english, enalapril),
        )
        assertEquals("Dolor 5 mg", productLookupSpokenTextFor(english, ProductLookupResult.MedicineFound("Dolor 5 mg", null, null, null, null)))
    }

    // -- GS1 Argentina and personal labels ---------------------------------------------------

    @Test
    fun `a GS1 product is spoken without its brand and cites GS1 Argentina`() {
        assertEquals("Colonia caricia fresca, 200 centimetros cubicos", productLookupSpokenTextFor(english, gs1))
        assertEquals(
            listOf("Product: Colonia caricia fresca", "Brand: Caricia", "Quantity: 200 centimetros cubicos", "Source: GS1 Argentina"),
            productLookupDetailLines(english, gs1),
        )
        assertEquals("Fuente: GS1 Argentina", productLookupDetailLines(spanish, gs1).last())
    }

    @Test
    fun `a licensee-only answer names the company spoken and shown`() {
        val en = "Product not registered. The prefix of the code corresponds to Editorial Albatros."
        assertEquals(en, productLookupSpokenTextFor(english, licensee))
        assertEquals(listOf(en, "Source: GS1 Argentina"), productLookupDetailLines(english, licensee))

        val es = "Producto no registrado. El prefijo del código corresponde a Editorial Albatros."
        assertEquals(es, productLookupSpokenTextFor(spanish, licensee))
        assertEquals(listOf(es, "Fuente: GS1 Argentina"), productLookupDetailLines(spanish, licensee))
    }

    @Test
    fun `a personal label is spoken as the owner's own in both languages`() {
        assertEquals("Your label: Jabón Dove", productLookupSpokenTextFor(english, label))
        assertEquals(listOf("Product: Jabón Dove", "Source: your label"), productLookupDetailLines(english, label))
        assertEquals("Tu etiqueta: Jabón Dove", productLookupSpokenTextFor(spanish, label))
        assertEquals(listOf("Producto: Jabón Dove", "Fuente: tu etiqueta"), productLookupDetailLines(spanish, label))
    }

    // -- the name in the top sentence and the offer to save one -------------------------------

    @Test
    fun `only a real name is used and a brand alone is not`() {
        assertEquals("Sprite Zero", productNameFor(english, ProductLookupResult.Found("Sprite Zero", "Coca-Cola", null)))
        assertNull(productNameFor(english, ProductLookupResult.Found(null, "Dove", null)))
        assertNull(productNameFor(english, ProductLookupResult.NotFound))
        assertNull(productNameFor(english, ProductLookupResult.NoConnection))
        assertNull(productNameFor(english, licensee))
        assertNull(productNameFor(english, ProductLookupResult.MedicineNotSearchable))
        assertNull(productNameFor(english, ProductLookupResult.ProductNotSearchable))
        assertEquals("Enalapril", productNameFor(english, ProductLookupResult.MedicineFound("Enalapril", null, null, null, null)))
        assertEquals("Jabón (your label)", productNameFor(english, ProductLookupResult.PersonalLabel("Jabón")))
        assertEquals("Jabón (tu etiqueta)", productNameFor(spanish, ProductLookupResult.PersonalLabel("Jabón")))
    }

    @Test
    fun `a found product name carries its quantity unless the name holds it`() {
        assertEquals("Palitos salados, 100 gramos", productNameFor(english, ProductLookupResult.Found("Palitos salados", null, "100 gramos")))
        assertEquals("Sprite Zero", productNameFor(english, ProductLookupResult.Found("Sprite Zero", null, " ")))
        assertEquals("Sprite Zero 500 ml", productNameFor(english, ProductLookupResult.Found("Sprite Zero 500 ml", null, "500 ML")))
    }

    @Test
    fun `a name is wanted when nothing says one`() {
        assertTrue(lookupResultHasNoName(ProductLookupResult.NotFound))
        assertTrue(lookupResultHasNoName(ProductLookupResult.MedicineNotFound))
        assertTrue(lookupResultHasNoName(ProductLookupResult.MedicineNotSearchable))
        assertTrue(lookupResultHasNoName(ProductLookupResult.ProductNotSearchable))
        assertTrue(lookupResultHasNoName(licensee))
        assertTrue(lookupResultHasNoName(ProductLookupResult.Found(name = null, brand = "Dove", quantity = null)))
        assertTrue(lookupResultHasNoName(ProductLookupResult.Found(name = " ", brand = "Dove", quantity = null)))
        assertFalse(lookupResultHasNoName(ProductLookupResult.Found("Jabón", null, null)))
        assertFalse(lookupResultHasNoName(ProductLookupResult.MedicineFound("Enalapril", null, null, null, null)))
        assertFalse(lookupResultHasNoName(label))
        assertTrue(lookupResultHasNoName(ProductLookupResult.NoConnection))
        assertTrue(lookupResultHasNoName(ProductLookupResult.ServiceUnavailable))
    }

    @Test
    fun `only database answers are resolved`() {
        val database: List<ProductLookupResult> = listOf(ProductLookupResult.Found("X", null, null), enalapril)
        val others: List<ProductLookupResult> =
            listOf(label, ProductLookupResult.MedicineNotSearchable, ProductLookupResult.ProductNotSearchable)
        assertTrue(database.all { it is ProductLookupResult.Resolved })
        assertTrue(others.none { it is ProductLookupResult.Resolved })
    }

    // -- the warnings of the package -----------------------------------------------------------

    private val juice = ProductLookupResult.Found(
        name = "Jugo de naranja",
        brand = null,
        quantity = "750 mililitros",
        productType = ProductType.GS1_AR,
        packageWarnings = listOf(PackageWarning.EXCESS_SODIUM, PackageWarning.EXCESS_SUGARS),
    )
    private val scanned = ScannedContent.ProductNumber("7791854204067")

    @Test
    fun `the warnings of the package are said after the name and the quantity`() {
        assertEquals(
            "Jugo de naranja, 750 mililitros. Advertencias del envase: exceso en sodio, exceso en azúcares",
            productLookupSpokenTextFor(spanish, juice),
        )
        assertEquals(
            "Jugo de naranja, 750 mililitros. Package warnings: excess sodium, excess sugars",
            productLookupSpokenTextFor(english, juice),
        )
    }

    @Test
    fun `the warnings of the package are a detail line before the source`() {
        assertEquals(
            listOf(
                "Producto: Jugo de naranja",
                "Cantidad: 750 mililitros",
                "Advertencias del envase: exceso en sodio, exceso en azúcares",
                "Fuente: GS1 Argentina",
            ),
            productLookupDetailLines(spanish, juice),
        )
    }

    @Test
    fun `the top sentence ends with the warnings and keeps the format next to the name`() {
        val plain = productDescriptionFor(spanish, scanned, BarcodeFormat.EAN_13, juice.copy(packageWarnings = emptyList()), null)
        assertTrue(plain.startsWith("Jugo de naranja, 750 mililitros, "), plain)
        assertEquals(
            "$plain. Advertencias del envase: exceso en sodio, exceso en azúcares",
            productDescriptionFor(spanish, scanned, BarcodeFormat.EAN_13, juice, null),
        )
    }

    @Test
    fun `without a name or without an answer the top sentence keeps the number alone`() {
        val number = productDescriptionFor(spanish, scanned, BarcodeFormat.EAN_13, null, null)
        assertTrue(number.startsWith("7791854204067"), number)
        assertEquals(number, productDescriptionFor(spanish, scanned, BarcodeFormat.EAN_13, juice.copy(name = null), null))
        assertEquals(number, productDescriptionFor(spanish, scanned, BarcodeFormat.EAN_13, ProductLookupResult.NotFound, null))
    }

    @Test
    fun `a product outside the labelling law is said as it is and never as a warning`() {
        val jam = juice.copy(packageWarnings = listOf(PackageWarning.LAW_EXEMPT))
        assertEquals("Jugo de naranja, 750 mililitros. Exceptuado de la ley de etiquetado frontal", productLookupSpokenTextFor(spanish, jam))
        val biscuits = juice.copy(packageWarnings = listOf(PackageWarning.EXCESS_SODIUM, PackageWarning.LAW_NOT_COVERED))
        assertEquals(
            listOf("Advertencias del envase: exceso en sodio", "No alcanzado por la ley de etiquetado frontal"),
            productLookupDetailLines(spanish, biscuits).drop(2).dropLast(1),
        )
    }

    @Test
    fun `a product with no warnings loaded says nothing about them`() {
        val unknown = juice.copy(packageWarnings = emptyList())
        assertEquals("Jugo de naranja, 750 mililitros", productLookupSpokenTextFor(spanish, unknown))
        assertEquals(3, productLookupDetailLines(spanish, unknown).size)
    }

    @Test
    fun `every warning has its words and is read back from its saved code`() {
        PackageWarning.entries.forEach { warning ->
            val lines = productLookupDetailLines(spanish, juice.copy(packageWarnings = listOf(warning)))
            assertEquals(4, lines.size, "$warning")
            assertEquals(warning, PackageWarning.fromCode(warning.code))
        }
        assertEquals(PackageWarning.OTHER, PackageWarning.fromCode("from_a_later_version"))
    }

    @Test
    fun `saved warnings are read back in order and two from a later version are told once`() {
        assertEquals(emptyList(), PackageWarning.fromCodes(emptyList()))
        assertEquals(
            listOf(PackageWarning.EXCESS_SODIUM, PackageWarning.OTHER, PackageWarning.SWEETENERS),
            PackageWarning.fromCodes(listOf("excess_sodium", "later_one", "sweeteners", "later_two")),
        )
    }
}
