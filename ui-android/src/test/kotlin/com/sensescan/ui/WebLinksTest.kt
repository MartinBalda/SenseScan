package com.sensescan.ui

import android.app.Application
import android.content.Intent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.sensescan.guidance.content.ScannedContent
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Web links open in Custom Tabs; every other intent keeps its own, unchanged. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WebLinksTest {

    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    private fun Intent.isCustomTab() = hasExtra(CustomTabsIntent.EXTRA_SESSION)

    @Test
    fun `an https link is a Custom Tabs intent for that exact address`() {
        val intent = webLinkIntent("https://example.com/a?b=1".toUri())

        assertTrue(intent.isCustomTab(), "Custom Tabs session extra")
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://example.com/a?b=1".toUri(), intent.data)
    }

    @Test
    fun `an http link is a Custom Tabs intent too`() {
        assertTrue(webLinkIntent("http://example.com".toUri()).isCustomTab())
    }

    @Test
    fun `the Custom Tab shows the page title`() {
        val intent = webLinkIntent("https://example.com".toUri())

        assertEquals(CustomTabsIntent.SHOW_PAGE_TITLE, intent.getIntExtra(CustomTabsIntent.EXTRA_TITLE_VISIBILITY_STATE, -1))
    }

    @Test
    fun `non-web addresses never become a Custom Tab`() {
        listOf("tel:+5491122334455", "mailto:a@b.c", "geo:0,0", "wifi:S:x;;").forEach {
            val intent = webLinkIntent(it.toUri())
            assertFalse(intent.isCustomTab(), it)
            assertEquals(it.toUri(), intent.data)
        }
    }

    @Test
    fun `openWebLink starts the Custom Tabs intent`() {
        openWebLink(app, "https://example.com".toUri())

        val started = shadowOf(app).nextStartedActivity
        assertTrue(started.isCustomTab())
        assertEquals("https://example.com".toUri(), started.data)
    }

    @Test
    fun `with a non-activity context the intent starts a new task`() {
        openWebLink(app, "https://example.com".toUri())

        val started = shadowOf(app).nextStartedActivity
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0, "FLAG_ACTIVITY_NEW_TASK")
    }

    @Test
    fun `with an activity the intent is left as it is`() {
        val activity = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()

        openWebLink(activity, "https://example.com".toUri())

        val started = shadowOf(activity).nextStartedActivity
        assertTrue(started.isCustomTab())
        assertEquals(0, started.flags and Intent.FLAG_ACTIVITY_NEW_TASK, "no NEW_TASK flag")
    }

    @Test
    fun `the scanned Open link action is a Custom Tab`() {
        assertTrue(ContentActions.openInBrowserIntent("https://example.com/x").isCustomTab())
    }

    @Test
    fun `WhatsApp, dialer and mail keep their own intents`() {
        val whatsApp = ContentActions.whatsAppIntentFor(ScannedContent.Contact(name = "Ana", phones = listOf("+54 9 11 2233-4455")))
        assertFalse(whatsApp!!.isCustomTab(), "wa.me")
        val dial = ContentActions.dialIntent("+5491122334455")
        assertFalse(dial.isCustomTab(), "tel")
    }
}
