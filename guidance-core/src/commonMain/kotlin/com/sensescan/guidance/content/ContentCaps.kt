package com.sensescan.guidance.content

/**
 * Flood defences shared by every place a [ScannedContent] is built from attacker-controlled
 * input -- the vCard, MeCard, iCalendar and Wi-Fi text parsers here, and the ML Kit typed-field
 * mapping in `:scanner-android` -- so a hostile code cannot fill the result screen with an
 * unbounded number of fields or one absurdly long one.
 */

/** Maximum entries kept for a list-shaped field (TEL, EMAIL, ADR, ...). */
const val MAX_CONTENT_LIST_ENTRIES = 10

/** Maximum characters kept for any single value. */
const val MAX_CONTENT_VALUE_LENGTH = 500

/** [value] trimmed and cut to [MAX_CONTENT_VALUE_LENGTH] characters, or null when that leaves nothing. */
fun capped(value: String?): String? = value?.trim()?.take(MAX_CONTENT_VALUE_LENGTH)?.takeIf { it.isNotEmpty() }

/** [values] each trimmed and capped, limited to [MAX_CONTENT_LIST_ENTRIES] non-blank entries, in order. */
fun cappedList(values: List<String>): List<String> = values.mapNotNull(::capped).take(MAX_CONTENT_LIST_ENTRIES)
