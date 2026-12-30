package io.github.martinbalda.sensescan.reactnative

import com.facebook.react.bridge.Promise
import com.sensescan.ui.ScanOutcome
import com.sensescan.ui.ScanResult
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenRequestsTest {

    private val requests = ScreenRequests { answer -> answer }
    private val home = Any()

    /** What each promise got: `resolve:` or `reject:`, and what with. */
    private val settled = mutableListOf<String>()

    private fun promise(name: String): Promise =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Promise::class.java)) { _, method, args ->
            val what = (args?.first() as? Map<*, *>)?.get("type") ?: args?.first()
            settled += "$name ${method.name} $what"
            null
        } as Promise

    private fun open(name: String, from: Any = home, outcome: ScanOutcome = ScanOutcome.Cancelled, launch: () -> Unit = {}) =
        requests.open(from, promise(name), { _, _ -> outcome }, launch)

    private fun close(requestCode: Int = ScreenRequests.REQUEST_CODE) = requests.answered(requestCode, 0, null)

    @Test
    fun `the answer reaches who asked, once`() {
        open("first", outcome = ScanOutcome.Used(ScanResult("123", "EAN_13")))
        close()
        close()

        assertEquals(listOf("first resolve used"), settled)
    }

    @Test
    fun `a second tap does not take the first one's answer`() {
        var launched = 0
        open("first") { launched++ }
        open("second") { launched++ }
        close()

        assertEquals(listOf("second reject alreadyOpen", "first resolve cancelled"), settled)
        assertEquals(1, launched)
    }

    @Test
    fun `another scan can start after an answer`() {
        open("first")
        close()
        open("second")
        close()

        assertEquals(listOf("first resolve cancelled", "second resolve cancelled"), settled)
    }

    @Test
    fun `the answer of another screen of the app is not taken`() {
        open("first")
        close(requestCode = 1)

        assertEquals(emptyList<String>(), settled)
    }

    @Test
    fun `a screen that cannot open says so and does not block the next one`() {
        open("first") { throw IllegalStateException("no such screen") }
        open("second")
        close()

        assertEquals(listOf("first reject couldNotOpen", "second resolve cancelled"), settled)
    }

    /** Its answer goes to the screen that asked, so without that screen it never comes. */
    @Test
    fun `a scan asked from a screen that is gone does not block the next one`() {
        open("first")
        open("second", from = Any())
        close()

        assertEquals(listOf("first reject closed", "second resolve cancelled"), settled)
    }

    @Test
    fun `closing React Native leaves nobody waiting`() {
        open("first")
        requests.abandon()
        requests.abandon()

        assertEquals(listOf("first reject closed"), settled)
    }
}
