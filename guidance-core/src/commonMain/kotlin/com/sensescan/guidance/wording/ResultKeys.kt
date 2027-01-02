package com.sensescan.guidance.wording

/**
 * What a scan result says, starting with payments: EMV,
 * Pix, UPI, pagoPA, SEPA and Swiss payment requests, crypto links, and amounts with their currency.
 * They were the `sensescan_content_{payment,crypto,amount,pagopa}_*` strings of `:ui-android`;
 * [SenseScanWording.legacyAndroidNames] keeps each old name. Clauses appended to a sentence keep
 * their leading comma or space. W9b added links, Wi-Fi, phone, email, text messages, map locations,
 * contacts, calendar events, the hidden-character warnings, the encoded-data and barcode notes and
 * the templates that join a sentence with its format, note and warnings. W9c added GS1 product data,
 * identity documents and invoices. W9d added two-step verification codes, transport tickets, binary
 * data and the province names of a health card's details.
 */
object ResultKeys {
    val paymentTo = PhraseKey("result.payment.to", note = "Comienzo de la frase de un código QR de pago, por ejemplo de Mercado Pago. %1\$s es el comercio que cobra; pueden seguir la ciudad y el monto.")
    val paymentPix = PhraseKey("result.payment.pix", note = "Como «Pago a», para un código Pix de Brasil. %1\$s es el comercio que cobra; la clave Pix nunca se dice.")
    val paymentUpi = PhraseKey("result.payment.upi", note = "Comienzo de la frase de un código de pago UPI de India. %1\$s es el nombre de quien cobra; puede seguir el monto.")
    val paymentUpiUnnamed = PhraseKey("result.payment.upi_unnamed", note = "Frase de un código de pago UPI de India que no trae el nombre de quien cobra; puede seguir el monto.")
    val pagoPaNotice = PhraseKey("result.payment.pagopa_notice", note = "Frase de un aviso de pago pagoPA de Italia, que no nombra a quien cobra; puede seguir el monto. pagoPA no se traduce.")
    val paymentCity = PhraseKey("result.payment.city", note = clauseNote("a la frase de pago, después del comercio, cuando el código trae la ciudad", "la ciudad"))
    val paymentAmount = PhraseKey("result.payment.amount", note = clauseNote("al final de una frase de pago (QR de pago, Pix, UPI, pagoPA o cripto) cuando trae monto", "el monto con su moneda, por ejemplo 1.500,50 pesos", "un espacio"))
    val paymentRequest = PhraseKey("result.payment.request", note = "Frase de una solicitud de pago SEPA (EPC) o de una factura QR suiza; solo se anuncia, SenseScan nunca paga. %1\$s es quien cobra.")
    val paymentRequestAmount = PhraseKey("result.payment.request_amount", note = clauseNote("a la solicitud de pago cuando trae monto", "el monto con su moneda"))
    val cryptoPayment = PhraseKey("result.crypto.payment", note = cryptoNote("Frase de un enlace de pago con criptomoneda sin destinatario nombrado."))
    val cryptoPaymentTo = PhraseKey("result.crypto.payment_to", note = cryptoNote("Frase de un enlace de pago con criptomoneda.", "%2\$s es el nombre del destinatario que trae el enlace."))
    val cryptoAddressEnding = PhraseKey("result.crypto.address_ending", note = endingNote("la dirección de destino"))
    val cryptoAddressInvalidEnding = PhraseKey("result.crypto.address_invalid_ending", note = endingNote("la dirección de destino, cuando sus dígitos de control no coinciden"))
    val cryptoTokenTransfer = PhraseKey("result.crypto.token_transfer", note = cryptoNote("Frase de un enlace que transfiere un token."))
    val cryptoContractCall = PhraseKey("result.crypto.contract_call", note = cryptoNote("Frase de un enlace que pide autorizar un contrato; aclara que no es un pago."))
    val cryptoContractEnding = PhraseKey("result.crypto.contract_ending", note = endingNote("la dirección del contrato"))
    val cryptoWebsiteRequest = PhraseKey("result.crypto.website_request", note = cryptoNote("Frase de un pago que arma un sitio web.", "%2\$s es ese sitio, por ejemplo shop.example."))
    val cryptoPaymentOtherChain = PhraseKey("result.crypto.payment_other_chain", note = "Frase de un pago en otra red compatible con Ethereum. %1\$s es el número de esa cadena (chain ID).")
    val cryptoAddressName = PhraseKey("result.crypto.address_name", note = clauseNote("a la frase de cripto cuando el destino es un nombre (ENS) y no una dirección", "ese nombre"))
    val cryptoContractFunction = PhraseKey("result.crypto.contract_function", note = cryptoNote("Frase de un enlace que llama a un contrato; aclara que no es un pago."))
    val cryptoContractInvalidEnding = PhraseKey("result.crypto.contract_invalid_ending", note = endingNote("la dirección del contrato, cuando sus dígitos de control no coinciden"))
    val cryptoNetworkChain = PhraseKey("result.crypto.network_chain", note = "Valor del dato de la red en los detalles de un enlace cripto en otra cadena. %1\$s es la red y %2\$s el número de cadena.")
    val amountChileanPesos = PhraseKey("result.amount.chilean_pesos", note = amountNote("pesos chilenos"))
    val amountPesos = PhraseKey("result.amount.pesos", note = amountNote("pesos argentinos"))
    val amountUsDollars = PhraseKey("result.amount.us_dollars", note = amountNote("dólares estadounidenses"))
    val amountBrazilianReais = PhraseKey("result.amount.brazilian_reais", note = amountNote("reales de Brasil"))
    val amountIndianRupees = PhraseKey("result.amount.indian_rupees", note = amountNote("rupias indias"))
    val amountEuros = PhraseKey("result.amount.euros", note = amountNote("euros"))
    val amountSwissFrancs = PhraseKey("result.amount.swiss_francs", note = amountNote("francos suizos"))
    val amountCode = PhraseKey("result.amount.code", note = "Un monto con una moneda que SenseScan no nombra. %1\$s es el monto y %2\$s el código de moneda tal como viene, por ejemplo 060 o BTC.")
    val linkSecure = PhraseKey("result.link.secure", note = "Frase de un enlace web seguro (https). %1\$s es el dominio, por ejemplo mercadopago.com.ar.")
    val linkInsecure = PhraseKey("result.link.insecure", note = "Como «Enlace a», para un enlace web no seguro (http). %1\$s es el dominio.")
    val linkSecureInApp = PhraseKey("result.link.secure_in_app", note = "Como «Enlace a», cuando Android abre el enlace en una app y no en el navegador. %1\$s es el dominio y %2\$s el nombre de la app, por ejemplo WhatsApp.")
    val linkInsecureInApp = PhraseKey("result.link.insecure_in_app", note = "Como «Enlace no seguro a», cuando Android abre el enlace en una app. %1\$s es el dominio y %2\$s el nombre de la app.")
    val opensInApp = PhraseKey("result.opens_in_app", note = clauseNote("a la frase de un GS1 Digital Link o del QR de una factura cuando su dirección se abre en una app y no en el navegador", "el nombre de la app"))
    val wifiSecured = PhraseKey("result.wifi.secured", note = "Frase de un código de red Wi-Fi con contraseña; la contraseña nunca se dice. %1\$s es el nombre de la red.")
    val wifiOpen = PhraseKey("result.wifi.open", note = "Frase de un código de red Wi-Fi abierta, sin contraseña. %1\$s es el nombre de la red.")
    val phone = PhraseKey("result.phone", note = "Frase de un código con un número de teléfono. %1\$s es el número.")
    val email = PhraseKey("result.email", note = "Frase de un código con una dirección de correo; pueden seguir el asunto y el mensaje. %1\$s es la dirección.")
    val sms = PhraseKey("result.sms", note = "Frase de un código que prepara un mensaje de texto (SMS); puede seguir el mensaje. %1\$s es el número.")
    val messageSubject = PhraseKey("result.message.subject", note = clauseNote("a la frase de correo cuando el código trae un asunto", "el asunto"))
    val messageBody = PhraseKey("result.message.body", note = clauseNote("a la frase de correo o de mensaje de texto cuando el código trae el texto del mensaje", "ese texto"))
    val geoPoint = PhraseKey("result.geo_point", note = "Frase de un código con una ubicación en un mapa; las coordenadas no se dicen.")
    val contactNamed = PhraseKey("result.contact.named", note = "Frase de un código con una tarjeta de contacto. %1\$s es el nombre de la persona.")
    val contactNameless = PhraseKey("result.contact.nameless", note = "Frase de un código con una tarjeta de contacto que no trae nombre.")
    val calendarEventNamed = PhraseKey("result.calendar_event.named", note = "Frase de un código con un evento de calendario. %1\$s es el título del evento.")
    val calendarEventNameless = PhraseKey("result.calendar_event.nameless", note = "Frase de un código con un evento de calendario sin título.")
    val unreadablePayment = PhraseKey("result.unreadable_payment", note = "Frase de un código de pago que SenseScan no puede leer; advierte que no se sabe a quién va el dinero.")
    val paymentAmountInvalid = PhraseKey("result.payment.amount_invalid", note = "Advertencia que sigue a «Atención:» cuando un código de pago trae un monto que no se puede leer. Empieza en minúscula y termina en punto.")
    val hiddenInvisible = PhraseKey("result.hidden.invisible", note = "Advertencia que sigue a «Atención:» cuando un texto o un enlace tiene caracteres invisibles. Empieza en minúscula y termina en punto.")
    val hiddenDirection = PhraseKey("result.hidden.direction", note = "Advertencia que sigue a «Atención:» cuando un texto o un enlace tiene caracteres que cambian la dirección de lectura. Empieza en minúscula y termina en punto.")
    val withFormat = PhraseKey("result.with_format", note = "Une la frase del resultado (%1\$s) con el nombre del formato del código (%2\$s), por ejemplo «Enlace a example.com, código QR». Solo cambia si el idioma separa con otro signo.")
    val withNote = PhraseKey("result.with_note", note = "Une el resultado (%1\$s) con una oración que lo explica (%2\$s), que ya termina en punto.")
    val withWarnings = PhraseKey("result.with_warnings", note = "Agrega al resultado (%1\$s) sus advertencias (%2\$s), cada una ya terminada en punto, después de la palabra «Atención».")
    val noteItfPayment = PhraseKey("result.note.itf_payment", note = "Oración que sigue a un código de barras de solo dígitos que parece el código de pago de una factura (ITF o Code 128).")
    val noteTextBarcode = PhraseKey("result.note.text_barcode", note = "Oración que sigue al texto leído de un código de barras de texto (Code 128, Code 39, Code 93, Codabar o ITF): aclara que no es un producto.")
    val encoded = PhraseKey("result.encoded", note = "Se dice en lugar de un texto que parece datos codificados, por ejemplo un QR para iniciar sesión; el texto no se dicta.")
    val noteEncoded = PhraseKey("result.note.encoded", note = "Oración que sigue a «Datos codificados»: explica para qué suele servir ese código.")
    val gs1Product = PhraseKey("result.gs1.product", note = "Comienzo de la frase de un código GS1 de producto (DataMatrix o Digital Link) leído sin conexión; nunca dice «medicamento». Pueden seguir el vencimiento y el lote.")
    val gs1Expires = PhraseKey("result.gs1.expires", note = clauseNote("a la frase de producto GS1 cuando su fecha de vencimiento todavía no pasó", "la fecha"))
    val gs1Expired = PhraseKey("result.gs1.expired", note = clauseNote("a la frase de producto GS1 cuando su fecha de vencimiento ya pasó", "la fecha"))
    val gs1ExpiredWarning = PhraseKey("result.gs1.expired_warning", note = "Advertencia para otra aplicación que usa SenseScan, cuando la fecha de vencimiento del producto ya pasó. %1\$s es la fecha.")
    val gs1BestBefore = PhraseKey("result.gs1.best_before", note = clauseNote("a la frase de producto GS1 cuando trae fecha de consumo preferente", "la fecha"))
    val gs1Batch = PhraseKey("result.gs1.batch", note = clauseNote("a la frase de producto GS1 cuando trae lote", "el lote"))
    val gs1NetWeight = PhraseKey("result.gs1.net_weight", note = clauseNote("al final de la frase de producto GS1 cuando trae peso neto en kilos (DataBar Expanded de alimentos pesados)", "el peso, con todos sus decimales"))
    val gs1Price = PhraseKey("result.gs1.price", note = clauseNote("al final de la frase de producto GS1 cuando trae precio, después del peso", "el precio ya formateado, con la moneda solo si el código la trae"))
    val gs1WithBatchOnly = PhraseKey("result.gs1.with_batch_only", note = "Frase de un producto GS1 con lote y sin ninguna fecha. %1\$s es el lote. En español se arma igual que con fecha: «Producto, lote …».")
    val gs1Unreadable = PhraseKey("result.gs1.unreadable", note = "Frase de un código con forma de GS1 cuyos datos no pasaron la validación; no se dice ninguno de sus datos.")
    val dniType = PhraseKey("result.dni.type", note = typeNote("un DNI argentino", "los nombres"))
    val dni = PhraseKey("result.dni.named", note = "Frase de un DNI argentino leído del código PDF417 del frente. %1\$s son los apellidos y %2\$s los nombres, tal como vienen en el código.")
    val arcaInvoice = PhraseKey("result.invoice.arca", note = invoiceNote("el QR de una factura electrónica argentina (ARCA)", "el CUIT"))
    val spainInvoice = PhraseKey("result.invoice.spain", note = invoiceNote("el QR de verificación de una factura española (VERI*FACTU)", "el NIF"))
    val chileReceipt = PhraseKey("result.chile.receipt", note = invoiceNote("el timbre electrónico del SII (PDF417) de una boleta chilena", "el RUT"))
    val chileInvoice = PhraseKey("result.chile.invoice", note = invoiceNote("el timbre electrónico del SII (PDF417) de una factura chilena", "el RUT"))
    val chileDocument = PhraseKey("result.chile.document", note = invoiceNote("el timbre electrónico del SII (PDF417) de otro documento tributario chileno", "el RUT"))
    val driverLicenseType = PhraseKey("result.driver_license.type", note = typeNote("una licencia de conducir de EE. UU. o Canadá", "el nombre"))
    val driverLicense = PhraseKey("result.driver_license.named", note = personNote("una licencia de conducir de EE. UU. o Canadá"))
    val healthCardType = PhraseKey("result.health_card.type", note = typeNote("una tarjeta de salud de Canadá", "la provincia ni el nombre"))
    val healthCardOntario = PhraseKey("result.health_card.ontario", note = personNote("una tarjeta de salud de Ontario, Canadá"))
    val healthCardQuebec = PhraseKey("result.health_card.quebec", note = personNote("una tarjeta de salud de Quebec, Canadá"))
    val italianTaxCode = PhraseKey("result.italian_tax_code", note = "Frase de un código fiscal italiano (codice fiscale); el código es un dato personal y solo está en los detalles.")
    val twoFactorIssuerAccount = PhraseKey("result.two_factor.issuer_account", note = twoFactorNote("%1\$s es el servicio, por ejemplo GitHub, y %2\$s la cuenta, tal como vienen en el código."))
    val twoFactorIssuer = PhraseKey("result.two_factor.issuer", note = twoFactorNote("Trae solo el servicio: %1\$s es el servicio, por ejemplo GitHub."))
    val twoFactorAccount = PhraseKey("result.two_factor.account", note = twoFactorNote("Trae solo la cuenta: %1\$s es la cuenta, tal como viene en el código."))
    val twoFactorPlain = PhraseKey("result.two_factor.plain", note = twoFactorNote("No trae ni el servicio ni la cuenta. También la usa la ayuda."))
    val twoFactorExport = PhraseKey("result.two_factor.export", note = "Frase de un QR de exportación de Google Authenticator, que lleva varias cuentas y sus claves secretas; no se dice ninguna.")
    val socialChat = PhraseKey("result.social.chat", note = "Frase de un enlace de WhatsApp o Telegram que abre un chat. %1\$s es la app (WhatsApp, Telegram) y %2\$s el número (+ y dígitos) o el usuario (@usuario).")
    val socialChatNameless = PhraseKey("result.social.chat_nameless", note = "Como la anterior, cuando el enlace no dice con quién. %1\$s es la app.")
    val socialGroupInvite = PhraseKey("result.social.group_invite", note = "Frase de un enlace de invitación a un grupo de WhatsApp o Telegram. %1\$s es la app.")
    val socialProfile = PhraseKey("result.social.profile", note = "Frase de un enlace al perfil de una red social. %1\$s es la red (Instagram, TikTok, X) y %2\$s el usuario, por ejemplo @panaderia.lola.")
    val socialProfileNameless = PhraseKey("result.social.profile_nameless", note = "Como la anterior, cuando el enlace no trae un nombre legible, por ejemplo LinkedIn. %1\$s es la red.")
    val socialPage = PhraseKey("result.social.page", note = "Frase de un enlace a la página de una red social. %1\$s es la red (Facebook) y %2\$s el nombre de la página.")
    val socialPageNameless = PhraseKey("result.social.page_nameless", note = "Como la anterior, sin nombre, por ejemplo una página de empresa en LinkedIn. %1\$s es la red.")
    val socialChannel = PhraseKey("result.social.channel", note = "Frase de un enlace a un canal de YouTube. %1\$s es la red y %2\$s el usuario del canal, por ejemplo @panaderialola.")
    val socialChannelNameless = PhraseKey("result.social.channel_nameless", note = "Como la anterior, sin nombre. %1\$s es la red.")
    val socialVideo = PhraseKey("result.social.video", note = "Frase de un enlace a un video de YouTube o TikTok. %1\$s es la red.")
    val socialVideoBy = PhraseKey("result.social.video_by", note = "Como la anterior, cuando el enlace dice de quién es. %1\$s es la red y %2\$s el usuario.")
    val passkeySignIn = PhraseKey("result.passkey_sign_in", note = "Frase del QR que muestra una computadora para iniciar sesión con una clave de paso desde el teléfono; sus números no se dicen. Son tres oraciones: qué es, para qué sirve y que vence.")
    val transportTicket = PhraseKey("result.transport_ticket.data", note = "Frase de un boleto o pasaje de transporte cuyo código guarda datos binarios; esos datos no se dicen.")
    val transportTicketType = PhraseKey("result.transport_ticket.type", note = "Solo el tipo de código, boleto o pasaje de transporte, sin sus datos; lo usa la ayuda.")
    val binaryData = PhraseKey("result.binary_data", note = "Frase de un código que guarda datos binarios, no texto; los datos no se dicen porque no tienen sentido como texto y pueden llevar un nombre.")
    val provinceOntario = PhraseKey("result.province.ontario", note = provinceNote("Ontario"))
    val provinceQuebec = PhraseKey("result.province.quebec", note = provinceNote("Quebec"))

    internal val all: List<PhraseKey> = listOf(
        paymentTo, paymentPix, paymentUpi, paymentUpiUnnamed, pagoPaNotice, paymentCity, paymentAmount,
        paymentRequest, paymentRequestAmount, cryptoPayment, cryptoPaymentTo, cryptoAddressEnding,
        cryptoAddressInvalidEnding, cryptoTokenTransfer, cryptoContractCall, cryptoContractEnding,
        cryptoWebsiteRequest, cryptoPaymentOtherChain, cryptoAddressName, cryptoContractFunction,
        cryptoContractInvalidEnding, cryptoNetworkChain, amountChileanPesos, amountPesos, amountUsDollars,
        amountBrazilianReais, amountIndianRupees, amountEuros, amountSwissFrancs, amountCode,
        linkSecure, linkInsecure, linkSecureInApp, linkInsecureInApp, opensInApp, wifiSecured, wifiOpen, phone,
        email, sms, messageSubject, messageBody, geoPoint, contactNamed, contactNameless, calendarEventNamed,
        calendarEventNameless, unreadablePayment, paymentAmountInvalid, hiddenInvisible, hiddenDirection, withFormat, withNote,
        withWarnings, noteItfPayment, noteTextBarcode, encoded, noteEncoded,
        gs1Product, gs1Expires, gs1Expired, gs1ExpiredWarning, gs1BestBefore, gs1Batch, gs1NetWeight, gs1Price, gs1WithBatchOnly, gs1Unreadable, dniType, dni,
        arcaInvoice, spainInvoice, chileReceipt, chileInvoice, chileDocument, driverLicenseType, driverLicense,
        healthCardType, healthCardOntario, healthCardQuebec, italianTaxCode,
        twoFactorIssuerAccount, twoFactorIssuer, twoFactorAccount, twoFactorPlain, twoFactorExport, passkeySignIn,
        socialChat, socialChatNameless, socialGroupInvite, socialProfile, socialProfileNameless, socialPage, socialPageNameless, socialChannel, socialChannelNameless, socialVideo, socialVideoBy,
        transportTicket, transportTicketType, binaryData, provinceOntario, provinceQuebec,
    )

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        paymentTo.id to "sensescan_content_payment",
        paymentPix.id to "sensescan_content_payment_pix",
        paymentUpi.id to "sensescan_content_payment_upi",
        paymentUpiUnnamed.id to "sensescan_content_payment_upi_unnamed",
        pagoPaNotice.id to "sensescan_content_pagopa_notice",
        paymentCity.id to "sensescan_content_payment_city",
        paymentAmount.id to "sensescan_content_payment_amount_generic",
        paymentRequest.id to "sensescan_content_payment_request",
        paymentRequestAmount.id to "sensescan_content_payment_request_amount",
        cryptoPayment.id to "sensescan_content_crypto_payment",
        cryptoPaymentTo.id to "sensescan_content_crypto_payment_to",
        cryptoAddressEnding.id to "sensescan_content_crypto_address_ending",
        cryptoAddressInvalidEnding.id to "sensescan_content_crypto_address_invalid_ending",
        cryptoTokenTransfer.id to "sensescan_content_crypto_token_transfer",
        cryptoContractCall.id to "sensescan_content_crypto_contract_call",
        cryptoContractEnding.id to "sensescan_content_crypto_contract_ending",
        cryptoWebsiteRequest.id to "sensescan_content_crypto_website_request",
        cryptoPaymentOtherChain.id to "sensescan_content_crypto_payment_other_chain",
        cryptoAddressName.id to "sensescan_content_crypto_address_name",
        cryptoContractFunction.id to "sensescan_content_crypto_contract_function",
        cryptoContractInvalidEnding.id to "sensescan_content_crypto_contract_invalid_ending",
        cryptoNetworkChain.id to "sensescan_content_crypto_network_chain",
        amountChileanPesos.id to "sensescan_content_amount_chilean_pesos",
        amountPesos.id to "sensescan_content_amount_pesos",
        amountUsDollars.id to "sensescan_content_amount_us_dollars",
        amountBrazilianReais.id to "sensescan_content_amount_brazilian_reais",
        amountIndianRupees.id to "sensescan_content_amount_indian_rupees",
        amountEuros.id to "sensescan_content_amount_euros",
        amountSwissFrancs.id to "sensescan_content_amount_swiss_francs",
        amountCode.id to "sensescan_content_amount_code",
        linkSecure.id to "sensescan_content_link_secure",
        linkInsecure.id to "sensescan_content_link_insecure",
        linkSecureInApp.id to "sensescan_content_link_secure_in_app",
        linkInsecureInApp.id to "sensescan_content_link_insecure_in_app",
        opensInApp.id to "sensescan_content_opens_in_app",
        wifiSecured.id to "sensescan_content_wifi_secured",
        wifiOpen.id to "sensescan_content_wifi_open",
        phone.id to "sensescan_content_phone",
        email.id to "sensescan_content_email",
        sms.id to "sensescan_content_sms",
        messageSubject.id to "sensescan_content_message_subject",
        messageBody.id to "sensescan_content_message_body",
        geoPoint.id to "sensescan_content_geo_point",
        contactNamed.id to "sensescan_content_contact_named",
        contactNameless.id to "sensescan_content_contact_nameless",
        calendarEventNamed.id to "sensescan_content_calendar_event_named",
        calendarEventNameless.id to "sensescan_content_calendar_event_nameless",
        unreadablePayment.id to "sensescan_content_unreadable_payment",
        paymentAmountInvalid.id to "sensescan_content_payment_amount_invalid",
        hiddenInvisible.id to "sensescan_content_hidden_invisible_warning",
        hiddenDirection.id to "sensescan_content_hidden_direction_warning",
        withFormat.id to "sensescan_content_with_format",
        withNote.id to "sensescan_content_with_note",
        withWarnings.id to "sensescan_content_with_warnings",
        noteItfPayment.id to "sensescan_content_itf_payment_note",
        noteTextBarcode.id to "sensescan_content_text_barcode_note",
        encoded.id to "sensescan_content_encoded",
        noteEncoded.id to "sensescan_content_encoded_note",
        gs1Product.id to "sensescan_content_gs1_product",
        gs1Expires.id to "sensescan_content_gs1_expires",
        gs1Expired.id to "sensescan_content_gs1_expired",
        gs1ExpiredWarning.id to "sensescan_content_gs1_expired_warning",
        gs1BestBefore.id to "sensescan_content_gs1_best_before",
        gs1Batch.id to "sensescan_content_gs1_batch",
        gs1NetWeight.id to "sensescan_content_gs1_net_weight",
        gs1Price.id to "sensescan_content_gs1_price",
        gs1WithBatchOnly.id to "sensescan_content_gs1_with_batch_only",
        gs1Unreadable.id to "sensescan_content_gs1_unreadable",
        dniType.id to "sensescan_content_dni_type",
        dni.id to "sensescan_content_dni",
        arcaInvoice.id to "sensescan_content_arca_invoice",
        spainInvoice.id to "sensescan_content_spain_invoice",
        chileReceipt.id to "sensescan_content_chile_receipt",
        chileInvoice.id to "sensescan_content_chile_invoice",
        chileDocument.id to "sensescan_content_chile_document",
        driverLicenseType.id to "sensescan_content_driver_license_type",
        driverLicense.id to "sensescan_content_driver_license",
        healthCardType.id to "sensescan_content_health_card_type",
        healthCardOntario.id to "sensescan_content_health_card_ontario",
        healthCardQuebec.id to "sensescan_content_health_card_quebec",
        italianTaxCode.id to "sensescan_content_italian_tax_code",
        twoFactorIssuerAccount.id to "sensescan_content_two_factor_issuer_account",
        twoFactorIssuer.id to "sensescan_content_two_factor_issuer",
        twoFactorAccount.id to "sensescan_content_two_factor_account",
        twoFactorPlain.id to "sensescan_content_two_factor",
        twoFactorExport.id to "sensescan_content_two_factor_export",
        transportTicket.id to "sensescan_content_transport_ticket",
        transportTicketType.id to "sensescan_content_transport_ticket_type",
        binaryData.id to "sensescan_content_binary_data",
        passkeySignIn.id to "sensescan_content_passkey_sign_in",
        socialChat.id to "sensescan_content_social_chat",
        socialChatNameless.id to "sensescan_content_social_chat_nameless",
        socialGroupInvite.id to "sensescan_content_social_group_invite",
        socialProfile.id to "sensescan_content_social_profile",
        socialProfileNameless.id to "sensescan_content_social_profile_nameless",
        socialPage.id to "sensescan_content_social_page",
        socialPageNameless.id to "sensescan_content_social_page_nameless",
        socialChannel.id to "sensescan_content_social_channel",
        socialChannelNameless.id to "sensescan_content_social_channel_nameless",
        socialVideo.id to "sensescan_content_social_video",
        socialVideoBy.id to "sensescan_content_social_video_by",
        provinceOntario.id to "sensescan_content_province_ontario",
        provinceQuebec.id to "sensescan_content_province_quebec",
    )
}

private fun clauseNote(where: String, value: String, starts: String = "coma y espacio"): String =
    "Se agrega $where. %1\$s es $value. Empieza con $starts, que se conserva."

private fun cryptoNote(what: String, more: String = ""): String =
    "$what %1\$s es la red, por ejemplo Bitcoin o Ethereum; no se traduce. $more".trim()

private fun endingNote(address: String): String =
    "Se agrega a la frase de cripto: solo se dicen los últimos 4 caracteres de $address, como con una tarjeta. " +
        "%1\$s son esos 4 caracteres. Empieza con coma y espacio, que se conserva."

private fun amountNote(currency: String): String =
    "Un monto en $currency, dentro de la frase o de los detalles de un pago o una factura. %1\$s es el monto con los separadores del idioma."

private fun invoiceNote(what: String, issuer: String): String =
    "Frase de $what. %1\$s es la fecha, %2\$s el total con su moneda y %3\$s $issuer del emisor; el receptor nunca se dice."

private fun typeNote(what: String, without: String): String =
    "Solo el tipo de documento de $what, sin $without; lo usa la ayuda."

private fun personNote(what: String): String =
    "Frase de $what. %1\$s es el nombre tal como viene en el código; los números y las fechas solo están en los detalles."

private fun twoFactorNote(arguments: String): String =
    "Frase de un código QR que configura una app de autenticación (verificación en dos pasos). " +
        "La clave secreta nunca se dice. $arguments"

private fun provinceNote(name: String): String =
    "Nombre de la provincia canadiense $name, valor del dato «Provincia» en los detalles de una tarjeta de salud."
