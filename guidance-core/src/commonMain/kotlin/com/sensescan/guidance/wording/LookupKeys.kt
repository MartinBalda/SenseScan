package com.sensescan.guidance.wording

/**
 * What SenseScan says about a product lookup: the app looks a product barcode up in a product
 * database (Open Food Facts and its sister databases, or CIMA for Spanish medicines) to say the
 * product's name. They used to be the announced
 * `sensescan_lookup_*` strings of `:ui-android`; [SenseScanWording.legacyAndroidNames] keeps each
 * old name. The settings switch and its summary, the buttons, the confirmation dialog and the
 * hint shown when lookup is off are screen labels and stay native.
 */
object LookupKeys {
    val detailProduct = PhraseKey("lookup.detail.product", note = detailNote("el nombre del producto"))
    val detailBrand = PhraseKey("lookup.detail.brand", note = detailNote("la marca del producto"))
    val detailQuantity = PhraseKey("lookup.detail.quantity", note = detailNote("la cantidad del envase, por ejemplo 500 g"))
    val detailLaboratory = PhraseKey("lookup.detail.laboratory", note = detailNote("el laboratorio que fabrica el medicamento"))
    val prescriptionRequired = PhraseKey(
        "lookup.prescription.required",
        note = "Se dice y se muestra en el resultado de un medicamento español cuando la base CIMA indica que necesita receta.",
    )
    val prescriptionNotRequired = PhraseKey(
        "lookup.prescription.not_required",
        note = "Se dice y se muestra en el resultado de un medicamento español cuando la base CIMA indica que no necesita receta.",
    )
    val sourceFood = PhraseKey(
        "lookup.source.food",
        note = "Última línea de los detalles: la base que respondió fue Open Food Facts (alimentos). Es la atribución que pide su licencia.",
    )
    val sourceNamed = PhraseKey(
        "lookup.source.named",
        note = "Última línea de los detalles: la base que respondió. %1\$s es el nombre de esa base, por ejemplo Open Beauty Facts; no se traduce.",
    )
    val sourceCima = PhraseKey(
        "lookup.source.cima",
        note = "Última línea de los detalles de un medicamento: la fuente es CIMA, la base de la agencia española de medicamentos (AEMPS).",
    )
    val sourceCimaDated = PhraseKey(
        "lookup.source.cima_dated",
        note = "Como la fuente CIMA, con la fecha de la última actualización del prospecto. " +
            "%1\$s es esa fecha en formato largo del idioma, por ejemplo 3 de mayo de 2025.",
    )
    val foundWithoutName = PhraseKey(
        "lookup.found_without_name",
        note = "Se dice y se muestra cuando la base de productos tiene el código pero no el nombre del producto.",
    )
    val notFound = PhraseKey(
        "lookup.not_found",
        note = "Se dice y se muestra cuando ninguna base de productos tiene el código escaneado.",
    )
    val licenseeOnly = PhraseKey(
        "lookup.licensee_only",
        note = "Se dice y se muestra cuando el producto no está registrado, pero se sabe a qué empresa corresponde el prefijo del código. " +
            "%1\$s es el nombre de esa empresa.",
    )
    val noConnection = PhraseKey(
        "lookup.no_connection",
        note = "Se dice y se muestra cuando no se pudo buscar el producto porque el teléfono no tiene internet.",
    )
    val serviceUnavailable = PhraseKey(
        "lookup.service_unavailable",
        note = "Se dice y se muestra cuando la base de productos no respondió; se puede volver a intentar.",
    )
    val medicineNotFound = PhraseKey(
        "lookup.medicine.not_found",
        note = "Se dice y se muestra cuando el código de un medicamento español no está en la base CIMA.",
    )
    val medicineNotSearchable = PhraseKey(
        "lookup.medicine.not_searchable",
        note = "Se dice y se muestra cuando el código es de un medicamento de otro país: solo hay base de medicamentos de España.",
    )
    val productNotSearchable = PhraseKey(
        "lookup.product_not_searchable",
        note = "Se dice y se muestra cuando el código es de un tipo de producto que todavía no tiene base donde buscarlo.",
    )

    val packageWarnings = PhraseKey(
        "lookup.package.warnings",
        note = detailNote("las advertencias de los octógonos negros del envase, separadas por comas; también se dice en voz alta"),
    )
    val warningSodium = PhraseKey(
        "lookup.package.sodium",
        note = warningNote("EXCESO EN SODIO"),
    )
    val warningSugars = PhraseKey(
        "lookup.package.sugars",
        note = warningNote("EXCESO EN AZÚCARES"),
    )
    val warningSaturatedFat = PhraseKey(
        "lookup.package.saturated_fat",
        note = warningNote("EXCESO EN GRASAS SATURADAS"),
    )
    val warningTotalFat = PhraseKey(
        "lookup.package.total_fat",
        note = warningNote("EXCESO EN GRASAS TOTALES"),
    )
    val warningCalories = PhraseKey(
        "lookup.package.calories",
        note = warningNote("EXCESO EN CALORÍAS"),
    )
    val warningSweeteners = PhraseKey(
        "lookup.package.sweeteners",
        note = warningNote("CONTIENE EDULCORANTES"),
    )
    val warningCaffeine = PhraseKey(
        "lookup.package.caffeine",
        note = warningNote("CONTIENE CAFEÍNA"),
    )
    val warningOther = PhraseKey(
        "lookup.package.other",
        note = "Va en la lista de advertencias del envase cuando la base informa una que esta versión de la app no conoce.",
    )
    val labelLawExempt = PhraseKey(
        "lookup.package.law_exempt",
        note = "Se dice y se muestra cuando la ley argentina de octógonos exceptúa al producto. No es un elogio: solo informa.",
    )
    val labelLawNotCovered = PhraseKey(
        "lookup.package.law_not_covered",
        note = "Se dice y se muestra cuando la ley argentina de octógonos no alcanza al producto. No es un elogio: solo informa.",
    )

    val cleared = PhraseKey(
        "lookup.cleared",
        note = "Se dice después de que el usuario confirma borrar, desde Ajustes, los productos y nombres guardados en el teléfono.",
    )

    internal val all: List<PhraseKey> = listOf(
        detailProduct, detailBrand, detailQuantity, detailLaboratory, prescriptionRequired, prescriptionNotRequired,
        sourceFood, sourceNamed, sourceCima, sourceCimaDated, foundWithoutName, notFound, licenseeOnly, noConnection,
        serviceUnavailable, medicineNotFound, medicineNotSearchable, productNotSearchable, cleared,
        packageWarnings, warningSodium, warningSugars, warningSaturatedFat, warningTotalFat, warningCalories,
        warningSweeteners, warningCaffeine, warningOther, labelLawExempt, labelLawNotCovered,
    )

    private fun warningNote(octagon: String) =
        "Una de las advertencias del envase, en una lista separada por comas. En el octógono dice: $octagon."

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        detailProduct.id to "sensescan_lookup_label_product",
        detailBrand.id to "sensescan_lookup_label_brand",
        detailQuantity.id to "sensescan_lookup_label_quantity",
        detailLaboratory.id to "sensescan_lookup_label_laboratory",
        prescriptionRequired.id to "sensescan_lookup_prescription_required",
        prescriptionNotRequired.id to "sensescan_lookup_prescription_not_required",
        sourceFood.id to "sensescan_lookup_detail_source",
        sourceNamed.id to "sensescan_lookup_detail_source_named",
        sourceCima.id to "sensescan_lookup_detail_source_cima",
        sourceCimaDated.id to "sensescan_lookup_detail_source_cima_dated",
        foundWithoutName.id to "sensescan_lookup_found_without_name",
        notFound.id to "sensescan_lookup_not_found",
        cleared.id to "sensescan_lookup_clear_done",
        licenseeOnly.id to "sensescan_lookup_licensee_only",
        noConnection.id to "sensescan_lookup_no_connection",
        serviceUnavailable.id to "sensescan_lookup_service_unavailable",
        medicineNotFound.id to "sensescan_lookup_medicine_not_found",
        medicineNotSearchable.id to "sensescan_lookup_medicine_not_searchable",
        productNotSearchable.id to "sensescan_lookup_product_not_searchable",
        packageWarnings.id to "sensescan_lookup_package_warnings",
        warningSodium.id to "sensescan_lookup_package_sodium",
        warningSugars.id to "sensescan_lookup_package_sugars",
        warningSaturatedFat.id to "sensescan_lookup_package_saturated_fat",
        warningTotalFat.id to "sensescan_lookup_package_total_fat",
        warningCalories.id to "sensescan_lookup_package_calories",
        warningSweeteners.id to "sensescan_lookup_package_sweeteners",
        warningCaffeine.id to "sensescan_lookup_package_caffeine",
        warningOther.id to "sensescan_lookup_package_other",
        labelLawExempt.id to "sensescan_lookup_package_law_exempt",
        labelLawNotCovered.id to "sensescan_lookup_package_law_not_covered",
    )
}

private fun detailNote(value: String): String =
    "Nombre de un dato en los detalles del resultado de una búsqueda de producto, antes de los dos puntos y del valor, " +
        "que es $value. Se lee con los demás detalles."
