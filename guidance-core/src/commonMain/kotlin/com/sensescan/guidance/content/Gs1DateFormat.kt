package com.sensescan.guidance.content

/**
 * Formats [date] for [locale] with a full month name (the platform's long date style), the form
 * the tester agreed on for a spoken and shown GS1 expiry/best-before date ("31 August 2027",
 * "31 de agosto de 2027"). [datePattern], when given, replaces that form (Copy passes a numeric one).
 */
expect fun formatGs1Date(date: Gs1Date, locale: PlatformLocale, datePattern: String? = null): String
