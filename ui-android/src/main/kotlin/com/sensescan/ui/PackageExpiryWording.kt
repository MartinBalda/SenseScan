package com.sensescan.ui

import android.content.res.Resources
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.result.packageExpiryLine as corePackageExpiryLine
import com.sensescan.guidance.text.PackageExpiry

/**
 * The line shown (and spoken) above the package-text list for an expiry date read from the
 * package: "Date read from the package: expires in August 2027", "... expires on August 31, 2027",
 * or the "expired" form when [expiry] is already behind [today]. The date is never saved: the
 * barcode is shared by every pack of the product. An adapter over the shared core
 * `packageExpiryLine`, formatted with the configuration's first locale.
 */
fun packageExpiryLine(
    resources: Resources,
    expiry: PackageExpiry,
    today: Gs1Date = todayAsGs1Date(),
): String = corePackageExpiryLine(resources.resultWording(today), expiry)
