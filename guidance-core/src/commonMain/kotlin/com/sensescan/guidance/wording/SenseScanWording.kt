package com.sensescan.guidance.wording

import com.sensescan.guidance.wording.english.englishWording
import com.sensescan.guidance.wording.spanish.spanishWording

/**
 * The wording SenseScan announces, in every language it speaks. Each topic has its keys, with the
 * translators' notes, in one file (`GuideKeys.kt`, `ResultKeys.kt`...), and each language has its
 * texts in one folder (`english`, `spanish`).
 */
object SenseScanWording {

    val catalog: WordingCatalog = WordingCatalog(
        phraseKeys = GuideKeys.all + FormatKeys.all + ArcaKeys.all + DocumentKeys.all +
            LabelKeys.all + LookupKeys.all + ResultKeys.all + DetailKeys.all +
            NoticeKeys.all + OutcomeKeys.all + LinkWarningKeys.all + ImageOutcomeKeys.all +
            PdfStatusKeys.all + PackageTextKeys.all,
        pluralKeys = DocumentKeys.plurals + OutcomeKeys.plurals + ImageOutcomeKeys.plurals + PackageTextKeys.plurals,
        tables = listOf(englishWording, spanishWording),
    )

    /**
     * The Android string name each key had before it moved here, by key id. The spreadsheet
     * tool reads it to carry over translations keyed to the old names («Nombre en Android»).
     */
    val legacyAndroidNames: Map<String, String> =
        GuideKeys.legacyAndroidNames + FormatKeys.legacyAndroidNames + ArcaKeys.legacyAndroidNames +
            DocumentKeys.legacyAndroidNames + LabelKeys.legacyAndroidNames + LookupKeys.legacyAndroidNames +
            ResultKeys.legacyAndroidNames + DetailKeys.legacyAndroidNames + NoticeKeys.legacyAndroidNames +
            OutcomeKeys.legacyAndroidNames + LinkWarningKeys.legacyAndroidNames + ImageOutcomeKeys.legacyAndroidNames +
            PdfStatusKeys.legacyAndroidNames + PackageTextKeys.legacyAndroidNames
}
