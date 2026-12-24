package com.sensescan.ui.lookup

import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.lookup.CIMA_HOST as CORE_CIMA_HOST
import com.sensescan.guidance.result.lookup.ProductLookupResult as CoreProductLookupResult
import com.sensescan.guidance.result.lookup.cimaMedicineUrl as coreCimaMedicineUrl
import com.sensescan.guidance.result.lookup.isCimaUrl as coreIsCimaUrl
import com.sensescan.guidance.result.lookup.medicineCacheKey as coreMedicineCacheKey
import com.sensescan.guidance.result.lookup.medicineDisplayName as coreMedicineDisplayName
import com.sensescan.guidance.result.lookup.medicineLeafletLink as coreMedicineLeafletLink
import com.sensescan.guidance.result.lookup.parseMedicineResponse as coreParseMedicineResponse

/*
 * The CIMA (AEMPS) request, its response reading, the leaflet link and the readable name live in
 * the core (`Cima.kt`), shared with iOS. These keep the names this package already calls.
 */

/** The only host CIMA (AEMPS, Spain's official medicines database) is ever asked, and its leaflets linked, on. */
internal const val CIMA_HOST: String = CORE_CIMA_HOST

/** The key space medicines use in [ProductCache], so a national code never collides with a barcode. */
internal fun medicineCacheKey(cn: String): String = coreMedicineCacheKey(cn)

/** The exact HTTPS request URL for the six digit national code [cn], or null when it is not six digits. */
internal fun cimaMedicineUrl(cn: String): String? = coreCimaMedicineUrl(cn)

/** True for an `https` address whose host is exactly [CIMA_HOST], with no user info. */
internal fun isCimaUrl(url: String): Boolean = coreIsCimaUrl(url)

/** One CIMA response for [cn] as this client's result; never a fabricated medicine. */
internal fun parseMedicineResponse(httpStatus: Int, body: String, cn: String): ProductLookupResult =
    coreParseMedicineResponse(httpStatus, body, cn).toClient()

/** The leaflet as a [ScannedContent.WebLink] for the open-link confirmation, or null unless it is a CIMA address. */
internal fun medicineLeafletLink(medicine: ProductLookupResult.MedicineFound): ScannedContent.WebLink? =
    with(medicine) {
        coreMedicineLeafletLink(CoreProductLookupResult.MedicineFound(name, laboratory, requiresPrescription, leafletUrl, leafletDateMillis))
    }

/** CIMA's capitalized medicine name in readable case ("Enalapril Cinfa 10 mg comprimidos"). */
internal fun medicineDisplayName(raw: String): String = coreMedicineDisplayName(raw)
