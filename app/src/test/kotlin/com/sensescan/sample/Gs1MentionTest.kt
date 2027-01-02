package com.sensescan.sample

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertFalse
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * GS1 Argentina is only reached by debug builds with test credentials; release builds leave it off.
 * Until production credentials exist, no text that says where a product number is sent may name it,
 * in either language (a product decision). Name GS1 here again when it goes live.
 */
@RunWith(RobolectricTestRunner::class)
class Gs1MentionTest {

    private fun texts(language: String): List<String> {
        val base = ApplicationProvider.getApplicationContext<Application>()
        val configuration = Configuration(base.resources.configuration).apply { setLocale(Locale(language)) }
        val resources = base.createConfigurationContext(configuration).resources

        fun string(name: String) = resources.getString(resources.getIdentifier(name, "string", base.packageName))
        return listOf("help_s4_p8", "help_s6_p7", "help_s6_p7b", "about_privacy_p2", "sensescan_lookup_switch_description").map { name ->
            // The help paragraphs are templates; unfilled placeholders do not matter for a substring check.
            string(name)
        }
    }

    @Test
    fun `the switch description, the help and the privacy summary do not name GS1 Argentina yet`() {
        listOf("en", "es").forEach { language ->
            texts(language).forEach { assertFalse(it.contains("GS1"), "$language: $it") }
        }
    }
}
