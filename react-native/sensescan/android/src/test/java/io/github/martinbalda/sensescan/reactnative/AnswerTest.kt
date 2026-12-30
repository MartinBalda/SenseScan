package io.github.martinbalda.sensescan.reactnative

import com.sensescan.ui.ScanErrorReason
import com.sensescan.ui.ScanOutcome
import com.sensescan.ui.ScanResult
import com.sensescan.ui.ScanWarning
import com.sensescan.ui.ScanWarningKind
import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerTest {

    @Test
    fun `an accepted code carries its value, format, description and warnings`() {
        val result = ScanResult(
            value = "http://example.com",
            formatName = "QR_CODE",
            description = "Link to example.com",
            warnings = listOf(ScanWarning(ScanWarningKind.NOT_HTTPS, "Not a secure connection.")),
        )

        assertEquals(
            mapOf(
                "type" to "used",
                "value" to "http://example.com",
                "format" to "QR_CODE",
                "description" to "Link to example.com",
                "warnings" to listOf(mapOf("kind" to "notHttps", "message" to "Not a secure connection.")),
            ),
            ScanOutcome.Used(result).toAnswer(),
        )
    }

    @Test
    fun `an accepted code without description or warnings says so`() {
        assertEquals(
            mapOf("type" to "used", "value" to "123", "format" to "EAN_13", "warnings" to emptyList<Any>()),
            ScanOutcome.Used(ScanResult("123", "EAN_13")).toAnswer(),
        )
    }

    @Test
    fun `a code read and not accepted is not the same as leaving`() {
        assertEquals(mapOf("type" to "readNotUsed"), ScanOutcome.ReadNotUsed.toAnswer())
        assertEquals(mapOf("type" to "cancelled"), ScanOutcome.Cancelled.toAnswer())
    }

    @Test
    fun `an error carries its reason and its sentence`() {
        assertEquals(
            mapOf("type" to "error", "reason" to "noCamera", "message" to "This phone has no camera."),
            ScanOutcome.Error(ScanErrorReason.NO_CAMERA, "This phone has no camera.").toAnswer(),
        )
    }

    /** The names an app compares with: the TypeScript types have these same ones. */
    @Test
    fun `reasons and warnings keep their names`() {
        assertEquals(
            listOf("cameraPermissionDenied", "noCamera", "cameraFailed", "imageUnreadable", "noCodeFound"),
            ScanErrorReason.values().map { ScanOutcome.Error(it, "").toAnswer()["reason"] },
        )
        assertEquals(
            listOf(
                "notHttps", "ipAddress", "punycode", "userInfo", "unusualPort", "embeddedDomain", "lookalikeBrand",
                "hiddenCharacters", "invalidAmount", "expiredProduct", "unreadableContent", "partlyRead",
            ),
            ScanWarningKind.values().map { kind ->
                val used = ScanOutcome.Used(ScanResult("1", "QR_CODE", warnings = listOf(ScanWarning(kind, ""))))
                ((used.toAnswer()["warnings"] as List<*>).single() as Map<*, *>)["kind"]
            },
        )
    }
}
