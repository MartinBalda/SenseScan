package com.sensescan.guidance.content

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** On the JVM a platform locale built from language and country is the JDK's own. */
class PlatformLocaleOfTest {

    @Test
    fun `language and country build the same jdk locale`() {
        assertEquals(Locale("es", "AR"), platformLocaleOf("es", "AR"))
        assertEquals(Locale("en", "US"), platformLocaleOf("en", "US"))
    }
}
