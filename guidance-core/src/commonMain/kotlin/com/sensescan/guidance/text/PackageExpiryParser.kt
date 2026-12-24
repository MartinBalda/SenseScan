package com.sensescan.guidance.text

import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.formatGs1Date
import com.sensescan.guidance.content.isExpired
import com.sensescan.guidance.content.isRealCalendarDate
import com.sensescan.guidance.content.PlatformLocale
import com.sensescan.guidance.content.languageOf

/**
 * An expiry date read from the text printed on a package. [day] is null when the package only
 * prints a month ("VTO 08/2027"); such a date is good through the end of that month.
 */
data class PackageExpiry(val year: Int, val month: Int, val day: Int?) {
    val dayKnown: Boolean get() = day != null
}

private const val FIRST_YEAR = 2000
private const val LAST_YEAR = 2099

private val KEYWORDS = Regex(
    """(?<![A-Z0-9])(?:VTO|VENCE|VENC|VENCTO|VENCIMIENTO|CAD|CADUCIDAD|CADUCA|CONSUMIR|ANTES DEL?|EXP|EXPIRY|""" +
        """EXPIRES|EXPIRATION|BEST BEFORE|BEST BY|BBE|BB|USE BY|VAL|VALIDADE|VALIDEZ)(?![A-Z])""",
)

/** Words that introduce a production date: never an expiry date. */
private val PRODUCTION_KEYWORDS = Regex(
    """(?<![A-Z0-9])(?:FAB\.? ?EM|ELABORACION|ELABORADO|ELAB|FABRICACION|FABRICACAO|FAB|ENVASADO|ENV|MFG|MFD|""" +
        """PRODUCED|PROD)(?![A-Z])""",
)

private val MONTHS: Map<String, Int> = mapOf(
    // Spanish
    "ENERO" to 1, "ENE" to 1, "FEBRERO" to 2, "MARZO" to 3, "ABRIL" to 4, "ABR" to 4, "MAYO" to 5,
    "JUNIO" to 6, "JULIO" to 7, "AGOSTO" to 8, "AGO" to 8, "SEPTIEMBRE" to 9, "SETIEMBRE" to 9,
    "OCTUBRE" to 10, "NOVIEMBRE" to 11, "DICIEMBRE" to 12, "DIC" to 12,
    // English
    "JANUARY" to 1, "JAN" to 1, "FEBRUARY" to 2, "FEB" to 2, "MARCH" to 3, "MAR" to 3, "APRIL" to 4, "APR" to 4,
    "MAY" to 5, "JUNE" to 6, "JUN" to 6, "JULY" to 7, "JUL" to 7, "AUGUST" to 8, "AUG" to 8,
    "SEPTEMBER" to 9, "SEPT" to 9, "SEP" to 9, "OCTOBER" to 10, "OCT" to 10, "NOVEMBER" to 11, "NOV" to 11,
    "DECEMBER" to 12, "DEC" to 12,
    // Portuguese
    "JANEIRO" to 1, "FEVEREIRO" to 2, "FEV" to 2, "MARCO" to 3, "MAIO" to 5, "MAI" to 5, "JUNHO" to 6,
    "JULHO" to 7, "SETEMBRO" to 9, "SET" to 9, "OUTUBRO" to 10, "OUT" to 10, "NOVEMBRO" to 11,
    "DEZEMBRO" to 12, "DEZ" to 12,
)

private const val NOT_PART_OF_LONGER_NUMBER_BEFORE = """(?<![\d/.\-])"""
private const val NOT_PART_OF_LONGER_NUMBER_AFTER = """(?!\d|[/.\-]\d)"""

private val ISO_DATE = Regex(
    NOT_PART_OF_LONGER_NUMBER_BEFORE + """(\d{4})[-/.](\d{1,2})(?:[-/.](\d{1,2}))?""" + NOT_PART_OF_LONGER_NUMBER_AFTER,
)
private val FULL_DATE = Regex(
    NOT_PART_OF_LONGER_NUMBER_BEFORE + """(\d{1,2})([/.\-])(\d{1,2})\2(\d{4}|\d{2})""" + NOT_PART_OF_LONGER_NUMBER_AFTER,
)
private val MONTH_YEAR = Regex(
    NOT_PART_OF_LONGER_NUMBER_BEFORE + """(\d{1,2})([/.\-])(\d{4}|\d{2})""" + NOT_PART_OF_LONGER_NUMBER_AFTER,
)
private val MONTH_SPACE_YEAR = Regex(
    NOT_PART_OF_LONGER_NUMBER_BEFORE + """(\d{1,2}) (\d{4})""" + NOT_PART_OF_LONGER_NUMBER_AFTER,
)
private val NAMED_MONTH = Regex(
    """(?<![A-Z0-9])(?:(\d{1,2}) ?(?:DE )?)?(${MONTHS.keys.sortedByDescending { it.length }.joinToString("|")})""" +
        """(?![A-Z])[ .,\-/]*(?:DE |DEL )?(\d{4}|\d{2})(?!\d)""",
)

/**
 * Finds the expiry date in the recognized [lines] (in reading order), or null.
 *
 * Conservative on purpose: it is announced to a blind user as a fact about their food or
 * medicine. A date is only taken when an expiry keyword (VTO, VENCE, CAD, EXP, BEST BEFORE, USE
 * BY, VAL, VALIDADE... in Spanish, English or Portuguese) precedes it on the same line, or ends
 * the line just before it; a bare date, a lot number, a price or a phone number gives nothing.
 * Two-digit years are 20xx. With `nn/nn/yy`, a first number above 12 is the day, day-then-month is
 * preferred, and month-then-day is used only when day-then-month is impossible.
 */
fun findPackageExpiry(lines: List<String>): PackageExpiry? {
    val normalized = lines.map(::normalize)
    for ((index, line) in normalized.withIndex()) {
        val clusters = keywordClusters(line)
        for ((position, cluster) in clusters.withIndex()) {
            // A production keyword alone never leads to an expiry date, here or on the next line.
            val expiryAt = cluster.kinds.indexOf(KeywordKind.EXPIRY)
            if (expiryAt < 0) continue
            val segmentEnd = clusters.getOrNull(position + 1)?.start ?: line.length
            val segment = line.substring(cluster.end, segmentEnd)
            val own = datesIn(segment)
            if (own.isNotEmpty()) {
                pick(cluster.kinds, expiryAt, own)?.let { return it }
                continue
            }
            // No date of its own: the next line only when the keyword ends this one.
            if (segment.any { it.isLetterOrDigit() }) continue
            val next = normalized.getOrNull(index + 1) ?: continue
            if (KEYWORDS.containsMatchIn(next) || PRODUCTION_KEYWORDS.containsMatchIn(next)) continue
            val below = datesIn(next)
            if (below.isNotEmpty()) pick(cluster.kinds, expiryAt, below)?.let { return it }
        }
    }
    return null
}

private enum class KeywordKind { EXPIRY, PRODUCTION }

private class KeywordCluster(val start: Int, val end: Int, val kinds: List<KeywordKind>)

/**
 * The keywords of [line] in order, with the ones written side by side ("ELAB. VTO.") grouped: they
 * name columns, and the dates that follow map to them by order. Neighbours of the same kind
 * ("CONSUMIR ANTES DE") are one keyword.
 */
private fun keywordClusters(line: String): List<KeywordCluster> {
    val found = (
        KEYWORDS.findAll(line).map { it.range to KeywordKind.EXPIRY } +
            PRODUCTION_KEYWORDS.findAll(line).map { it.range to KeywordKind.PRODUCTION }
        ).sortedBy { it.first.first }.toList()
    val clusters = ArrayList<KeywordCluster>()
    var lastEnd = -1
    for ((range, kind) in found) {
        if (range.first <= lastEnd) continue
        val previous = clusters.lastOrNull()
        val joined = previous != null && line.substring(previous.end, range.first).none { it.isLetterOrDigit() }
        if (joined && previous != null) {
            val kinds = if (previous.kinds.last() == kind) previous.kinds else previous.kinds + kind
            clusters[clusters.lastIndex] = KeywordCluster(previous.start, range.last + 1, kinds)
        } else {
            clusters.add(KeywordCluster(range.first, range.last + 1, listOf(kind)))
        }
        lastEnd = range.last
    }
    return clusters
}

/**
 * The date for the expiry keyword at [expiryAt] among [kinds]: the first date for a lone keyword,
 * the date in the same column otherwise; null when columns and dates do not pair up one to one.
 */
private fun pick(kinds: List<KeywordKind>, expiryAt: Int, dates: List<PackageExpiry>): PackageExpiry? =
    if (kinds.size == 1) dates.first() else dates.takeIf { it.size == kinds.size }?.get(expiryAt)

/** [text] in Unicode canonical decomposition (NFD), so accents become separate combining marks. */
internal expect fun canonicalDecompositionOf(text: String): String

/** [locale]'s full name of [month] (1 to 12) in [year], in the form used inside a date ("agosto", "August"); empty when the platform has none. */
internal expect fun longMonthNameOf(year: Int, month: Int, locale: PlatformLocale): String

private fun normalize(raw: String): String =
    canonicalDecompositionOf(raw.uppercase())
        .replace(Regex("""\p{M}+"""), "")
        .replace(Regex("""\s+"""), " ")

/** Every valid date in [text], in reading order. */
private fun datesIn(text: String): List<PackageExpiry> {
    val candidates = buildList {
        ISO_DATE.findAll(text).forEach { m -> isoDate(m)?.let { add(m.range to it) } }
        FULL_DATE.findAll(text).forEach { m -> fullDate(m)?.let { add(m.range to it) } }
        MONTH_YEAR.findAll(text).forEach { m -> monthYear(m)?.let { add(m.range to it) } }
        MONTH_SPACE_YEAR.findAll(text).forEach { m -> monthSpaceYear(m)?.let { add(m.range to it) } }
        NAMED_MONTH.findAll(text).forEach { m -> namedMonth(m)?.let { add(m.range to it) } }
    }.sortedBy { it.first.first }
    val result = ArrayList<PackageExpiry>()
    var lastEnd = -1
    for ((range, date) in candidates) {
        if (range.first <= lastEnd) continue
        result.add(date)
        lastEnd = range.last
    }
    return result
}

private fun year(text: String): Int? {
    val value = text.toInt()
    val full = if (text.length == 2) FIRST_YEAR + value else value
    return full.takeIf { it in FIRST_YEAR..LAST_YEAR }
}

private fun build(year: Int, month: Int, day: Int?): PackageExpiry? {
    if (month !in 1..12) return null
    if (day != null && !isRealCalendarDate(year, month, day)) return null
    return PackageExpiry(year, month, day)
}

private fun isoDate(m: MatchResult): PackageExpiry? {
    val year = year(m.groupValues[1]) ?: return null
    return build(year, m.groupValues[2].toInt(), m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt())
}

private fun fullDate(m: MatchResult): PackageExpiry? {
    val first = m.groupValues[1].toInt()
    val second = m.groupValues[3].toInt()
    val year = year(m.groupValues[4]) ?: return null
    // Day then month wins; month then day only when day then month cannot be a date.
    return build(year, second, first) ?: if (first <= 12) build(year, first, second) else null
}

private fun monthYear(m: MatchResult): PackageExpiry? {
    val yearText = m.groupValues[3]
    // "12.50" is a price: with a dot only a four-digit year makes a month/year.
    if (m.groupValues[2] == "." && yearText.length == 2) return null
    val year = year(yearText) ?: return null
    return build(year, m.groupValues[1].toInt(), null)
}

private fun monthSpaceYear(m: MatchResult): PackageExpiry? {
    val year = year(m.groupValues[2]) ?: return null
    return build(year, m.groupValues[1].toInt(), null)
}

private fun namedMonth(m: MatchResult): PackageExpiry? {
    val month = MONTHS[m.groupValues[2]] ?: return null
    val year = year(m.groupValues[3]) ?: return null
    val dayText = m.groupValues[1]
    if (dayText.isEmpty()) return build(year, month, null)
    // A day that is not a real day of that month spoils the whole reading.
    return build(year, month, dayText.toInt())
}

/** "agosto de 2027" for a month-only date, the GS1-style long date ("31 de agosto de 2027") when the day is known. */
fun formatPackageExpiry(expiry: PackageExpiry, locale: PlatformLocale): String {
    val day = expiry.day
    if (day != null) return formatGs1Date(Gs1Date(expiry.year, expiry.month, day), locale)
    val monthName = longMonthNameOf(expiry.year, expiry.month, locale)
    val language = languageOf(locale)
    return if (language == "es" || language == "pt") {
        "$monthName de ${expiry.year}"
    } else {
        "$monthName ${expiry.year}"
    }
}

/** Whether [expiry] has already passed on [today]: a month-only date is good through that month's end. */
fun isPackageExpiryPast(expiry: PackageExpiry, today: Gs1Date): Boolean {
    val day = expiry.day
    if (day != null) return isExpired(Gs1Date(expiry.year, expiry.month, day), today)
    if (expiry.year != today.year) return expiry.year < today.year
    return expiry.month < today.month
}
