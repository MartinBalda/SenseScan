package com.sensescan.guidance.wording.spanish

import com.sensescan.guidance.wording.WordingLanguage
import com.sensescan.guidance.wording.WordingTable

/** Everything SenseScan announces, in Spanish. Each file of this folder holds the texts of some topics. */
internal val spanishWording = WordingTable(
    WordingLanguage.SPANISH,
    phrases = guidanceTexts + nameTexts + resultTexts + detailTexts + outcomeTexts + productTexts,
    plurals = outcomePlurals + productPlurals,
)
