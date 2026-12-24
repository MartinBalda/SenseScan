package com.sensescan.sample

import com.sensescan.ui.ScanDni
import com.sensescan.ui.ScanResult
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Pure JVM logic, like [LastResultWarningsTest]. Every value is synthetic. */
class LastResultTextTest {

    private val dni = ScanDni(
        procedureNumber = "00000000001",
        surnames = "PEREZ GOMEZ",
        givenNames = "ANA LUCIA",
        sex = "F",
        documentNumber = "10000001",
        copyLetter = "A",
        birthDate = LocalDate.of(1990, 2, 1),
        issueDate = LocalDate.of(2020, 4, 3),
    )

    private fun textFor(result: ScanResult) = lastResultTextFor(
        result,
        dniLine = { "Last result: Argentine DNI, ${it.surnames} ${it.givenNames}" },
        descriptionLine = { "Last result: $it" },
        labelLine = { format, value -> "Last result: $format: $value" },
    )

    @Test
    fun `a DNI shows its type and names, never its numbers`() {
        val result = ScanResult(
            value = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020",
            formatName = "PDF417 code",
            description = "Argentine DNI, PEREZ GOMEZ ANA LUCIA, PDF417 code",
            dni = dni,
        )

        val text = textFor(result)

        assertEquals("Last result: Argentine DNI, PEREZ GOMEZ ANA LUCIA.", text)
        assertFalse(text.contains("10000001") || text.contains("00000000001"), text)
    }

    @Test
    fun `any other result keeps its description, or its format and value`() {
        assertEquals("Last result: Link to example.com, QR code.", textFor(ScanResult("v", "QR code", "Link to example.com, QR code")))
        assertEquals("Last result: QR code: v.", textFor(ScanResult("v", "QR code")))
    }

    @Test
    fun `the line ends as a sentence, so a screen reader pauses after it, without doubling a final sign`() {
        assertEquals("Last result: Yerba mate 500 g.", textFor(ScanResult("v", "EAN-13", "Yerba mate 500 g")))
        assertEquals("Last result: Done.", textFor(ScanResult("v", "QR code", "Done.")))
        assertEquals("Last result: Is it expired?", textFor(ScanResult("v", "QR code", "Is it expired?")))
        assertEquals("Last result: Watch out!", textFor(ScanResult("v", "QR code", "Watch out!")))
        assertEquals("Last result: And more…", textFor(ScanResult("v", "QR code", "And more…")))
    }
}
