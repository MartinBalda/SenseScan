package com.sensescan.ui

/**
 * [text] ending in a period, so TalkBack pauses after it as after any sentence (on the home screen and on the camera and image results). A text that
 * already ends in a period, question mark, exclamation mark or ellipsis is left alone, so no sign
 * is ever doubled. The sample app keeps its own copy for the home screen's last result line.
 */
internal fun endSentence(text: String): String =
    if (text.trimEnd().lastOrNull() in setOf('.', '?', '!', '…')) text else text.trimEnd() + "."
