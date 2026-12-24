package com.sensescan.sample

import com.sensescan.ui.ScanWarning
import com.sensescan.ui.ScanWarningKind
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pure JVM logic, like [SpeechStatusAnnouncementTest]: no Robolectric needed. */
class LastResultWarningsTest {

    private val line = { message: String -> "Warning: $message" }

    @Test
    fun `a result without warnings is shown unchanged`() {
        assertEquals("Last result: Link to example.com, QR code", lastResultWithWarnings("Last result: Link to example.com, QR code", emptyList(), line))
    }

    @Test
    fun `each warning gets its own line under the result, in order`() {
        val warnings = listOf(
            ScanWarning(ScanWarningKind.NOT_HTTPS, "It does not use a secure connection."),
            ScanWarning(ScanWarningKind.UNUSUAL_PORT, "It uses an unusual port."),
        )

        assertEquals(
            "Last result: Unsecured link\nWarning: It does not use a secure connection.\nWarning: It uses an unusual port.",
            lastResultWithWarnings("Last result: Unsecured link", warnings, line),
        )
    }
}
