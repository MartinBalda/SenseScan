package com.sensescan.guidance.result

import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.SenseScanWording
import com.sensescan.guidance.wording.WordingLanguage

/** The outcome when one picture holds [count] codes and the person picks one, in [language]. */
fun severalCodesMessage(language: WordingLanguage, count: Int): String =
    SenseScanWording.catalog.quantityText(OutcomeKeys.multipleFound, language, count, count)
