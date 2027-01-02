package com.sensescan.guidance.wording.english

import com.sensescan.guidance.wording.WordingLanguage
import com.sensescan.guidance.wording.WordingTable

/** Everything SenseScan announces, in English. Each file of this folder holds the texts of some topics. */
internal val englishWording = WordingTable(
    WordingLanguage.ENGLISH,
    phrases = guidanceTexts + nameTexts + resultTexts + detailTexts + outcomeTexts + productTexts,
    plurals = outcomePlurals + productPlurals,
)
