package com.sensescan.guidance.result.lookup

import kotlin.test.Test
import kotlin.test.assertEquals

// The three outcomes of the GS1 Argentina API (found,
// licensee only, message) plus failures, moved from :ui-android's Gs1ParsingTest so the iOS
// simulator runs them too. The shapes were verified against the live test environment.
class Gs1ArgentinaTest {

    private val foundBody = """
        {"GTIN14":"","DescripcionGTIN14":"","UnidadesContenidas":"","EnvaseGTIN14":"","GTIN":"7790010007344",
         "Descripcion":"COLONIA","Marca":"CARICIA","Variedad":"FRESCA","ContenidoNeto":200.0000000,
         "UnidadMedida":"(CC) CENTIMETROS CUBICOS","RazonSocial":"STARTER SIX","SOURCE":"GS1 Argentina","ESTADO":"Activo"}
    """.trimIndent()

    private val licenseeBody = """
        {"GTIN14":"","DescripcionGTIN14":"","GTIN":"07799999999992","Descripcion":"","Marca":"","Variedad":"",
         "ContenidoNeto":0.0,"UnidadMedida":"","RazonSocial":"EDITORIAL ALBATROS","SOURCE":"GRP","ESTADO":null,
         "MercadoDestino":[],"Imagen":[]}
    """.trimIndent()

    private fun gs1Found(name: String?, brand: String?, quantity: String?) =
        ProductLookupResult.Found(name, brand, quantity, ProductType.GS1_AR)

    @Test
    fun `a found record is named from description and brand and variety with the net content apart`() {
        assertEquals(
            gs1Found("Colonia caricia fresca", "Caricia", "200 centímetros cúbicos"),
            parseGs1Response(200, foundBody),
        )
    }

    @Test
    fun `empty and unassigned parts are skipped and a part already in an earlier one is not repeated`() {
        val body = """
            {"Descripcion":"CAREFREE DESODORANTE","Marca":"CAREFREE","Variedad":"DESODORANTE","ContenidoNeto":20.0000000,
             "UnidadMedida":"(PC) PIEZAS","SOURCE":"GS1 Argentina"}
        """.trimIndent()
        assertEquals(gs1Found("Carefree desodorante", "Carefree", "20 piezas"), parseGs1Response(200, body))

        val unassigned = """
            {"Descripcion":"PAPEL HIGIENICO CALIPSO X 40 MTRS       0001UNI","Marca":"Sin asignar.","Variedad":"Sin asignar.",
             "ContenidoNeto":1.0,"UnidadMedida":"(PC) PIEZAS","SOURCE":"GS1 Argentina"}
        """.trimIndent()
        assertEquals(
            gs1Found("Papel higienico calipso x 40 mtrs", null, null),
            parseGs1Response(200, unassigned),
        )
    }

    @Test
    fun `the net content drops trailing zeros and keeps a real decimal`() {
        fun quantityOf(content: String, unit: String) = (parseGs1Response(
            200,
            """{"Descripcion":"X","ContenidoNeto":$content,"UnidadMedida":"$unit","SOURCE":"S"}""",
        ) as ProductLookupResult.Found).quantity

        assertEquals("1.5 litros", quantityOf("1.5000000", "(LT) LITROS"))
        assertEquals("200 gramos", quantityOf("200.0", "(GR) GRAMOS"))
        assertEquals(null, quantityOf("0.0", "(GR) GRAMOS"))
        assertEquals("3", quantityOf("3.0", ""))
    }

    private fun parsed(description: String, brand: String, content: String, unit: String) = parseGs1Response(
        200,
        """{"Descripcion":"$description","Marca":"$brand","ContenidoNeto":$content,"UnidadMedida":"$unit","SOURCE":"S"}""",
    ) as ProductLookupResult.Found

    @Test
    fun `a size code at the end of the description becomes the quantity and leaves the name`() {
        val silisur = parsed("SILISUR AUTO AEROSOL SEXY               0260GRS", "SILISUR", "260.0", "(GR) GRAMOS")
        assertEquals("Silisur auto aerosol sexy", silisur.name)
        assertEquals("260 gramos", silisur.quantity)

        val soda = parsed("SODA DELIHAUS ENV.PET                   1500CC", "", "1.0", "(CC) CENTIMETROS CUBICOS")
        assertEquals("Soda delihaus env.pet", soda.name)
        assertEquals("1500 centímetros cúbicos", soda.quantity)

        assertEquals("80 unidades", parsed("SERVILLETAS FAMILY                      0080UNI", "", "1.0", "(PC) PIEZAS").quantity)
        assertEquals("30 litros", parsed("CERVEZA WARSTEINER BARRIL DE ALUMINIO   0030LTR", "", "1.0", "(LT) LITROS").quantity)
        val palitos = parsed("PALITOS SALADOS                         0100GRS", "", "1.0", "(GRS) GRUESA (12 DOCENAS)")
        assertEquals("Palitos salados", palitos.name)
        assertEquals("100 gramos", palitos.quantity)
    }

    @Test
    fun `a size code of one unit or zero gives no quantity and a lone one is singular`() {
        assertEquals(null, parsed("PAPEL X       0001UNI", "", "1.0", "(PC) PIEZAS").quantity)
        assertEquals(null, parsed("PAPEL X       0000GRS", "", "5.0", "(GR) GRAMOS").quantity)
        assertEquals("1 litro", parsed("AGUA       0001LT", "", "5.0", "(GR) GRAMOS").quantity)
        assertEquals("1 gramo", parsed("SAL       0001GR", "", "5.0", "(GR) GRAMOS").quantity)
        assertEquals("2 kilogramos", parsed("AZUCAR       0002KG", "", "5.0", "(GR) GRAMOS").quantity)
        assertEquals("500 mililitros", parsed("JUGO       0500ML", "", "5.0", "(GR) GRAMOS").quantity)
        assertEquals("40 metros", parsed("CINTA       0040MTRS", "", "5.0", "(GR) GRAMOS").quantity)
    }

    @Test
    fun `structured units get accented Spanish words and singular for one`() {
        assertEquals("200 centímetros cúbicos", parsed("X", "", "200.0", "(CC) CENTIMETROS CUBICOS").quantity)
        assertEquals(null, parsed("X", "", "1.0", "(PC) PIEZAS").quantity)
        assertEquals(null, parsed("X", "", "1.0", "(UN) UNIDADES").quantity)
        assertEquals("12 unidades", parsed("X", "", "12.0", "(UNI) UNIDADES").quantity)
        assertEquals("1 litro", parsed("X", "", "1.0", "(LT) LITROS").quantity)
        assertEquals("1 centímetro cúbico", parsed("X", "", "1.0", "(CC) CENTIMETROS CUBICOS").quantity)
        assertEquals("250 mililitros", parsed("X", "", "250.0", "(ML) MILILITROS").quantity)
        assertEquals("3 kilogramos", parsed("X", "", "3.0", "(KG) KILOGRAMOS").quantity)
        assertEquals("5 metros", parsed("X", "", "5.0", "(MTS) METROS").quantity)
        assertEquals("2 bobinas", parsed("X", "", "2.0", "(BB) BOBINAS").quantity)
    }

    @Test
    fun `a description that is only a size code is kept whole`() {
        assertEquals("0260grs", parsed("0260GRS", "", "1.0", "(GR) GRAMOS").name)
    }

    @Test
    fun `mixed case text is kept as it came`() {
        val body = """{"Descripcion":"Yerba Mate","Marca":"Taragui","ContenidoNeto":500.0,"UnidadMedida":"(GR) GRAMOS","SOURCE":"S"}"""
        assertEquals(gs1Found("Yerba Mate Taragui", "Taragui", "500 gramos"), parseGs1Response(200, body))
    }

    @Test
    fun `a GTIN-14 uses the case description and no net content`() {
        val body = """
            {"GTIN14":"17798419930130","DescripcionGTIN14":"CARTERA ROSA LA YUCA  500 GRAMOS X 12 UNIDADES",
             "UnidadesContenidas":"12.00","EnvaseGTIN14":"CAJA","GTIN":"7798419930133","Descripcion":"CARTERA ROSA",
             "Marca":"LA YUCA","ContenidoNeto":500.0,"UnidadMedida":"(GR) GRAMOS","SOURCE":"GS1 Argentina"}
        """.trimIndent()
        assertEquals(
            gs1Found("Cartera rosa la yuca 500 gramos x 12 unidades", "La yuca", null),
            parseGs1Response(200, body),
        )
    }

    @Test
    fun `a message body means GS1 has no product whatever the status`() {
        assertEquals(ProductLookupResult.NotFound, parseGs1Response(200, """{"${'$'}id":"1","Message":"El GTIN14 no existe."}"""))
        assertEquals(
            ProductLookupResult.NotFound,
            parseGs1Response(200, """{"${'$'}id":"1","Message":"Dígito Verificador inválido"}"""),
        )
        assertEquals(ProductLookupResult.NotFound, parseGs1Response(400, """{"Message":"El GTIN14 no existe."}"""))
    }

    @Test
    fun `a licensee-only record keeps the company in readable case`() {
        assertEquals(ProductLookupResult.LicenseeOnly("Editorial Albatros"), parseGs1Response(200, licenseeBody))
    }

    @Test
    fun `company abbreviations with dots are not broken up`() {
        val body = """{"Descripcion":"","RazonSocial":"MOLINOS S.A.","SOURCE":"GRP"}"""
        assertEquals(ProductLookupResult.LicenseeOnly("Molinos S.A."), parseGs1Response(200, body))
    }

    @Test
    fun `a licensee-only record without a company is not found`() {
        assertEquals(ProductLookupResult.NotFound, parseGs1Response(200, """{"Descripcion":"","RazonSocial":"","SOURCE":"GRP"}"""))
    }

    @Test
    fun `a record with no description from another source is not found`() {
        assertEquals(
            ProductLookupResult.NotFound,
            parseGs1Response(200, """{"Descripcion":"","RazonSocial":"ACME","SOURCE":"GS1 Argentina"}"""),
        )
    }

    @Test
    fun `a malformed body and any other status are service unavailable`() {
        assertEquals(ProductLookupResult.ServiceUnavailable, parseGs1Response(200, "not json"))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseGs1Response(200, ""))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseGs1Response(500, foundBody))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseGs1Response(401, """{"Message":"Authorization has been denied"}"""))
        assertEquals(ProductLookupResult.ServiceUnavailable, parseGs1Response(400, """{"error":"invalid_grant"}"""))
    }

    @Test
    fun `the net content is read exactly whether sent as a number or as text`() {
        fun quantityOf(content: String) = (parseGs1Response(
            200,
            """{"Descripcion":"X","ContenidoNeto":$content,"UnidadMedida":"(GR) GRAMOS","SOURCE":"S"}""",
        ) as ProductLookupResult.Found).quantity

        assertEquals("250 gramos", quantityOf("\"250.00\""))
        assertEquals("0.25 gramos", quantityOf("2.5E-1"))
        assertEquals("1000 gramos", quantityOf("1E3"))
        assertEquals("0.005 gramos", quantityOf(".005"))
        assertEquals(null, quantityOf("-3.0"))
        assertEquals(null, quantityOf("null"))
        assertEquals(null, quantityOf("\"mucho\""))
        assertEquals(null, quantityOf("true"))
    }

    @Test
    fun `a JSON null or a field that is not text is no value`() {
        val body = """{"Descripcion":"X","Marca":null,"Variedad":7,"ContenidoNeto":0,"SOURCE":"S"}"""
        assertEquals(gs1Found("X", null, null), parseGs1Response(200, body))
        assertEquals(ProductLookupResult.NotFound, parseGs1Response(200, """{"Descripcion":5,"RazonSocial":"ACME","SOURCE":"GS1 Argentina"}"""))
    }
}
