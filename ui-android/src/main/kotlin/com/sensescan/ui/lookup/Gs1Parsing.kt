package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.parseGs1Response as coreParseGs1Response

/**
 * One GS1 Argentina `ConsultaGTIN` response as this client's result, read by the core
 * (`parseGs1Response` in `Gs1Argentina.kt`), so Android and iOS read it the same way. The sign-in
 * and the request stay in [Gs1ArgentinaApi].
 */
internal fun parseGs1Response(httpStatus: Int, body: String): ProductLookupResult =
    coreParseGs1Response(httpStatus, body).toClient()
