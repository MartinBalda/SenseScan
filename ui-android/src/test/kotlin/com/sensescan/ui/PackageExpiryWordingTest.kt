package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.text.PackageExpiry
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** The line above the package-text list that says the expiry date read from the package. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class PackageExpiryWordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources
    private val today = Gs1Date(2026, 10, 18)

    @Test
    fun `English month only`() {
        assertEquals(
            "Date read from the package: expires in August 2027",
            packageExpiryLine(resources, PackageExpiry(2027, 8, null), today),
        )
    }

    @Test
    fun `English with the day`() {
        assertEquals(
            "Date read from the package: expires on August 31, 2027",
            packageExpiryLine(resources, PackageExpiry(2027, 8, 31), today),
        )
    }

    @Test
    fun `English month only already past`() {
        assertEquals(
            "Date read from the package: expired in September 2026",
            packageExpiryLine(resources, PackageExpiry(2026, 9, null), today),
        )
    }

    @Test
    fun `the current month is not yet expired`() {
        assertEquals(
            "Date read from the package: expires in October 2026",
            packageExpiryLine(resources, PackageExpiry(2026, 10, null), today),
        )
    }

    @Test
    fun `English with the day already past`() {
        assertEquals(
            "Date read from the package: expired on October 17, 2026",
            packageExpiryLine(resources, PackageExpiry(2026, 10, 17), today),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `Spanish month only`() {
        assertEquals(
            "Fecha leída del producto: vence en agosto de 2027",
            packageExpiryLine(resources, PackageExpiry(2027, 8, null), today),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `Spanish with the day`() {
        assertEquals(
            "Fecha leída del producto: vence el 31 de agosto de 2027",
            packageExpiryLine(resources, PackageExpiry(2027, 8, 31), today),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "es-rAR")
    fun `Spanish already expired`() {
        assertEquals(
            "Fecha leída del producto: venció en septiembre de 2026",
            packageExpiryLine(resources, PackageExpiry(2026, 9, null), today),
        )
        assertEquals(
            "Fecha leída del producto: venció el 17 de octubre de 2026",
            packageExpiryLine(resources, PackageExpiry(2026, 10, 17), today),
        )
    }
}
