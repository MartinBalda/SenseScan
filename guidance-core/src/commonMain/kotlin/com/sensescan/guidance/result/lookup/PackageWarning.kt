package com.sensescan.guidance.result.lookup

import com.sensescan.guidance.wording.LookupKeys
import com.sensescan.guidance.wording.PhraseKey

/**
 * What GS1 Argentina says about the black octagons on the front of a package: the warnings of the
 * Argentine front labelling law, or why a product carries none. The order is the one they are said in.
 *
 * A product without any of these is a product whose company did not load them, never one without octagons:
 * nothing may be said about it. [code] is the stable name a product is saved with on the phone.
 */
enum class PackageWarning(val code: String) {
    EXCESS_SODIUM("excess_sodium"),
    EXCESS_SUGARS("excess_sugars"),
    EXCESS_SATURATED_FAT("excess_saturated_fat"),
    EXCESS_TOTAL_FAT("excess_total_fat"),
    EXCESS_CALORIES("excess_calories"),
    SWEETENERS("sweeteners"),
    CAFFEINE("caffeine"),

    /** An octagon this version does not know: told as such, since leaving it out would hide a warning. */
    OTHER("other"),

    /** The law exempts the product. Not a warning, and not praise either. */
    LAW_EXEMPT("law_exempt"),

    /** The law does not reach the product. Not a warning, and not praise either. */
    LAW_NOT_COVERED("law_not_covered"),
    ;

    companion object {
        /** The warning saved as [code]; one saved by a later version is [OTHER], never lost. */
        fun fromCode(code: String): PackageWarning = entries.firstOrNull { it.code == code } ?: OTHER

        /** The warnings saved as [codes], in their order; several this version does not know are told once. */
        fun fromCodes(codes: List<String>): List<PackageWarning> = codes.map(::fromCode).distinct()
    }
}

/** Whether this says why there are no octagons, instead of naming one. */
internal val PackageWarning.isLawStatus: Boolean
    get() = this == PackageWarning.LAW_EXEMPT || this == PackageWarning.LAW_NOT_COVERED

internal val PackageWarning.phrase: PhraseKey
    get() = when (this) {
        PackageWarning.EXCESS_SODIUM -> LookupKeys.warningSodium
        PackageWarning.EXCESS_SUGARS -> LookupKeys.warningSugars
        PackageWarning.EXCESS_SATURATED_FAT -> LookupKeys.warningSaturatedFat
        PackageWarning.EXCESS_TOTAL_FAT -> LookupKeys.warningTotalFat
        PackageWarning.EXCESS_CALORIES -> LookupKeys.warningCalories
        PackageWarning.SWEETENERS -> LookupKeys.warningSweeteners
        PackageWarning.CAFFEINE -> LookupKeys.warningCaffeine
        PackageWarning.OTHER -> LookupKeys.warningOther
        PackageWarning.LAW_EXEMPT -> LookupKeys.labelLawExempt
        PackageWarning.LAW_NOT_COVERED -> LookupKeys.labelLawNotCovered
    }
