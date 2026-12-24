package com.sensescan.ui.lookup

import com.sensescan.guidance.result.lookup.PROJECT_CONTACT_URL
import com.sensescan.guidance.result.lookup.isLookupableBarcode
import com.sensescan.guidance.result.lookup.parseProductLookupResponse as coreParseProductLookupResponse
import com.sensescan.guidance.result.lookup.productLookupUrl as coreProductLookupUrl
import android.content.Context
import android.content.pm.PackageManager

/**
 * The exact HTTPS request URL for [digits], or null when [isLookupableBarcode] refuses it. The
 * request and its fields live in the core (`OpenFoodFacts.kt`), shared with iOS.
 */
internal fun productLookupUrl(digits: String): String? = coreProductLookupUrl(digits)

/**
 * Open Food Facts asks every client to identify itself as "AppName/Version (contact)". The
 * contact is the project's public address rather than a person's email, because every host
 * app embedding this library sends the same header. [versionName] is the host app's own
 * `PackageInfo.versionName`; null (unavailable) still yields a descriptive, non-blank string
 * rather than an empty header.
 */
internal fun productLookupUserAgent(versionName: String?): String =
    "SenseScan/${versionName ?: "unknown"} (Android; +$PROJECT_CONTACT_URL)"

/**
 * [productLookupUserAgent] resolved from the host app's own [PackageManager], shared by
 * both `ScanActivity` and `ImageScanActivity` so the version lookup lives in one place.
 * `NameNotFoundException` should never happen for this app's own package, but
 * [productLookupUserAgent] copes with a null version name either way.
 */
internal fun productLookupUserAgent(context: Context): String {
    val versionName = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (notFound: PackageManager.NameNotFoundException) {
        null
    }
    return productLookupUserAgent(versionName)
}

/**
 * One Open Food Facts response as this client's result, read by the core
 * (`parseProductLookupResponse` in `OpenFoodFacts.kt`), so Android and iOS read it the same way.
 */
internal fun parseProductLookupResponse(
    httpStatus: Int,
    body: String,
    preferLocalizedName: Boolean,
): ProductLookupResult = coreParseProductLookupResponse(httpStatus, body, preferLocalizedName).toClient()
