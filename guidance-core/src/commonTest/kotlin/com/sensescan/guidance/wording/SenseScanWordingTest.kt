package com.sensescan.guidance.wording

import com.sensescan.guidance.speech.SpeechEvent
import com.sensescan.guidance.speech.VoiceDirection
import com.sensescan.guidance.wording.WordingLanguage.ENGLISH
import com.sensescan.guidance.wording.WordingLanguage.SPANISH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SenseScanWordingTest {

    private val catalog = SenseScanWording.catalog

    /** The second segment of the W9c result keys: GS1 product data, identity documents and invoices. */
    private val documentAreas = setOf("gs1", "dni", "invoice", "chile", "driver_license", "health_card", "italian_tax_code")

    /** The second segment of the W9d result keys: two-step codes, transport tickets, binary data and provinces. */
    private val lastAreas = setOf("two_factor", "transport_ticket", "binary_data", "province")

    @Test
    fun `the app catalog has every key in every language with matching arguments`() {
        assertEquals(emptyList(), catalog.problems())
    }

    @Test
    fun `every key has a context note for the translator`() {
        val withoutNote = catalog.phraseKeys.filter { it.note.isBlank() }.map { it.id } +
            catalog.pluralKeys.filter { it.note.isBlank() }.map { it.id }
        assertEquals(emptyList(), withoutNote)
    }

    @Test
    fun `every key keeps the Android name it had so old translations carry over`() {
        val ids = catalog.phraseKeys.map { it.id } + catalog.pluralKeys.map { it.id }
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(ids.toSet(), legacy.keys)
        assertEquals(legacy.size, legacy.values.toSet().size, "two keys share an Android name")
        assertTrue(legacy.values.all { it.startsWith("sensescan_") }, "$legacy")
    }

    @Test
    fun `the catalog holds 19 guide cues and 17 format names and 28 ARCA voucher types and 25 document outcomes and 9 personal label phrases and 30 product lookup phrases and 108 result phrases and 85 detail entries and 5 scan hints and 20 notices and 7 image scan outcomes and 8 PDF status phrases and 15 package text phrases and nothing else`() {
        val ids = catalog.phraseKeys.map { it.id } + catalog.pluralKeys.map { it.id }
        val byArea = ids.groupBy { it.substringBefore('.') }.mapValues { it.value.size }
        assertEquals(mapOf("guide" to 19, "format" to 17, "arca" to 28, "document" to 25, "label" to 9, "lookup" to 30, "result" to 108, "detail" to 85, "hint" to 5, "notice" to 20, "image" to 7, "pdf" to 8, "package" to 15), byArea)
        assertEquals((DocumentKeys.plurals + OutcomeKeys.plurals + ImageOutcomeKeys.plurals + PackageTextKeys.plurals).map { it.id }, catalog.pluralKeys.map { it.id })
    }

    @Test
    fun `the document outcomes moved from the Android document strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        (DocumentKeys.all.map { it.id } + DocumentKeys.plurals.map { it.id }).forEach { id ->
            assertTrue(legacy.getValue(id).startsWith("sensescan_document_"), id)
        }
        assertEquals(20, DocumentKeys.all.size)
        assertEquals(5, DocumentKeys.plurals.size)
        assertEquals("sensescan_document_progress_page_unknown", legacy[DocumentKeys.progressPageNoTotal.id])
        assertEquals("sensescan_document_no_code_found", legacy[DocumentKeys.noCode.id])
        assertEquals("sensescan_document_skipped_of_limit", legacy[DocumentKeys.skippedOfLimit.id])
    }

    @Test
    fun `a document outcome reads as Android says it in each language`() {
        assertEquals("Reading page 3 of 12", catalog.text(DocumentKeys.progressPage, ENGLISH, 3, 12))
        assertEquals("Leyendo página 3 de 12", catalog.text(DocumentKeys.progressPage, SPANISH, 3, 12))
        assertEquals("Found in image 4 of the document", catalog.text(DocumentKeys.foundImage, ENGLISH, 4))
        assertEquals("Encontrado en la hoja Ventas, celda B3", catalog.text(DocumentKeys.foundSheetCell, SPANISH, "Ventas", "B3"))
        assertEquals("Found on sheet Stock, cell AB12", catalog.text(DocumentKeys.foundSheetCell, ENGLISH, "Stock", "AB12"))
        assertEquals("Encontrado en la hoja Ventas", catalog.text(DocumentKeys.foundSheet, SPANISH, "Ventas"))
        assertEquals("Found on sheet Stock", catalog.text(DocumentKeys.foundSheet, ENGLISH, "Stock"))
        assertEquals("El PDF tiene contraseña. Ábrelo en otra aplicación, quita la contraseña y vuelve a intentarlo.", catalog.text(DocumentKeys.errorPassword, SPANISH))
        assertEquals("No code found. This document has form fields SenseScan cannot read yet, and a code may be inside them. If you have it printed, scan it with the camera.", catalog.text(DocumentKeys.noCodeFormFields, ENGLISH))
    }

    @Test
    fun `a document plural picks its form by count in each language`() {
        assertEquals("1 page could not be read.", catalog.quantityText(DocumentKeys.skippedPages, ENGLISH, 1, 1))
        assertEquals("3 pages could not be read.", catalog.quantityText(DocumentKeys.skippedPages, ENGLISH, 3, 3))
        assertEquals("No se pudo leer 1 página.", catalog.quantityText(DocumentKeys.skippedPages, SPANISH, 1, 1))
        assertEquals("No se pudieron leer 3 páginas.", catalog.quantityText(DocumentKeys.skippedPages, SPANISH, 3, 3))
        assertEquals("Only the first page was read.", catalog.quantityText(DocumentKeys.limitPages, ENGLISH, 1, 1))
        assertEquals("Se leyeron las primeras 3 páginas.", catalog.quantityText(DocumentKeys.limitPages, SPANISH, 3, 3))
    }

    @Test
    fun `the personal label phrases moved from the Android label strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        LabelKeys.all.forEach { key ->
            assertEquals("sensescan_label_" + key.id.removePrefix("label.").replace('.', '_'), legacy[key.id], key.id)
        }
        assertEquals(9, LabelKeys.all.size)
    }

    @Test
    fun `a personal label phrase reads as Android says it in each language`() {
        assertEquals("Your label: Yerba", catalog.text(LabelKeys.spoken, ENGLISH, "Yerba"))
        assertEquals("Tu etiqueta: Yerba", catalog.text(LabelKeys.spoken, SPANISH, "Yerba"))
        assertEquals("Yerba (tu etiqueta)", catalog.text(LabelKeys.named, SPANISH, "Yerba"))
        assertEquals("Source: your label", catalog.text(LabelKeys.source, ENGLISH))
        assertEquals("Name saved", catalog.text(LabelKeys.saved, ENGLISH))
        assertEquals("Nombre borrado", catalog.text(LabelKeys.deleted, SPANISH))
        assertEquals("The name can have at most 80 characters.", catalog.text(LabelKeys.errorTooLong, ENGLISH))
        assertEquals("No se pudo borrar el nombre. Intenta de nuevo.", catalog.text(LabelKeys.errorDeleteFailed, SPANISH))
    }

    @Test
    fun `the product lookup phrases moved from the Android lookup strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        LookupKeys.all.forEach { key -> assertTrue(legacy.getValue(key.id).startsWith("sensescan_lookup_"), key.id) }
        assertEquals(30, LookupKeys.all.size)
        assertEquals("sensescan_lookup_label_product", legacy[LookupKeys.detailProduct.id])
        assertEquals("sensescan_lookup_detail_source", legacy[LookupKeys.sourceFood.id])
        assertEquals("sensescan_lookup_detail_source_cima_dated", legacy[LookupKeys.sourceCimaDated.id])
        assertEquals("sensescan_lookup_medicine_not_searchable", legacy[LookupKeys.medicineNotSearchable.id])
        assertEquals("sensescan_lookup_clear_done", legacy[LookupKeys.cleared.id])
    }

    @Test
    fun `a product lookup phrase reads as Android says it in each language`() {
        assertEquals("Product", catalog.text(LookupKeys.detailProduct, ENGLISH))
        assertEquals("Laboratorio", catalog.text(LookupKeys.detailLaboratory, SPANISH))
        assertEquals("Source: Open Food Facts", catalog.text(LookupKeys.sourceFood, ENGLISH))
        assertEquals("Fuente: Open Beauty Facts", catalog.text(LookupKeys.sourceNamed, SPANISH, "Open Beauty Facts"))
        assertEquals("Fuente: CIMA (AEMPS), prospecto actualizado el 3 de mayo de 2025", catalog.text(LookupKeys.sourceCimaDated, SPANISH, "3 de mayo de 2025"))
        assertEquals("Product not registered. The prefix of the code corresponds to Arcor.", catalog.text(LookupKeys.licenseeOnly, ENGLISH, "Arcor"))
        assertEquals("Sin receta", catalog.text(LookupKeys.prescriptionNotRequired, SPANISH))
        assertEquals("La base de productos no respondió. Intenta de nuevo en un momento.", catalog.text(LookupKeys.serviceUnavailable, SPANISH))
    }

    @Test
    fun `the payment result phrases moved from the Android content strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        ResultKeys.all.forEach { key -> assertTrue(legacy.getValue(key.id).startsWith("sensescan_content_"), key.id) }
        assertEquals(31, ResultKeys.all.count { it.id.split('.')[1] in setOf("payment", "crypto", "amount") })
        assertEquals("sensescan_content_payment", legacy[ResultKeys.paymentTo.id])
        assertEquals("sensescan_content_payment_amount_generic", legacy[ResultKeys.paymentAmount.id])
        assertEquals("sensescan_content_pagopa_notice", legacy[ResultKeys.pagoPaNotice.id])
        assertEquals("sensescan_content_crypto_network_chain", legacy[ResultKeys.cryptoNetworkChain.id])
        assertEquals("sensescan_content_amount_code", legacy[ResultKeys.amountCode.id])
    }

    @Test
    fun `a payment result phrase reads as Android says it in each language`() {
        assertEquals("Pix payment to Loja", catalog.text(ResultKeys.paymentPix, ENGLISH, "Loja"))
        assertEquals("Pago a Kiosco", catalog.text(ResultKeys.paymentTo, SPANISH, "Kiosco"))
        assertEquals(" for 42 euros", catalog.text(ResultKeys.paymentAmount, ENGLISH, "42 euros"))
        assertEquals(", por 42 euros", catalog.text(ResultKeys.paymentRequestAmount, SPANISH, "42 euros"))
        assertEquals(", Rosario", catalog.text(ResultKeys.paymentCity, SPANISH, "Rosario"))
        assertEquals("Aviso de pago pagoPA", catalog.text(ResultKeys.pagoPaNotice, SPANISH))
        assertEquals(", invalid address ending in 1a2B", catalog.text(ResultKeys.cryptoAddressInvalidEnding, ENGLISH, "1a2B"))
        assertEquals("Pago en Ethereum que arma el sitio shop.example", catalog.text(ResultKeys.cryptoWebsiteRequest, SPANISH, "Ethereum", "shop.example"))
        assertEquals("12,100 US dollars", catalog.text(ResultKeys.amountUsDollars, ENGLISH, "12,100"))
        assertEquals("1.500,50 dólares estadounidenses", catalog.text(ResultKeys.amountUsDollars, SPANISH, "1.500,50"))
        assertEquals("12100 060", catalog.text(ResultKeys.amountCode, SPANISH, "12100", "060"))
    }

    @Test
    fun `the other result sentences moved from the Android content strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(39, ResultKeys.all.count { it.id.split('.')[1] !in setOf("payment", "crypto", "amount") + documentAreas + lastAreas })
        assertEquals("sensescan_content_link_insecure_in_app", legacy[ResultKeys.linkInsecureInApp.id])
        assertEquals("sensescan_content_calendar_event_nameless", legacy[ResultKeys.calendarEventNameless.id])
        assertEquals("sensescan_content_hidden_direction_warning", legacy[ResultKeys.hiddenDirection.id])
        assertEquals("sensescan_content_with_warnings", legacy[ResultKeys.withWarnings.id])
        assertEquals("sensescan_content_itf_payment_note", legacy[ResultKeys.noteItfPayment.id])
    }

    @Test
    fun `a result sentence reads as Android says it in each language`() {
        assertEquals("Link to wa.me, opens in WhatsApp", catalog.text(ResultKeys.linkSecureInApp, ENGLISH, "wa.me", "WhatsApp"))
        assertEquals("Enlace no seguro a example.com", catalog.text(ResultKeys.linkInsecure, SPANISH, "example.com"))
        assertEquals("Red Wi-Fi Casa, con contraseña", catalog.text(ResultKeys.wifiSecured, SPANISH, "Casa"))
        assertEquals(", subject Hi", catalog.text(ResultKeys.messageSubject, ENGLISH, "Hi"))
        assertEquals(", mensaje Hola", catalog.text(ResultKeys.messageBody, SPANISH, "Hola"))
        assertEquals("Map location", catalog.text(ResultKeys.geoPoint, ENGLISH))
        assertEquals("el texto tiene caracteres ocultos.", catalog.text(ResultKeys.hiddenInvisible, SPANISH))
        assertEquals("Link to a.com, QR code. Attention: x.", catalog.text(ResultKeys.withWarnings, ENGLISH, "Link to a.com, QR code", "x."))
        assertEquals("Datos codificados, sin texto para leer", catalog.text(ResultKeys.encoded, SPANISH))
        assertEquals("On invoices, it is usually the payment code.", catalog.text(ResultKeys.noteItfPayment, ENGLISH))
    }

    @Test
    fun `the product and identity document and invoice result sentences moved from the Android content strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(23, ResultKeys.all.count { it.id.split('.')[1] in documentAreas })
        assertEquals("sensescan_content_gs1_with_batch_only", legacy[ResultKeys.gs1WithBatchOnly.id])
        assertEquals("sensescan_content_dni", legacy[ResultKeys.dni.id])
        assertEquals("sensescan_content_chile_document", legacy[ResultKeys.chileDocument.id])
        assertEquals("sensescan_content_health_card_type", legacy[ResultKeys.healthCardType.id])
    }

    @Test
    fun `a product or identity document or invoice result sentence reads as Android says it in each language`() {
        assertEquals(", best before 05/2027", catalog.text(ResultKeys.gs1BestBefore, ENGLISH, "05/2027"))
        assertEquals("Producto, lote L1", catalog.text(ResultKeys.gs1WithBatchOnly, SPANISH, "L1"))
        assertEquals("DNI argentino, PEREZ JUAN", catalog.text(ResultKeys.dni, SPANISH, "PEREZ", "JUAN"))
        assertEquals("Electronic invoice, d, total t, issuer CUIT c", catalog.text(ResultKeys.arcaInvoice, ENGLISH, "d", "t", "c"))
        assertEquals("Boleta electrónica chilena, d, total t, RUT del emisor r", catalog.text(ResultKeys.chileReceipt, SPANISH, "d", "t", "r"))
        assertEquals("Driver's license, Ann Lee", catalog.text(ResultKeys.driverLicense, ENGLISH, "Ann Lee"))
        assertEquals("Tarjeta de salud de Quebec, Ana", catalog.text(ResultKeys.healthCardQuebec, SPANISH, "Ana"))
        assertEquals("Italian tax code", catalog.text(ResultKeys.italianTaxCode, ENGLISH))
    }

    @Test
    fun `the two-step code and transport ticket and binary data and province result sentences moved from the Android content strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(10, ResultKeys.all.count { it.id.split('.')[1] in lastAreas })
        assertEquals("sensescan_content_two_factor_issuer_account", legacy[ResultKeys.twoFactorIssuerAccount.id])
        assertEquals("sensescan_content_two_factor", legacy[ResultKeys.twoFactorPlain.id])
        assertEquals("sensescan_content_two_factor_export", legacy[ResultKeys.twoFactorExport.id])
        assertEquals("sensescan_content_transport_ticket", legacy[ResultKeys.transportTicket.id])
        assertEquals("sensescan_content_transport_ticket_type", legacy[ResultKeys.transportTicketType.id])
        assertEquals("sensescan_content_binary_data", legacy[ResultKeys.binaryData.id])
        assertEquals("sensescan_content_province_quebec", legacy[ResultKeys.provinceQuebec.id])
    }

    @Test
    fun `a two-step code or transport ticket or binary data or province result sentence reads as Android says it in each language`() {
        assertEquals("Two-step verification code for GitHub, account ann", catalog.text(ResultKeys.twoFactorIssuerAccount, ENGLISH, "GitHub", "ann"))
        assertEquals("Código de verificación en dos pasos de GitHub", catalog.text(ResultKeys.twoFactorIssuer, SPANISH, "GitHub"))
        assertEquals("Código de verificación en dos pasos para la cuenta ann", catalog.text(ResultKeys.twoFactorAccount, SPANISH, "ann"))
        assertEquals("Two-step verification code", catalog.text(ResultKeys.twoFactorPlain, ENGLISH))
        assertEquals("Exportación de Google Authenticator; sus claves no se muestran", catalog.text(ResultKeys.twoFactorExport, SPANISH))
        assertEquals("Transport ticket; its data cannot be read as text", catalog.text(ResultKeys.transportTicket, ENGLISH))
        assertEquals("Boleto de transporte", catalog.text(ResultKeys.transportTicketType, SPANISH))
        assertEquals("Datos binarios que no se pueden leer como texto", catalog.text(ResultKeys.binaryData, SPANISH))
        assertEquals("Ontario", catalog.text(ResultKeys.provinceOntario, ENGLISH))
        assertEquals("Quebec", catalog.text(ResultKeys.provinceQuebec, SPANISH))
    }

    @Test
    fun `the detail field names from account to the DNI moved from the Android detail strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        DetailKeys.all.forEach { key -> assertTrue(legacy.getValue(key.id).startsWith("sensescan_content_detail_"), key.id) }
        assertEquals(25, DetailKeys.all.count { it.id < "detail.do" })
        assertEquals("sensescan_content_detail_account", legacy[DetailKeys.account.id])
        assertEquals("sensescan_content_detail_crypto_address_invalid", legacy[DetailKeys.cryptoAddressInvalid.id])
        assertEquals("sensescan_content_detail_dni_birth_date", legacy[DetailKeys.dniBirthDate.id])
    }

    @Test
    fun `a detail field name reads as Android says it in each language`() {
        assertEquals("Address", catalog.text(DetailKeys.address, ENGLISH))
        assertEquals("Monto", catalog.text(DetailKeys.amount, SPANISH))
        assertEquals("Consumo preferente", catalog.text(DetailKeys.bestBefore, SPANISH))
        assertEquals("Creditor tax code", catalog.text(DetailKeys.creditorTaxCode, ENGLISH))
        assertEquals("bc1q (no válida)", catalog.text(DetailKeys.cryptoAddressInvalid, SPANISH, "bc1q"))
        assertEquals("Sitio", catalog.text(DetailKeys.cryptoWebsite, SPANISH))
        assertEquals("Date of birth", catalog.text(DetailKeys.dniBirthDate, ENGLISH))
        assertEquals("Ejemplar", catalog.text(DetailKeys.dniCopy, SPANISH))
    }

    @Test
    fun `the detail field names from the document type to the longitude moved from the Android detail strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        val rest = DetailKeys.all.filter { it.id > "detail.do" && it.id < "detail.m" }
        rest.forEach { key -> assertEquals("sensescan_content_detail_" + key.id.removePrefix("detail.").replace('.', '_'), legacy[key.id]) }
        assertEquals(30, rest.size)
        assertEquals("sensescan_content_detail_issuer_cuit", legacy[DetailKeys.issuerCuit.id])
        assertEquals("sensescan_content_detail_license_expiry_date", legacy[DetailKeys.licenseExpiryDate.id])
        assertEquals("sensescan_content_detail_expired_date", legacy[DetailKeys.expiredDate.id])
    }

    @Test
    fun `a later detail field name reads as Android says it in each language`() {
        assertEquals("Correo electrónico", catalog.text(DetailKeys.email, SPANISH))
        assertEquals("Title", catalog.text(DetailKeys.eventTitle, ENGLISH))
        assertEquals("1 May 2027, expired", catalog.text(DetailKeys.expiredDate, ENGLISH, "1 May 2027"))
        assertEquals("1 de mayo de 2027, vencido", catalog.text(DetailKeys.expiredDate, SPANISH, "1 de mayo de 2027"))
        assertEquals("Format", catalog.text(DetailKeys.format, ENGLISH))
        assertEquals("CUIT del emisor", catalog.text(DetailKeys.issuerCuit, SPANISH))
        assertEquals("Ítem", catalog.text(DetailKeys.item, SPANISH))
        assertEquals("State or province", catalog.text(DetailKeys.licenseIssuer, ENGLISH))
        assertEquals("Segundo nombre", catalog.text(DetailKeys.licenseMiddleName, SPANISH))
        assertEquals("Card number", catalog.text(DetailKeys.healthCardNumber, ENGLISH))
        assertEquals("Código fiscal", catalog.text(DetailKeys.italianTaxCode, SPANISH))
        assertEquals("Longitud", catalog.text(DetailKeys.longitude, SPANISH))
    }

    @Test
    fun `the detail field names from the merchant to the Wi-Fi security moved from the Android detail strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        val last = DetailKeys.all.filter { it.id > "detail.m" }
        last.forEach { key -> assertEquals("sensescan_content_detail_" + key.id.removePrefix("detail.").replace('.', '_'), legacy[key.id]) }
        assertEquals(29, last.size)
        assertEquals("sensescan_content_detail_pagopa_notice_code", legacy[DetailKeys.pagopaNoticeCode.id])
        assertEquals("sensescan_content_detail_wifi_security_unknown", legacy[DetailKeys.wifiSecurityUnknown.id])
    }

    @Test
    fun `a last detail field name reads as Android says it in each language`() {
        assertEquals("Merchant", catalog.text(DetailKeys.merchant, ENGLISH))
        assertEquals("Código nacional del medicamento", catalog.text(DetailKeys.nationalMedicineCode, SPANISH))
        assertEquals("Opens in", catalog.text(DetailKeys.opensIn, ENGLISH))
        assertEquals("Se abre en", catalog.text(DetailKeys.opensIn, SPANISH))
        assertEquals("Punto de venta", catalog.text(DetailKeys.pointOfSale, SPANISH))
        assertEquals("Serial number", catalog.text(DetailKeys.serial, ENGLISH))
        assertEquals("Comienza", catalog.text(DetailKeys.starts, SPANISH))
        assertEquals("Aviso", catalog.text(DetailKeys.warning, SPANISH))
        assertEquals("Abierta", catalog.text(DetailKeys.wifiSecurityOpen, SPANISH))
        assertEquals("Unknown", catalog.text(DetailKeys.wifiSecurityUnknown, ENGLISH))
    }

    @Test
    fun `the live camera hints and notices moved from the Android scan strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(12, NoticeKeys.all.size)
        assertEquals("sensescan_first_time_hint", legacy[NoticeKeys.firstTime.id])
        assertEquals("sensescan_no_code_found_yet_hint", legacy[NoticeKeys.noCodeYet.id])
        assertEquals("sensescan_zoom_in_hint", legacy[NoticeKeys.zoomIn.id])
        assertEquals("sensescan_zoom_out_hint", legacy[NoticeKeys.zoomOut.id])
        assertEquals("sensescan_zoom_normal_hint", legacy[NoticeKeys.zoomNormal.id])
        assertEquals("sensescan_torch_battery_line", legacy[NoticeKeys.torchBattery.id])
        assertEquals("sensescan_camera_permission_rationale", legacy[NoticeKeys.cameraPermissionRationale.id])
        assertEquals("sensescan_camera_permission_denied", legacy[NoticeKeys.cameraPermissionDenied.id])
        assertEquals("sensescan_volume_low", legacy[NoticeKeys.volumeLow.id])
        assertEquals("sensescan_volume_zero", legacy[NoticeKeys.volumeZero.id])
        assertEquals("sensescan_channel_refusal_message", legacy[NoticeKeys.channelRefusal.id])
        assertEquals("sensescan_error_no_camera", legacy[NoticeKeys.noCamera.id])
    }

    @Test
    fun `a live camera hint or notice reads as Android says it in each language`() {
        assertEquals("Zooming in, hold the phone still", catalog.text(NoticeKeys.zoomIn, ENGLISH))
        assertEquals("Vista normal", catalog.text(NoticeKeys.zoomNormal, SPANISH))
        assertEquals("Battery low: 15%", catalog.text(NoticeKeys.torchBattery, ENGLISH, 15))
        assertEquals("Batería baja: 15 %", catalog.text(NoticeKeys.torchBattery, SPANISH, 15))
        assertEquals("El volumen está bajo.", catalog.text(NoticeKeys.volumeLow, SPANISH))
        assertEquals(
            "Camera permission was denied. Open this app's system settings and allow the camera to use live guidance.",
            catalog.text(NoticeKeys.cameraPermissionDenied, ENGLISH),
        )
        assertEquals(
            "Tones, vibration and voice guidance cannot all be off. You would have no guidance.",
            catalog.text(NoticeKeys.channelRefusal, ENGLISH),
        )
        assertEquals("Este dispositivo no tiene cámara trasera. Puedes leer códigos desde una imagen.", catalog.text(NoticeKeys.noCamera, SPANISH))
    }

    @Test
    fun `the outcome sentences and action feedback moved from the Android scan and action strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(11, OutcomeKeys.all.size)
        assertEquals(1, OutcomeKeys.plurals.size)
        (OutcomeKeys.all.map { it.id } + OutcomeKeys.plurals.map { it.id }).forEach { id -> assertTrue(legacy.getValue(id).startsWith("sensescan_"), id) }
        assertEquals("sensescan_decoded_value", legacy[OutcomeKeys.decodedValue.id])
        assertEquals("sensescan_image_scan_result", legacy[OutcomeKeys.imageScan.id])
        assertEquals("sensescan_image_scan_multiple_found", legacy[OutcomeKeys.multipleFound.id])
        assertEquals("sensescan_hidden_character_direction", legacy[OutcomeKeys.hiddenMarkerDirection.id])
        assertEquals("sensescan_wifi_add_failed_message", legacy[OutcomeKeys.wifiAddFailed.id])
        assertEquals("sensescan_image_scan_copied_to_clipboard", legacy[OutcomeKeys.copiedToClipboard.id])
        assertEquals("sensescan_content_detail_line", legacy[OutcomeKeys.detailLine.id])
    }

    @Test
    fun `an outcome sentence or action feedback reads as Android says it in each language`() {
        assertEquals("Scanned: Map location", catalog.text(OutcomeKeys.decodedValue, ENGLISH, "Map location"))
        assertEquals("Escaneado: Producto", catalog.text(OutcomeKeys.imageScan, SPANISH, "Producto"))
        assertEquals("One code found. Choose one.", catalog.quantityText(OutcomeKeys.multipleFound, ENGLISH, 1, 1))
        assertEquals("3 codes found. Choose one.", catalog.quantityText(OutcomeKeys.multipleFound, ENGLISH, 3, 3))
        assertEquals("Se encontró un código. Elige uno.", catalog.quantityText(OutcomeKeys.multipleFound, SPANISH, 1, 1))
        assertEquals("Se encontraron 3 códigos. Elige uno.", catalog.quantityText(OutcomeKeys.multipleFound, SPANISH, 3, 3))
        assertEquals("[cambio de dirección]", catalog.text(OutcomeKeys.hiddenMarkerDirection, SPANISH))
        assertEquals("SenseScan does not make payments or transfers. To pay, open your bank or wallet app and scan the code from there.", catalog.text(OutcomeKeys.paymentNotice, ENGLISH))
        assertEquals("Choose the network Casa in Wi-Fi settings.", catalog.text(OutcomeKeys.wifiChooseNetwork, ENGLISH, "Casa"))
        assertEquals("No hay ninguna app en este teléfono para hacer esto.", catalog.text(OutcomeKeys.noApp, SPANISH))
        assertEquals("Copied to the clipboard.", catalog.text(OutcomeKeys.copiedToClipboard, ENGLISH))
        assertEquals("Dirección: Calle 1", catalog.text(OutcomeKeys.detailLine, SPANISH, "Dirección", "Calle 1"))
    }

    @Test
    fun `the link warnings moved from the Android open-link strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(7, LinkWarningKeys.all.size)
        LinkWarningKeys.all.forEach { key -> assertTrue(legacy.getValue(key.id).startsWith("sensescan_open_link_warning_"), key.id) }
        assertEquals("sensescan_open_link_warning_not_https", legacy[LinkWarningKeys.notHttps.id])
        assertEquals("sensescan_open_link_warning_user_info", legacy[LinkWarningKeys.userInfo.id])
        assertEquals("sensescan_open_link_warning_lookalike_brand", legacy[LinkWarningKeys.lookalikeBrand.id])
    }

    @Test
    fun `a link warning reads as Android says it in each language`() {
        assertEquals("It does not use a secure connection.", catalog.text(LinkWarningKeys.notHttps, ENGLISH))
        assertEquals("Usa una dirección IP en lugar de un nombre.", catalog.text(LinkWarningKeys.ipAddress, SPANISH))
        assertEquals("It hides another address before the '@'.", catalog.text(LinkWarningKeys.userInfo, ENGLISH))
        assertEquals("Esconde otra dirección antes del '@'.", catalog.text(LinkWarningKeys.userInfo, SPANISH))
        assertEquals("Its name includes another domain, paypal.com, before the real one.", catalog.text(LinkWarningKeys.embeddedDomain, ENGLISH, "paypal.com"))
        assertEquals("El nombre se parece a PayPal, pero no es su sitio oficial.", catalog.text(LinkWarningKeys.lookalikeBrand, SPANISH, "PayPal"))
    }

    @Test
    fun `the image scan outcomes and PDF status phrases moved from the Android image and PDF strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(6, ImageOutcomeKeys.all.size)
        assertEquals(1, ImageOutcomeKeys.plurals.size)
        assertEquals(8, PdfStatusKeys.all.size)
        (ImageOutcomeKeys.all.map { it.id } + ImageOutcomeKeys.plurals.map { it.id }).forEach { id -> assertTrue(legacy.getValue(id).startsWith("sensescan_image_scan_"), id) }
        PdfStatusKeys.all.forEach { key -> assertTrue(legacy.getValue(key.id).startsWith("sensescan_pdf_"), key.id) }
        assertEquals("sensescan_image_scan_no_code_found", legacy[ImageOutcomeKeys.noCode.id])
        assertEquals("sensescan_image_scan_shared_count_prefix", legacy[ImageOutcomeKeys.sharedCount.id])
        assertEquals("sensescan_pdf_error_too_large", legacy[PdfStatusKeys.tooLarge.id])
        assertEquals("sensescan_pdf_saved", legacy[PdfStatusKeys.saved.id])
    }

    @Test
    fun `an image scan outcome or PDF status phrase reads as Android says it in each language`() {
        assertEquals("Could not open the image.", catalog.text(ImageOutcomeKeys.openFailed, ENGLISH))
        assertEquals("No se encontró ningún código en la imagen.", catalog.text(ImageOutcomeKeys.noCode, SPANISH))
        assertEquals("Reading the image…", catalog.text(ImageOutcomeKeys.reading, ENGLISH))
        assertEquals("One image was shared; it was read.", catalog.quantityText(ImageOutcomeKeys.sharedCount, ENGLISH, 1, 1))
        assertEquals("3 images were shared; the first one was read.", catalog.quantityText(ImageOutcomeKeys.sharedCount, ENGLISH, 3, 3))
        assertEquals("Se compartió una imagen; se leyó.", catalog.quantityText(ImageOutcomeKeys.sharedCount, SPANISH, 1, 1))
        assertEquals("Se compartieron 3 imágenes; se leyó la primera.", catalog.quantityText(ImageOutcomeKeys.sharedCount, SPANISH, 3, 3))
        assertEquals("Prefijo Lectura cancelada.", catalog.text(ImageOutcomeKeys.sharedJoin, SPANISH, "Prefijo", catalog.text(ImageOutcomeKeys.cancelled, SPANISH)))
        assertEquals("Checking the link…", catalog.text(PdfStatusKeys.checking, ENGLISH))
        assertEquals("El enlace lleva a un documento PDF. Descargando…", catalog.text(PdfStatusKeys.downloading, SPANISH))
        assertEquals("The PDF is too large to download here (limit 20 MB).", catalog.text(PdfStatusKeys.tooLarge, ENGLISH, 20))
        assertEquals("El PDF es demasiado grande para descargarlo aquí (máximo 20 MB).", catalog.text(PdfStatusKeys.tooLarge, SPANISH, 20))
        assertEquals("No hay ninguna app para leer PDF instalada.", catalog.text(PdfStatusKeys.noReader, SPANISH))
        assertEquals("PDF saved to Downloads.", catalog.text(PdfStatusKeys.saved, ENGLISH))
    }

    @Test
    fun `the package text phrases moved from the Android package strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        assertEquals(14, PackageTextKeys.all.size)
        assertEquals(1, PackageTextKeys.plurals.size)
        (PackageTextKeys.all.map { it.id } + PackageTextKeys.plurals.map { it.id }).forEach { id -> assertTrue(legacy.getValue(id).startsWith("sensescan_package_"), id) }
        assertEquals("sensescan_package_text_guidance", legacy[PackageTextKeys.guidance.id])
        assertEquals("sensescan_package_text_found", legacy[PackageTextKeys.found.id])
        assertEquals("sensescan_package_text_turn_counterclockwise", legacy[PackageTextKeys.turnCounterclockwise.id])
        assertEquals("sensescan_package_expiry_day_past", legacy[PackageTextKeys.expiryDayPast.id])
    }

    @Test
    fun `a package text phrase reads as Android says it in each language`() {
        assertEquals("Point the camera at the front of the package", catalog.text(PackageTextKeys.guidance, ENGLISH))
        assertEquals("Camera permission was denied. Open this app's system settings and allow the camera to read the text of the package.", catalog.text(PackageTextKeys.cameraDenied, ENGLISH))
        assertEquals("No se pudo iniciar la cámara. Inténtalo de nuevo.", catalog.text(PackageTextKeys.cameraError, SPANISH))
        assertEquals("Found 1 line of text. Check it if it is part of the name.", catalog.quantityText(PackageTextKeys.found, ENGLISH, 1, 1))
        assertEquals("Found 3 lines of text. Check the ones that make up the name.", catalog.quantityText(PackageTextKeys.found, ENGLISH, 3, 3))
        assertEquals("Se encontró 1 línea de texto. Márcala si forma el nombre.", catalog.quantityText(PackageTextKeys.found, SPANISH, 1, 1))
        assertEquals("Se encontraron 3 líneas de texto. Marca las que formen el nombre.", catalog.quantityText(PackageTextKeys.found, SPANISH, 3, 3))
        assertEquals("The text is turned sideways: turn the product a quarter turn clockwise.", catalog.text(PackageTextKeys.turnClockwise, ENGLISH))
        assertEquals("El texto está al revés: gira el producto.", catalog.text(PackageTextKeys.upsideDown, SPANISH))
        assertEquals("Marca al menos una línea", catalog.text(PackageTextKeys.checkOne, SPANISH))
        assertEquals("Date read from the package: expires in August 2027", catalog.text(PackageTextKeys.expiryMonth, ENGLISH, "August 2027"))
        assertEquals("Fecha leída del producto: venció el 31 de agosto de 2025", catalog.text(PackageTextKeys.expiryDayPast, SPANISH, "31 de agosto de 2025"))
    }

    @Test
    fun `the format names moved from the Android format strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        FormatKeys.all.forEach { key ->
            assertEquals("sensescan_barcode_format_" + key.id.removePrefix("format."), legacy[key.id], key.id)
        }
        assertEquals(17, FormatKeys.all.size)
    }

    @Test
    fun `a format name reads as Android says it in each language`() {
        assertEquals("QR code", catalog.text(FormatKeys.qrCode, ENGLISH))
        assertEquals("Código QR", catalog.text(FormatKeys.qrCode, SPANISH))
        assertEquals("EAN-13 barcode", catalog.text(FormatKeys.ean13, ENGLISH))
        assertEquals("Código de barras EAN-13", catalog.text(FormatKeys.ean13, SPANISH))
        assertEquals("Code", catalog.text(FormatKeys.generic, ENGLISH))
        assertEquals("Código", catalog.text(FormatKeys.generic, SPANISH))
    }

    @Test
    fun `the ARCA voucher types moved from the Android ARCA strings`() {
        val legacy = SenseScanWording.legacyAndroidNames
        ArcaKeys.all.forEach { key ->
            assertEquals("sensescan_arca_" + key.id.removePrefix("arca.").replace('.', '_'), legacy[key.id], key.id)
        }
        assertEquals(28, ArcaKeys.all.size)
    }

    @Test
    fun `an ARCA voucher type reads as Android says it in each language`() {
        assertEquals("Invoice A", catalog.text(ArcaKeys.invoiceA, ENGLISH))
        assertEquals("Factura A", catalog.text(ArcaKeys.invoiceA, SPANISH))
        assertEquals("Export invoice E", catalog.text(ArcaKeys.invoiceE, ENGLISH))
        assertEquals("Factura de exportación E", catalog.text(ArcaKeys.invoiceE, SPANISH))
        assertEquals("Credit note for electronic credit invoice for SMEs C", catalog.text(ArcaKeys.smeCreditNoteC, ENGLISH))
        assertEquals("Nota de crédito de factura de crédito electrónica MiPyME C", catalog.text(ArcaKeys.smeCreditNoteC, SPANISH))
    }

    @Test
    fun `an ARCA voucher code finds its type and an unknown code finds none`() {
        assertEquals(ArcaKeys.invoiceB, ArcaKeys.voucherType("6"))
        assertEquals(ArcaKeys.smeDebitNoteA, ArcaKeys.voucherType("202"))
        assertEquals(null, ArcaKeys.voucherType("5"))
        assertEquals(null, ArcaKeys.voucherType(""))
        assertEquals(ArcaKeys.all.toSet(), ArcaKeys.byVoucherCode.values.toSet())
    }

    @Test
    fun `each speech event and direction has a cue`() {
        SpeechEvent.entries.forEach { event ->
            assertTrue(catalog.text(GuideKeys.of(event), ENGLISH).isNotBlank())
        }
        VoiceDirection.entries.forEach { direction ->
            assertTrue(catalog.text(GuideKeys.direction(direction), SPANISH).isNotBlank())
            assertTrue(catalog.text(GuideKeys.movePhone(direction), SPANISH).isNotBlank())
        }
    }

    @Test
    fun `a cue reads as Android says it in each language`() {
        assertEquals("Scanned", catalog.text(GuideKeys.scanned, ENGLISH))
        assertEquals("Escaneado", catalog.text(GuideKeys.scanned, SPANISH))
        assertEquals("Vibration is turned off in the phone's settings.", catalog.text(GuideKeys.vibrationOff, ENGLISH))
        assertEquals("Acerca el teléfono", catalog.text(GuideKeys.movePhone(VoiceDirection.CLOSER), SPANISH))
    }

    @Test
    fun `the English wording uses American spelling and full forms`() {
        val english = catalog.tables.getValue(ENGLISH)
        val texts = english.phrases.values + english.plurals.values.flatMap { listOf(it.one, it.other) }
        assertEquals(emptyList(), texts.filter { BRITISH_OR_CONTRACTED.containsMatchIn(it) })
    }

    private companion object {
        /** British spellings and words, and contractions, that the en-US wording must not use. */
        val BRITISH_OR_CONTRACTED = Regex(
            "torch|practis|cancell|centre|towards|leaflet|expiry|colour|favour|behaviour|licence|labell|" +
                """analys(e|ed|ing)\b|n't|'d |'re |'ll |it's""",
            RegexOption.IGNORE_CASE,
        )
    }
}
