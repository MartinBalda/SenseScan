package com.sensescan.guidance.content

private const val MIN_LENGTH = 8
private const val MIN_UNREADABLE = 3
private const val MIN_UNREADABLE_SHARE = 0.10
private const val UIC_TICKET_PREFIX = "#UT"

/**
 * Whether [char] cannot be text: a C0 control other than tab, line feed and carriage return,
 * DEL, a C1 control, or U+FFFD. Ordinary text in any language has none of these.
 */
private fun isUnreadable(char: Char): Boolean =
    (char < ' ' && char != '\t' && char != '\n' && char != '\r') || char in '\u007f'..'\u009f' || char == '�'

/**
 * A payload that is mostly binary (a compressed, signed ticket or document, as ZXing turns its
 * bytes into text), or null when it is text. Binary means at least [MIN_LENGTH] characters, of
 * which at least [MIN_UNREADABLE] and [MIN_UNREADABLE_SHARE] are control characters. A UIC 918.3
 * railway ticket (it starts `#UT`, like the Deutschlandticket) is a transport ticket.
 *
 * Callers try every format that legitimately carries control characters (GS1 separators, AAMVA,
 * health cards) first. Such payloads often carry a person's name, so nothing of them is shown.
 */
fun parseBinaryData(raw: String): ScannedContent.BinaryData? {
    if (raw.length < MIN_LENGTH) return null
    val unreadable = raw.count(::isUnreadable)
    if (unreadable < MIN_UNREADABLE || unreadable < raw.length * MIN_UNREADABLE_SHARE) return null
    return ScannedContent.BinaryData(transportTicket = raw.startsWith(UIC_TICKET_PREFIX))
}
