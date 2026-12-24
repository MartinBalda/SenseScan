package com.sensescan.guidance.result

import com.sensescan.guidance.text.PackageExpiry
import com.sensescan.guidance.text.formatPackageExpiry
import com.sensescan.guidance.text.isPackageExpiryPast
import com.sensescan.guidance.wording.PackageTextKeys
import com.sensescan.guidance.wording.ResultWording

/**
 * The line shown (and spoken) above the package-text list for an expiry date read from the
 * package: "Date read from the package: expires in August 2027", "... expires on August 31, 2027",
 * or the "expired" form when [expiry] is already behind the wording's today. The date is formatted
 * with the wording's locale. The date is never saved: the barcode is shared by every pack of the
 * product.
 */
fun packageExpiryLine(wording: ResultWording, expiry: PackageExpiry): String {
    val date = formatPackageExpiry(expiry, wording.locale)
    val past = isPackageExpiryPast(expiry, wording.today)
    val template = when {
        expiry.dayKnown && past -> PackageTextKeys.expiryDayPast
        expiry.dayKnown -> PackageTextKeys.expiryDay
        past -> PackageTextKeys.expiryMonthPast
        else -> PackageTextKeys.expiryMonth
    }
    return wording.text(template, date)
}
