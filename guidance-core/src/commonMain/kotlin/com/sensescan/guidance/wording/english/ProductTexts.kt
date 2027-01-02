package com.sensescan.guidance.wording.english

import com.sensescan.guidance.wording.LabelKeys
import com.sensescan.guidance.wording.LookupKeys
import com.sensescan.guidance.wording.PackageTextKeys
import com.sensescan.guidance.wording.PhraseKey
import com.sensescan.guidance.wording.PluralKey
import com.sensescan.guidance.wording.PluralText

/** Personal labels, the product lookup and the text of a package, in English. */
internal val productTexts: Map<PhraseKey, String> = mapOf(
    LabelKeys.spoken to "Your label: %1\$s",
    LabelKeys.named to "%1\$s (your label)",
    LabelKeys.source to "Source: your label",
    LabelKeys.saved to "Name saved",
    LabelKeys.deleted to "Name deleted",
    LabelKeys.errorEmpty to "Type a name.",
    LabelKeys.errorTooLong to "The name can have at most 80 characters.",
    LabelKeys.errorSaveFailed to "The name could not be saved. Try again.",
    LabelKeys.errorDeleteFailed to "The name could not be deleted. Try again.",
    LookupKeys.detailProduct to "Product",
    LookupKeys.detailBrand to "Brand",
    LookupKeys.detailQuantity to "Quantity",
    LookupKeys.detailLaboratory to "Laboratory",
    LookupKeys.prescriptionRequired to "With prescription",
    LookupKeys.prescriptionNotRequired to "Without prescription",
    LookupKeys.sourceFood to "Source: Open Food Facts",
    LookupKeys.sourceNamed to "Source: %1\$s",
    LookupKeys.sourceCima to "Source: CIMA (AEMPS)",
    LookupKeys.sourceCimaDated to "Source: CIMA (AEMPS), package insert updated %1\$s",
    LookupKeys.foundWithoutName to "The database has this product, but without a name",
    LookupKeys.notFound to "Product not found.",
    LookupKeys.cleared to "Saved data deleted.",
    LookupKeys.licenseeOnly to "Product not registered. The prefix of the code corresponds to %1\$s.",
    LookupKeys.noConnection to "No internet connection, the product could not be looked up.",
    LookupKeys.serviceUnavailable to "The product database did not respond. Try again in a moment.",
    LookupKeys.medicineNotFound to "The medicine was not found in CIMA.",
    LookupKeys.medicineNotSearchable to "This medicine cannot be looked up for now: there is only a database of Spanish medicines.",
    LookupKeys.productNotSearchable to "This product cannot be looked up for now.",
    LookupKeys.packageWarnings to "Package warnings",
    LookupKeys.warningSodium to "excess sodium",
    LookupKeys.warningSugars to "excess sugars",
    LookupKeys.warningSaturatedFat to "excess saturated fat",
    LookupKeys.warningTotalFat to "excess total fat",
    LookupKeys.warningCalories to "excess calories",
    LookupKeys.warningSweeteners to "contains sweeteners",
    LookupKeys.warningCaffeine to "contains caffeine",
    LookupKeys.warningOther to "a warning SenseScan does not know",
    LookupKeys.labelLawExempt to "Exempt from the front labeling law",
    LookupKeys.labelLawNotCovered to "Not covered by the front labeling law",
    PackageTextKeys.guidance to "Point the camera at the front of the package",
    PackageTextKeys.cameraRationale to "SenseScan needs camera access to read the text of the package.",
    PackageTextKeys.cameraDenied to "Camera permission was denied. Open this app's system settings and allow the camera to read the text of the package.",
    PackageTextKeys.cameraError to "The camera could not be started. Try again.",
    PackageTextKeys.readError to "The text of the package could not be read.",
    PackageTextKeys.none to "No text found. Try more light or bring the package closer.",
    PackageTextKeys.upsideDown to "The text is upside down: turn the product around.",
    PackageTextKeys.turnClockwise to "The text is turned sideways: turn the product a quarter turn clockwise.",
    PackageTextKeys.turnCounterclockwise to "The text is turned sideways: turn the product a quarter turn counterclockwise.",
    PackageTextKeys.checkOne to "Check at least one line",
    PackageTextKeys.expiryMonth to "Date read from the package: expires in %1\$s",
    PackageTextKeys.expiryDay to "Date read from the package: expires on %1\$s",
    PackageTextKeys.expiryMonthPast to "Date read from the package: expired in %1\$s",
    PackageTextKeys.expiryDayPast to "Date read from the package: expired on %1\$s",
)

internal val productPlurals: Map<PluralKey, PluralText> = mapOf(
    PackageTextKeys.found to PluralText(one = "Found %1\$d line of text. Check it if it is part of the name.", other = "Found %1\$d lines of text. Check the ones that make up the name."),
)
