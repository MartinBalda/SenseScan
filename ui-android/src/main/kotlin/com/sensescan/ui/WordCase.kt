package com.sensescan.ui

import com.sensescan.guidance.result.personDisplayName as corePersonDisplayName

/**
 * A person's name as read from an identity document, for the screen and the voice: the shared
 * core `personDisplayName`. A name all in capitals gets a capital at the start of each word, also
 * after a hyphen or an apostrophe; a name with any lower-case letter is kept as written.
 */
fun personDisplayName(raw: String): String = corePersonDisplayName(raw)
