package com.sensescan.sample

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.ui.ScanDni
import com.sensescan.ui.ScanResult
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The home screen's DNI line with the app's real strings ([lastResultText], used by [MainActivity]): the type
 * and the names, never the numbers, because the line stays visible. Every value is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
class LastResultDniStringTest {

    private val result = ScanResult(
        value = "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020",
        formatName = "PDF417 code",
        description = "Argentine DNI, Perez Gomez Ana Lucia, PDF417 code",
        dni = ScanDni(
            procedureNumber = "00000000001",
            surnames = "PEREZ GOMEZ",
            givenNames = "ANA LUCIA",
            sex = "F",
            documentNumber = "10000001",
            copyLetter = "A",
            birthDate = LocalDate.of(1990, 2, 1),
            issueDate = LocalDate.of(2020, 4, 3),
        ),
    )

    private fun homeLine(): String = lastResultText(ApplicationProvider.getApplicationContext<Application>(), result)

    private fun assertNoNumbers(line: String) =
        assertFalse(listOf("10000001", "00000000001", "1990", "2020").any { it in line }, line)

    @Test
    @Config(qualifiers = "en")
    fun `in English the line names the DNI and the holder`() {
        val line = homeLine()
        assertEquals("Last result: Argentine DNI, Perez Gomez Ana Lucia.", line)
        assertNoNumbers(line)
    }

    @Test
    @Config(qualifiers = "es")
    fun `in Spanish the line names the DNI and the holder`() {
        val line = homeLine()
        assertEquals("Último resultado: DNI argentino, Perez Gomez Ana Lucia.", line)
        assertNoNumbers(line)
    }
}
