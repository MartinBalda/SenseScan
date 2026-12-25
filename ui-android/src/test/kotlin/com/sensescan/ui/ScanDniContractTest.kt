package com.sensescan.ui

import android.app.Activity
import android.content.Intent
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** The additive typed DNI fields of the host contract, through the real wire format. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScanDniContractTest {

    private val typed = ScanDni(
        procedureNumber = "00000000001",
        surnames = "PEREZ GOMEZ",
        givenNames = "ANA LUCIA",
        sex = "X",
        documentNumber = "10000001",
        copyLetter = "AB",
        birthDate = LocalDate.of(1990, 2, 1),
        issueDate = LocalDate.of(2020, 4, 3),
        cuilFragment = null,
    )

    @Test
    fun `typed DNI fields survive the result intent`() {
        val result = ScanResult("raw", "PDF417 code", "Argentine DNI", dni = typed)

        assertEquals(result, parseScanResultIntent(Activity.RESULT_OK, ScanContract.resultIntent(result)))
    }

    @Test
    fun `the CUIL fragment travels when there is one`() {
        val result = ScanResult("raw", "PDF417 code", dni = typed.copy(cuilFragment = "123"))

        assertEquals("123", parseScanResultIntent(Activity.RESULT_OK, ScanContract.resultIntent(result))?.dni?.cuilFragment)
    }

    @Test
    fun `a result with no DNI adds no DNI extra at all, so existing hosts see the same intent`() {
        val extras = ScanContract.resultIntent(ScanResult("v", "QR code", "d")).extras!!.keySet()

        assertEquals(
            setOf(
                ScanContract.EXTRA_VALUE,
                ScanContract.EXTRA_FORMAT_NAME,
                ScanContract.EXTRA_DESCRIPTION,
                ScanContract.EXTRA_WARNING_KINDS,
                ScanContract.EXTRA_WARNING_MESSAGES,
            ),
            extras,
        )
    }

    @Test
    fun `a result from before the DNI extras parses with no DNI`() {
        val intent = Intent()
            .putExtra(ScanContract.EXTRA_VALUE, "12345")
            .putExtra(ScanContract.EXTRA_FORMAT_NAME, "EAN-13 barcode")

        assertNull(parseScanResultIntent(Activity.RESULT_OK, intent)?.dni)
    }

    @Test
    fun `an incomplete or unreadable DNI payload is dropped rather than half-filled`() {
        val complete = ScanContract.resultIntent(ScanResult("raw", "PDF417 code", dni = typed))
        val withoutDocument = Intent(complete).apply { removeExtra(ScanContract.EXTRA_DNI_DOCUMENT_NUMBER) }
        val badDate = Intent(complete).putExtra(ScanContract.EXTRA_DNI_BIRTH_DATE, "not a date")

        assertNull(parseScanResultIntent(Activity.RESULT_OK, withoutDocument)?.dni)
        assertNull(parseScanResultIntent(Activity.RESULT_OK, badDate)?.dni)
        assertEquals("raw", parseScanResultIntent(Activity.RESULT_OK, withoutDocument)?.value)
    }

    @Test
    fun `the typed result never prints its fields`() {
        val text = ScanResult("raw", "PDF417 code", dni = typed).dni.toString()

        listOf("PEREZ", "10000001", "00000000001", "1990").forEach { assertFalse(text.contains(it), text) }
    }

    /** The raw code and the sentence hold the same fields, and an accepted outcome holds the result. */
    @Test
    fun `a printed result or outcome shows nothing of what was read`() {
        val result = ScanResult("00000000001@PEREZ GOMEZ@ANA LUCIA", "PDF417 code", "Argentine DNI, PEREZ GOMEZ", dni = typed)

        listOf(result.toString(), ScanOutcome.Used(result).toString()).forEach { text ->
            listOf("PEREZ", "00000000001", "Argentine").forEach { assertFalse(text.contains(it), text) }
        }
    }

    @Test
    fun `every value the parser accepts converts without throwing, and the odd calendar dates are never accepted`() {
        fun raw(birth: String, issue: String) = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@$birth@$issue"

        listOf("01/01/1900" to "01/01/1990", "29/02/1992" to "29/02/2020", "31/12/2025" to "31/12/2026").forEach { (birth, issue) ->
            val content = com.sensescan.guidance.content.parseArgentineDni(raw(birth, issue), currentYear = 2026)
            assertEquals(LocalDate.parse(birth.split('/').reversed().joinToString("-")), scanDniOf(content!!)?.birthDate)
        }
        listOf("29/02/1500", "01/01/0000", "31/12/2999").forEach { odd ->
            assertNull(com.sensescan.guidance.content.parseArgentineDni(raw(odd, "01/01/2020"), currentYear = 2026))
        }
    }

    @Test
    fun `scanDniOf maps a DNI content and nothing else`() {
        val content = ScannedContent.ArgentineDni(
            procedureNumber = "00000000001",
            surnames = "PEREZ GOMEZ",
            givenNames = "ANA LUCIA",
            sex = "X",
            documentNumber = "10000001",
            copyLetter = "AB",
            birthDate = Gs1Date(1990, 2, 1),
            issueDate = Gs1Date(2020, 4, 3),
        )

        assertEquals(typed, scanDniOf(content))
        assertNull(scanDniOf(ScannedContent.PlainText("x")))
    }
}
