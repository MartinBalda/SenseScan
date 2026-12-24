package com.sensescan.ui

/**
 * G6: how long a scan screen holds the announcement of the decoded number while a product lookup
 * is expected to answer. A named product that arrives within it is announced instead of the number;
 * otherwise the number is announced when it expires, as it always was.
 */
internal const val LOOKUP_ANNOUNCE_WAIT_MILLIS = 2000L
