package com.sensescan.guidance.wording.spanish

import com.sensescan.guidance.wording.LabelKeys
import com.sensescan.guidance.wording.LookupKeys
import com.sensescan.guidance.wording.PackageTextKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.PluralKey
import com.sensescan.guidance.wording.PluralText

/** Personal labels, the product lookup and the text of a package, in Spanish. */
internal val productTexts: Map<PhraseKey, String> = mapOf(
    LabelKeys.spoken to "Tu etiqueta: %1\$s",
    LabelKeys.named to "%1\$s (tu etiqueta)",
    LabelKeys.source to "Fuente: tu etiqueta",
    LabelKeys.saved to "Nombre guardado",
    LabelKeys.deleted to "Nombre borrado",
    LabelKeys.errorEmpty to "Escribe un nombre.",
    LabelKeys.errorTooLong to "El nombre puede tener hasta 80 caracteres.",
    LabelKeys.errorSaveFailed to "No se pudo guardar el nombre. Intenta de nuevo.",
    LabelKeys.errorDeleteFailed to "No se pudo borrar el nombre. Intenta de nuevo.",
    LookupKeys.detailProduct to "Producto",
    LookupKeys.detailBrand to "Marca",
    LookupKeys.detailQuantity to "Cantidad",
    LookupKeys.detailLaboratory to "Laboratorio",
    LookupKeys.prescriptionRequired to "Con receta",
    LookupKeys.prescriptionNotRequired to "Sin receta",
    LookupKeys.sourceFood to "Fuente: Open Food Facts",
    LookupKeys.sourceNamed to "Fuente: %1\$s",
    LookupKeys.sourceCima to "Fuente: CIMA (AEMPS)",
    LookupKeys.sourceCimaDated to "Fuente: CIMA (AEMPS), prospecto actualizado el %1\$s",
    LookupKeys.foundWithoutName to "La base tiene este producto, pero sin nombre",
    LookupKeys.notFound to "No se encontró el producto.",
    LookupKeys.cleared to "Datos guardados borrados.",
    LookupKeys.licenseeOnly to "Producto no registrado. El prefijo del código corresponde a %1\$s.",
    LookupKeys.noConnection to "Sin conexión a internet, no se pudo buscar el producto.",
    LookupKeys.serviceUnavailable to "La base de productos no respondió. Intenta de nuevo en un momento.",
    LookupKeys.medicineNotFound to "No se encontró el medicamento en CIMA.",
    LookupKeys.medicineNotSearchable to "Por ahora no se puede buscar este medicamento: solo hay una base de medicamentos de España.",
    LookupKeys.productNotSearchable to "Por ahora no se puede buscar este producto.",
    LookupKeys.packageWarnings to "Advertencias del envase",
    LookupKeys.warningSodium to "exceso en sodio",
    LookupKeys.warningSugars to "exceso en azúcares",
    LookupKeys.warningSaturatedFat to "exceso en grasas saturadas",
    LookupKeys.warningTotalFat to "exceso en grasas totales",
    LookupKeys.warningCalories to "exceso en calorías",
    LookupKeys.warningSweeteners to "contiene edulcorantes",
    LookupKeys.warningCaffeine to "contiene cafeína",
    LookupKeys.warningOther to "una advertencia que SenseScan no conoce",
    LookupKeys.labelLawExempt to "Exceptuado de la ley de etiquetado frontal",
    LookupKeys.labelLawNotCovered to "No alcanzado por la ley de etiquetado frontal",
    PackageTextKeys.guidance to "Apunta la cámara al frente del producto",
    PackageTextKeys.cameraRationale to "SenseScan necesita acceso a la cámara para leer el texto del producto.",
    PackageTextKeys.cameraDenied to "Se denegó el permiso de cámara. Abre los ajustes del sistema de esta app y permite la cámara para leer el texto del producto.",
    PackageTextKeys.cameraError to "No se pudo iniciar la cámara. Inténtalo de nuevo.",
    PackageTextKeys.readError to "No se pudo leer el texto del producto.",
    PackageTextKeys.none to "No se encontró texto. Prueba con más luz o acerca el producto.",
    PackageTextKeys.upsideDown to "El texto está al revés: gira el producto.",
    PackageTextKeys.turnClockwise to "El texto está de costado: gira el producto un cuarto de vuelta en el sentido de las agujas del reloj.",
    PackageTextKeys.turnCounterclockwise to "El texto está de costado: gira el producto un cuarto de vuelta en sentido contrario a las agujas del reloj.",
    PackageTextKeys.checkOne to "Marca al menos una línea",
    PackageTextKeys.expiryMonth to "Fecha leída del producto: vence en %1\$s",
    PackageTextKeys.expiryDay to "Fecha leída del producto: vence el %1\$s",
    PackageTextKeys.expiryMonthPast to "Fecha leída del producto: venció en %1\$s",
    PackageTextKeys.expiryDayPast to "Fecha leída del producto: venció el %1\$s",
)

internal val productPlurals: Map<PluralKey, PluralText> = mapOf(
    PackageTextKeys.found to PluralText(one = "Se encontró %1\$d línea de texto. Márcala si forma el nombre.", other = "Se encontraron %1\$d líneas de texto. Marca las que formen el nombre."),
)
