package com.sensescan.guidance.wording

/**
 * The field names of a scan result's details, one "Name: value" line per field, each read by the
 * screen reader as its own stop. They used to be the
 * `sensescan_content_detail_*` strings of `:ui-android`; [SenseScanWording.legacyAndroidNames]
 * keeps each old name. W10a moved the names from account to the DNI, W10a2 those up to the
 * longitude and W10b the rest, with the Wi-Fi security values. W12 moved the shared `%1$s: %2$s` line template into [OutcomeKeys.detailLine].
 */
object DetailKeys {
    val account = PhraseKey("detail.account", note = fieldNote("la cuenta de un código de verificación en dos pasos, por ejemplo un correo"))
    val address = PhraseKey("detail.address", note = fieldNote("una dirección postal o web, en contactos, enlaces, facturas y licencias de conducir"))
    val amount = PhraseKey("detail.amount", note = fieldNote("un monto con su moneda, en pagos y facturas"))
    val batch = PhraseKey("detail.batch", note = fieldNote("el lote de un producto con código GS1"))
    val beneficiary = PhraseKey("detail.beneficiary", note = fieldNote("quien recibe un pago SEPA o suizo"))
    val bestBefore = PhraseKey("detail.best_before", note = fieldNote("la fecha de consumo preferente de un producto con código GS1"))
    val birthday = PhraseKey("detail.birthday", note = fieldNote("el cumpleaños de un contacto"))
    val city = PhraseKey("detail.city", note = fieldNote("la ciudad del comercio de un código QR de pago"))
    val content = PhraseKey("detail.content", note = fieldNote("el contenido del código tal como se leyó, cuando no hay otro dato"))
    val creditorTaxCode = PhraseKey("detail.creditor_tax_code", note = fieldNote("el código fiscal del ente que cobra un aviso pagoPA de Italia"))
    val cryptoNetwork = PhraseKey("detail.crypto.network", note = fieldNote("la red de un pago con cripto, por ejemplo Bitcoin"))
    val cryptoAddress = PhraseKey("detail.crypto.address", note = fieldNote("la dirección de la billetera que recibe un pago con cripto"))
    val cryptoAddressInvalid = PhraseKey(
        "detail.crypto.address_invalid",
        note = "Valor del dato «Dirección» de un pago con cripto cuando la dirección no es válida. %1\$s es la dirección; no se traduce.",
    )
    val cryptoName = PhraseKey("detail.crypto.name", note = fieldNote("el nombre de quien cobra un pago con cripto"))
    val cryptoWebsite = PhraseKey("detail.crypto.website", note = fieldNote("el sitio web que pide un pago con cripto"))
    val date = PhraseKey("detail.date", note = fieldNote("la fecha de una factura"))
    val description = PhraseKey("detail.description", note = fieldNote("la descripción de un evento de calendario"))
    val dniProcedureNumber = PhraseKey("detail.dni.procedure_number", note = fieldNote("el número de trámite de un DNI argentino"))
    val dniSurnames = PhraseKey("detail.dni.surnames", note = fieldNote("los apellidos de un DNI argentino"))
    val dniGivenNames = PhraseKey("detail.dni.given_names", note = fieldNote("los nombres de un DNI argentino"))
    val dniSex = PhraseKey("detail.dni.sex", note = fieldNote("el sexo, en un DNI, una licencia de conducir, una tarjeta de salud o un código fiscal italiano"))
    val dniDocumentNumber = PhraseKey("detail.dni.document_number", note = fieldNote("el número de documento de un DNI argentino"))
    val dniCopy = PhraseKey("detail.dni.copy", note = fieldNote("el ejemplar de un DNI argentino, una letra como A o B"))
    val dniBirthDate = PhraseKey("detail.dni.birth_date", note = fieldNote("la fecha de nacimiento, en un DNI, una licencia, una tarjeta de salud o un código fiscal italiano"))
    val dniIssueDate = PhraseKey("detail.dni.issue_date", note = fieldNote("la fecha de emisión de un DNI, una licencia de conducir o una tarjeta de salud"))
    val documentType = PhraseKey("detail.document_type", note = fieldNote("el tipo de documento tributario de un timbre chileno, por ejemplo factura o boleta"))
    val domain = PhraseKey("detail.domain", note = fieldNote("el dominio de un enlace, por ejemplo ejemplo.com"))
    val email = PhraseKey("detail.email", note = fieldNote("una dirección de correo electrónico, en contactos y correos"))
    val ends = PhraseKey("detail.ends", note = fieldNote("la fecha y hora en que termina un evento de calendario"))
    val eventTitle = PhraseKey("detail.event_title", note = fieldNote("el título de un evento de calendario"))
    val expires = PhraseKey("detail.expires", note = fieldNote("la fecha de vencimiento de un producto con código GS1"))
    val expiredDate = PhraseKey(
        "detail.expired_date",
        note = "Valor del dato «Vence» de un producto con código GS1 cuando ya venció. %1\$s es la fecha; " +
            "«vencido» se lee justo después.",
    )
    val folio = PhraseKey("detail.folio", note = fieldNote("el folio, o número, de un documento tributario chileno"))
    val format = PhraseKey("detail.format", note = fieldNote("el nombre del formato del código, por ejemplo QR; es la primera línea de todo resultado"))
    val healthNumber = PhraseKey("detail.health_number", note = fieldNote("el número de salud de una tarjeta de salud de Canadá"))
    val healthCardNumber = PhraseKey("detail.health_card_number", note = fieldNote("el número de la tarjeta, en una tarjeta de salud de Canadá"))
    val iban = PhraseKey("detail.iban", note = fieldNote("la cuenta bancaria IBAN de un pago SEPA o suizo"))
    val invoiceNumber = PhraseKey("detail.invoice_number", note = fieldNote("el número de una factura de España"))
    val issuerCuit = PhraseKey("detail.issuer.cuit", note = fieldNote("el CUIT de quien emite una factura de ARCA, en Argentina"))
    val issuerNif = PhraseKey("detail.issuer.nif", note = fieldNote("el NIF de quien emite una factura de España"))
    val issuerRut = PhraseKey("detail.issuer.rut", note = fieldNote("el RUT de quien emite un documento tributario chileno"))
    val italianTaxCode = PhraseKey("detail.italian_tax_code", note = fieldNote("el código fiscal italiano, de letras y números"))
    val item = PhraseKey("detail.item", note = fieldNote("el primer ítem comprado de un documento tributario chileno"))
    val jobTitle = PhraseKey("detail.job_title", note = fieldNote("el cargo de un contacto en su empresa"))
    val latitude = PhraseKey("detail.latitude", note = fieldNote("la latitud de un punto geográfico, un número"))
    val licenseLastName = PhraseKey("detail.license.last_name", note = fieldNote("el apellido en una licencia de conducir"))
    val licenseFirstName = PhraseKey("detail.license.first_name", note = fieldNote("el primer nombre en una licencia de conducir"))
    val licenseMiddleName = PhraseKey("detail.license.middle_name", note = fieldNote("el segundo nombre en una licencia de conducir"))
    val licenseNumber = PhraseKey("detail.license.number", note = fieldNote("el número de una licencia de conducir"))
    val licenseExpiryDate = PhraseKey("detail.license.expiry_date", note = fieldNote("la fecha de vencimiento de una licencia de conducir o una tarjeta de salud"))
    val licenseIssuer = PhraseKey("detail.license.issuer", note = fieldNote("el estado o la provincia que emite una licencia de conducir"))
    val licenseCountry = PhraseKey("detail.license.country", note = fieldNote("el país que emite una licencia de conducir"))
    val location = PhraseKey("detail.location", note = fieldNote("el lugar de un evento de calendario"))
    val longitude = PhraseKey("detail.longitude", note = fieldNote("la longitud de un punto geográfico, un número"))
    val merchant = PhraseKey("detail.merchant", note = fieldNote("el comercio que cobra un pago con código QR"))
    val message = PhraseKey("detail.message", note = fieldNote("un mensaje, en SMS, correos, pagos con cripto o UPI y facturas suizas"))
    val name = PhraseKey("detail.name", note = fieldNote("el nombre de un contacto o de quien tiene una tarjeta de salud"))
    val nationalMedicineCode = PhraseKey("detail.national_medicine_code", note = fieldNote("el código nacional de un medicamento con código GS1"))
    val netWeight = PhraseKey("detail.net_weight", note = fieldNote("el peso neto de un alimento pesado con GS1 DataBar Expanded"))
    val price = PhraseKey("detail.price", note = fieldNote("el precio de un alimento pesado con GS1 DataBar Expanded"))
    val kilograms = PhraseKey("detail.kilograms", note = "Un peso en kilogramos en los detalles. %1\$s es el número, con todos sus decimales. La frase usa su propia unidad en «, peso neto … kg».")
    val network = PhraseKey("detail.network", note = fieldNote("el nombre de una red Wi-Fi"))
    val note = PhraseKey("detail.note", note = fieldNote("una nota guardada en un contacto"))
    val number = PhraseKey("detail.number", note = fieldNote("el número de comprobante de una factura de ARCA, en Argentina"))
    val opensIn = PhraseKey("detail.opens_in", note = fieldNote("el nombre de la app que abre el enlace o el código"))
    val organization = PhraseKey("detail.organization", note = fieldNote("la empresa de un contacto"))
    val pagopaNoticeCode = PhraseKey("detail.pagopa_notice_code", note = fieldNote("el código de aviso de un pago pagoPA de Italia"))
    val phone = PhraseKey("detail.phone", note = fieldNote("un número de teléfono, en contactos, llamadas y SMS"))
    val pointOfSale = PhraseKey("detail.point_of_sale", note = fieldNote("el punto de venta de una factura de ARCA, en Argentina"))
    val productCode = PhraseKey("detail.product_code", note = fieldNote("el código GTIN de un producto con código GS1"))
    val province = PhraseKey("detail.province", note = fieldNote("la provincia que emite una tarjeta de salud de Canadá"))
    val reference = PhraseKey("detail.reference", note = fieldNote("la referencia de un pago SEPA o suizo"))
    val security = PhraseKey("detail.security", note = fieldNote("el tipo de seguridad de una red Wi-Fi, por ejemplo WPA"))
    val serial = PhraseKey("detail.serial", note = fieldNote("el número de serie de un producto con código GS1"))
    val service = PhraseKey("detail.service", note = fieldNote("el servicio de un código de verificación en dos pasos, por ejemplo Google"))
    val starts = PhraseKey("detail.starts", note = fieldNote("la fecha y hora en que empieza un evento de calendario"))
    val subject = PhraseKey("detail.subject", note = fieldNote("el asunto de un correo"))
    val voucherType = PhraseKey("detail.voucher_type", note = fieldNote("el tipo de comprobante de una factura de ARCA, por ejemplo Factura A"))
    val warning = PhraseKey("detail.warning", note = fieldNote("una advertencia sobre un enlace, por ejemplo que no es seguro"))
    val web = PhraseKey("detail.web", note = fieldNote("el sitio web de un contacto"))
    val wifiSecurityOpen = PhraseKey("detail.wifi_security.open", note = wifiSecurityNote("una red sin contraseña"))
    val wifiSecurityWpa = PhraseKey("detail.wifi_security.wpa", note = wifiSecurityNote("una red protegida con WPA; es una sigla"))
    val wifiSecurityWep = PhraseKey("detail.wifi_security.wep", note = wifiSecurityNote("una red protegida con WEP; es una sigla"))
    val wifiSecurityUnknown = PhraseKey("detail.wifi_security.unknown", note = wifiSecurityNote("una red cuya seguridad no se reconoce"))

    internal val all: List<PhraseKey> = listOf(
        account, address, amount, batch, beneficiary, bestBefore, birthday, city, content, creditorTaxCode,
        cryptoNetwork, cryptoAddress, cryptoAddressInvalid, cryptoName, cryptoWebsite, date, description,
        dniProcedureNumber, dniSurnames, dniGivenNames, dniSex, dniDocumentNumber, dniCopy, dniBirthDate, dniIssueDate,
        documentType, domain, email, ends, eventTitle, expires, expiredDate, folio, format, healthNumber, healthCardNumber,
        iban, invoiceNumber, issuerCuit, issuerNif, issuerRut, italianTaxCode, item, jobTitle, latitude,
        licenseLastName, licenseFirstName, licenseMiddleName, licenseNumber, licenseExpiryDate, licenseIssuer, licenseCountry,
        location, longitude, merchant, message, name, nationalMedicineCode, netWeight, price, kilograms, network, note, number, opensIn, organization,
        pagopaNoticeCode, phone, pointOfSale, productCode, province, reference, security, serial, service, starts, subject,
        voucherType, warning, web, wifiSecurityOpen, wifiSecurityWpa, wifiSecurityWep, wifiSecurityUnknown,
    )

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        account.id to "sensescan_content_detail_account",
        address.id to "sensescan_content_detail_address",
        amount.id to "sensescan_content_detail_amount",
        batch.id to "sensescan_content_detail_batch",
        beneficiary.id to "sensescan_content_detail_beneficiary",
        bestBefore.id to "sensescan_content_detail_best_before",
        birthday.id to "sensescan_content_detail_birthday",
        city.id to "sensescan_content_detail_city",
        content.id to "sensescan_content_detail_content",
        creditorTaxCode.id to "sensescan_content_detail_creditor_tax_code",
        cryptoNetwork.id to "sensescan_content_detail_crypto_network",
        cryptoAddress.id to "sensescan_content_detail_crypto_address",
        cryptoAddressInvalid.id to "sensescan_content_detail_crypto_address_invalid",
        cryptoName.id to "sensescan_content_detail_crypto_name",
        cryptoWebsite.id to "sensescan_content_detail_crypto_website",
        date.id to "sensescan_content_detail_date",
        description.id to "sensescan_content_detail_description",
        dniProcedureNumber.id to "sensescan_content_detail_dni_procedure_number",
        dniSurnames.id to "sensescan_content_detail_dni_surnames",
        dniGivenNames.id to "sensescan_content_detail_dni_given_names",
        dniSex.id to "sensescan_content_detail_dni_sex",
        dniDocumentNumber.id to "sensescan_content_detail_dni_document_number",
        dniCopy.id to "sensescan_content_detail_dni_copy",
        dniBirthDate.id to "sensescan_content_detail_dni_birth_date",
        dniIssueDate.id to "sensescan_content_detail_dni_issue_date",
        documentType.id to "sensescan_content_detail_document_type",
        domain.id to "sensescan_content_detail_domain",
        email.id to "sensescan_content_detail_email",
        ends.id to "sensescan_content_detail_ends",
        eventTitle.id to "sensescan_content_detail_event_title",
        expires.id to "sensescan_content_detail_expires",
        expiredDate.id to "sensescan_content_detail_expired_date",
        folio.id to "sensescan_content_detail_folio",
        format.id to "sensescan_content_detail_format",
        healthNumber.id to "sensescan_content_detail_health_number",
        healthCardNumber.id to "sensescan_content_detail_health_card_number",
        iban.id to "sensescan_content_detail_iban",
        invoiceNumber.id to "sensescan_content_detail_invoice_number",
        issuerCuit.id to "sensescan_content_detail_issuer_cuit",
        issuerNif.id to "sensescan_content_detail_issuer_nif",
        issuerRut.id to "sensescan_content_detail_issuer_rut",
        italianTaxCode.id to "sensescan_content_detail_italian_tax_code",
        item.id to "sensescan_content_detail_item",
        jobTitle.id to "sensescan_content_detail_job_title",
        latitude.id to "sensescan_content_detail_latitude",
        licenseLastName.id to "sensescan_content_detail_license_last_name",
        licenseFirstName.id to "sensescan_content_detail_license_first_name",
        licenseMiddleName.id to "sensescan_content_detail_license_middle_name",
        licenseNumber.id to "sensescan_content_detail_license_number",
        licenseExpiryDate.id to "sensescan_content_detail_license_expiry_date",
        licenseIssuer.id to "sensescan_content_detail_license_issuer",
        licenseCountry.id to "sensescan_content_detail_license_country",
        location.id to "sensescan_content_detail_location",
        longitude.id to "sensescan_content_detail_longitude",
        merchant.id to "sensescan_content_detail_merchant",
        message.id to "sensescan_content_detail_message",
        name.id to "sensescan_content_detail_name",
        nationalMedicineCode.id to "sensescan_content_detail_national_medicine_code",
        netWeight.id to "sensescan_content_detail_net_weight",
        price.id to "sensescan_content_detail_price",
        kilograms.id to "sensescan_content_detail_kilograms",
        network.id to "sensescan_content_detail_network",
        note.id to "sensescan_content_detail_note",
        number.id to "sensescan_content_detail_number",
        opensIn.id to "sensescan_content_detail_opens_in",
        organization.id to "sensescan_content_detail_organization",
        pagopaNoticeCode.id to "sensescan_content_detail_pagopa_notice_code",
        phone.id to "sensescan_content_detail_phone",
        pointOfSale.id to "sensescan_content_detail_point_of_sale",
        productCode.id to "sensescan_content_detail_product_code",
        province.id to "sensescan_content_detail_province",
        reference.id to "sensescan_content_detail_reference",
        security.id to "sensescan_content_detail_security",
        serial.id to "sensescan_content_detail_serial",
        service.id to "sensescan_content_detail_service",
        starts.id to "sensescan_content_detail_starts",
        subject.id to "sensescan_content_detail_subject",
        voucherType.id to "sensescan_content_detail_voucher_type",
        warning.id to "sensescan_content_detail_warning",
        web.id to "sensescan_content_detail_web",
        wifiSecurityOpen.id to "sensescan_content_detail_wifi_security_open",
        wifiSecurityWpa.id to "sensescan_content_detail_wifi_security_wpa",
        wifiSecurityWep.id to "sensescan_content_detail_wifi_security_wep",
        wifiSecurityUnknown.id to "sensescan_content_detail_wifi_security_unknown",
    )
}

private fun fieldNote(value: String): String =
    "Nombre de un dato en los detalles del resultado, antes de los dos puntos y del valor, que es $value. " +
        "Se lee con los demás detalles."

private fun wifiSecurityNote(network: String): String =
    "Valor del dato «Seguridad» de una red Wi-Fi, después de los dos puntos, para $network. Se lee con los demás detalles."
