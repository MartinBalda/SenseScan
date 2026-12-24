package com.sensescan.sample

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 1.5: the guide answers "Can I pay with SenseScan?" with the same words the result screens use. */
@RunWith(RobolectricTestRunner::class)
class HelpPaymentTest {

    /** The paragraphs of "Code types and payments", the topic that answers the payment question. */
    private fun paragraphs(): List<String> = topicParagraphs(topicScreen(GuideTopic.CODE_TYPES_AND_PAYMENTS))

    @Test
    @Config(qualifiers = "en")
    fun `the English guide answers whether SenseScan can pay`() {
        val all = paragraphs()

        val answer = all.single { it.startsWith("Can I pay with SenseScan?") }
        assertEquals(
            "Can I pay with SenseScan? No. SenseScan does not make payments or transfers. " +
                "To pay, open your bank or wallet app and scan the code from there.",
            answer,
        )
        assertTrue(all.any { it.contains("announced so you know what they contain") }, "announcement paragraph")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the Spanish guide answers whether SenseScan can pay`() {
        val all = paragraphs()

        val answer = all.single { it.startsWith("¿Puedo pagar con SenseScan?") }
        assertEquals(
            "¿Puedo pagar con SenseScan? No. SenseScan no hace pagos ni transferencias. " +
                "Para pagar, abre la app de tu banco o billetera y escanea el código desde ahí.",
            answer,
        )
        assertTrue(all.any { it.contains("se anuncian para que sepas qué contienen") }, "announcement paragraph")
    }
}
