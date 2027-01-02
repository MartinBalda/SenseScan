package com.sensescan.sample

import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * "About": the name and version from the build, what SenseScan is, who made it and under
 * which licence, the third-party components, a privacy summary and one way to send
 * feedback. The feedback button only opens a draft in the person's mail app, through the
 * system chooser, and only when pressed.
 */
@RunWith(RobolectricTestRunner::class)
class AboutActivityTest {

    private fun about(): AboutActivity = Robolectric.buildActivity(AboutActivity::class.java).setup().get()

    private fun view(activity: AboutActivity, name: String): View? =
        activity.resources.getIdentifier(name, "id", activity.packageName)
            .takeIf { it != 0 }?.let { activity.findViewById(it) }

    private fun View.texts(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        is TextView -> listOf(text.toString())
        else -> emptyList()
    }

    private fun View.headings(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).headings() }
        is TextView -> if (ViewCompat.isAccessibilityHeading(this)) listOf(text.toString()) else emptyList()
        else -> emptyList()
    }

    private fun allText(activity: AboutActivity): String = activity.window.decorView.texts().joinToString("\n")

    // The privacy summary names every place product lookup sends a code, as the published policy does.
    @Test
    @Config(qualifiers = "es")
    fun `the privacy summary names CIMA for Spanish medicines`() {
        val text = allText(about())
        assertTrue(text.contains("a CIMA (AEMPS)"), text)
        assertTrue(text.contains("Open Food Facts"), text)
    }

    @Test
    @Config(qualifiers = "en")
    fun `it shows the version from the build, the copyright and the contact`() {
        val text = allText(about())

        assertTrue(text.contains("Version ${BuildConfig.VERSION_NAME}"), "version: $text")
        assertTrue(text.contains("Copyright 2026 Martín Baldassarre"), "copyright")
        assertTrue(text.contains("sensescan.app@gmail.com"), "contact")
        assertTrue(text.contains("Apache License 2.0"), "licence")
    }

    @Test
    @Config(qualifiers = "es")
    fun `it is in Spanish on a Spanish phone`() {
        val text = allText(about())

        assertTrue(text.contains("Versión ${BuildConfig.VERSION_NAME}"), "version: $text")
        assertTrue(text.contains("Copyright 2026 Martín Baldassarre"), "copyright")
        assertTrue(text.contains("Licencia Apache 2.0"), "licence")
        assertTrue(text.contains("Privacidad"), "privacy heading")
    }

    @Test
    @Config(qualifiers = "en")
    fun `it names every third-party component with its licence`() {
        val text = allText(about())

        listOf(
            "ML Kit", "Google's ML Kit terms", "AndroidX", "CameraX", "ZXing", "Public Suffix List",
            "Mozilla Public License 2.0", "Open Food Facts", "Open Database License (ODbL)",
        ).forEach { assertTrue(text.contains(it), "mentions $it") }
    }

    @Test
    @Config(qualifiers = "en")
    fun `it has headings for each part`() {
        val headings = about().window.decorView.headings()

        listOf("About SenseScan", "License", "Third-party components", "Privacy", "Contact").forEach {
            assertTrue(headings.contains(it), "heading $it in $headings")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the icon is decorative and sits above the title`() {
        val activity = about()

        val title = view(activity, "aboutTitleHeading") as? TextView
        assertEquals("About SenseScan", title?.text?.toString())
        assertTrue(title != null && ViewCompat.isAccessibilityHeading(title))
        val icon = assertNotNull(view(activity, "appIcon") as? ImageView, "the icon is on the screen")
        assertNotNull(icon.drawable)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, icon.importantForAccessibility)
        assertNull(icon.contentDescription)
        val parent = title!!.parent as ViewGroup
        assertTrue(icon.parent === parent && parent.indexOfChild(icon) < parent.indexOfChild(title), "the icon is above the title")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the first heading names the screen in Spanish`() {
        val title = view(about(), "aboutTitleHeading") as? TextView
        assertEquals("Acerca de SenseScan", title?.text?.toString())
    }

    @Test
    @Config(qualifiers = "en")
    fun `opening About starts nothing`() {
        val activity = about()

        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the feedback button opens a chooser around a mailto with the subject`() {
        val activity = about()
        registerMailApp(activity)
        val button = assertNotNull(view(activity, "feedbackButton") as? Button, "the feedback button")
        assertEquals("Send feedback", button.text.toString())

        button.performClick()

        val chooser = assertNotNull(shadowOf(activity).nextStartedActivity, "a chooser started")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val target = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SENDTO, target.action)
        assertEquals(Uri.parse("mailto:sensescan.app@gmail.com?subject=SenseScan"), target.data)
        assertEquals("SenseScan", target.getStringExtra(Intent.EXTRA_SUBJECT))
        assertNull(target.getStringExtra(Intent.EXTRA_TEXT), "no body is prefilled")
    }

    private fun registerMailApp(activity: AboutActivity) {
        val info = android.content.pm.ResolveInfo().apply {
            activityInfo = android.content.pm.ActivityInfo().apply {
                packageName = "com.example.mail"
                name = "com.example.mail.Compose"
            }
        }
        shadowOf(activity.packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:sensescan.app@gmail.com?subject=SenseScan")),
            info,
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `without a mail app the feedback button shows the address and starts nothing`() {
        val activity = about()

        (assertNotNull(view(activity, "feedbackButton") as? Button, "the feedback button")).performClick()

        assertNull(shadowOf(activity).nextStartedActivity, "no chooser started")
        val status = view(activity, "aboutStatusText") as TextView
        assertEquals(View.VISIBLE, status.visibility)
        assertTrue(status.text.toString().contains("sensescan.app@gmail.com"), status.text.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the feedback button is Enviar comentarios in Spanish`() {
        val activity = about()

        assertEquals("Enviar comentarios", (view(activity, "feedbackButton") as? Button)?.text?.toString())
    }

    @Test
    @Config(qualifiers = "en")
    fun `the licence button opens the Apache licence only when pressed`() {
        val activity = about()
        val button = assertNotNull(view(activity, "licenseButton") as? Button, "the licence button")
        assertNull(shadowOf(activity).peekNextStartedActivity())

        button.performClick()

        val started = assertNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(Uri.parse("https://www.apache.org/licenses/LICENSE-2.0"), started.data)
    }

    private fun privacyButtonOpens(expectedUrl: String, expectedLabel: String) {
        val activity = about()
        val button = assertNotNull(view(activity, "privacyPolicyButton") as? Button, "the privacy policy button")
        assertEquals(expectedLabel, button.text.toString())
        assertNull(shadowOf(activity).peekNextStartedActivity())

        button.performClick()

        val started = assertNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(Uri.parse(expectedUrl), started.data)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the privacy policy button opens the English policy only when pressed`() {
        privacyButtonOpens("https://martinbalda.github.io/sensescan-privacy/", "Privacy policy")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the privacy policy button opens the Spanish policy on a Spanish phone`() {
        privacyButtonOpens("https://martinbalda.github.io/sensescan-privacy/es.html", "Política de privacidad")
    }

    @Test
    @Config(qualifiers = "fr")
    fun `the privacy policy button falls back to the English policy`() {
        privacyButtonOpens("https://martinbalda.github.io/sensescan-privacy/", "Privacy policy")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the privacy policy button sits in the Privacy section after the summary`() {
        val activity = about()
        val heading = assertNotNull(view(activity, "aboutPrivacyHeading"), "privacy heading")
        val button = assertNotNull(view(activity, "privacyPolicyButton"), "privacy policy button")
        val contact = assertNotNull(view(activity, "aboutContactHeading"), "contact heading")
        val parent = heading.parent as ViewGroup
        assertTrue(button.parent === parent && contact.parent === parent, "same column")
        val summaryEnd = parent.indexOfChild(button) - 1
        assertTrue(parent.indexOfChild(heading) < summaryEnd, "after the summary text")
        assertTrue((parent.getChildAt(summaryEnd) as TextView).text.toString().contains("Open Food Facts"), "right after the last summary paragraph")
        assertTrue(parent.indexOfChild(button) < parent.indexOfChild(contact), "before Contact")
    }

    @Test
    @Config(qualifiers = "en")
    fun `without a browser the privacy policy button says so and nothing crashes`() {
        val activity = about()
        shadowOf(activity.application).checkActivities(true)

        (assertNotNull(view(activity, "privacyPolicyButton") as? Button, "the privacy policy button")).performClick()

        val status = view(activity, "aboutStatusText") as TextView
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals("Could not open the link.", status.text.toString())
    }

    @Test
    @Config(qualifiers = "en")
    fun `the privacy summary does not claim that nothing is ever sent`() {
        val text = allText(about())

        assertTrue(!text.contains("Nothing is sent while it is off"), "that sentence ignores ML Kit diagnostics")
        assertTrue(text.contains("Product lookup sends nothing while it is off"), "the lookup claim is scoped to the lookup")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the Spanish privacy summary scopes the nothing-is-sent claim to the lookup`() {
        val text = allText(about())

        assertTrue(!text.contains("No se envía nada mientras está apagada"), "that sentence ignores ML Kit diagnostics")
        assertTrue(text.contains("La búsqueda de productos no envía nada mientras está apagada"), "scoped to the lookup")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the privacy summary says looked-up products are saved on the phone and how to delete them`() {
        val text = allText(about())

        assertTrue(text.contains("saved on this phone for 30 days"), "what is saved and for how long")
        assertTrue(text.contains("never backed up"), "never backed up")
        assertTrue(text.contains("Clear saved data"), "how to delete it")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the Spanish privacy summary says looked-up products are saved on the phone and how to delete them`() {
        val text = allText(about())

        assertTrue(text.contains("se guardan en este teléfono por 30 días"), "what is saved and for how long")
        assertTrue(text.contains("nunca se incluyen en copias de seguridad"), "never backed up")
        assertTrue(text.contains("Borrar datos guardados"), "how to delete it")
    }

    // -- Links: announced, styled and opened as links ---------------------------------

    private val linkIds = listOf("licenseButton", "privacyPolicyButton")

    private fun roleOf(v: View): CharSequence? =
        AccessibilityNodeInfoCompat.wrap(v.createAccessibilityNodeInfo()).roleDescription

    private fun luminance(color: Int): Double {
        fun lin(c: Int): Double = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(Color.red(color)) + 0.7152 * lin(Color.green(color)) + 0.0722 * lin(Color.blue(color))
    }

    private fun contrast(a: Int, b: Int): Double {
        val (hi, lo) = luminance(a).let { la -> luminance(b).let { lb -> maxOf(la, lb) to minOf(la, lb) } }
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun linkContrast(activity: AboutActivity, id: String): Double {
        val background = TypedValue().also { activity.theme.resolveAttribute(android.R.attr.colorBackground, it, true) }.data
        return contrast((view(activity, id) as TextView).currentTextColor, background)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the licence and privacy controls are announced as a Link`() {
        val activity = about()
        linkIds.forEach { assertEquals("Link", roleOf(view(activity, it)!!)?.toString(), it) }
    }

    @Test
    @Config(qualifiers = "es")
    fun `the licence and privacy controls are announced as an Enlace in Spanish`() {
        val activity = about()
        linkIds.forEach { assertEquals("Enlace", roleOf(view(activity, it)!!)?.toString(), it) }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the link controls stay clickable, focusable and at least 48dp tall`() {
        val activity = about()
        val minimum = (48 * activity.resources.displayMetrics.density).toInt()
        linkIds.forEach {
            val v = view(activity, it)!!
            assertTrue(v.isClickable && v.isFocusable && v.isEnabled, "$it clickable and focusable")
            assertTrue(v.minimumHeight >= minimum, "$it minimum height ${v.minimumHeight} < $minimum")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the link controls are underlined and have no button background`() {
        val activity = about()
        linkIds.forEach {
            val v = view(activity, it) as TextView
            assertTrue(v.paintFlags and Paint.UNDERLINE_TEXT_FLAG != 0, "$it underlined")
            assertFalse(v.background is android.graphics.drawable.ColorDrawable, "$it has a filled background")
            assertFalse(v.isAllCaps, "$it is not upper-cased")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the link colour has at least 4_5 to 1 contrast in the light theme`() {
        val activity = about()
        linkIds.forEach { assertTrue(linkContrast(activity, it) >= 4.5, "$it: ${linkContrast(activity, it)}") }
    }

    @Test
    @Config(qualifiers = "en-night")
    fun `the link colour has at least 4_5 to 1 contrast in the dark theme`() {
        val activity = about()
        linkIds.forEach { assertTrue(linkContrast(activity, it) >= 4.5, "$it: ${linkContrast(activity, it)}") }
    }

    @Test
    @Config(qualifiers = "en")
    fun `a link is told apart from the outlined feedback button by its underline, not its colour`() {
        val activity = about()
        val feedback = view(activity, "feedbackButton") as TextView
        assertTrue(feedback.paintFlags and android.graphics.Paint.UNDERLINE_TEXT_FLAG == 0, "the button is not underlined")
        linkIds.forEach {
            assertTrue((view(activity, it) as TextView).paintFlags and android.graphics.Paint.UNDERLINE_TEXT_FLAG != 0, it)
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `both links open in Custom Tabs`() {
        linkIds.forEach {
            val activity = about()
            (view(activity, it) as View).performClick()
            val started = assertNotNull(shadowOf(activity).nextStartedActivity)
            assertTrue(started.hasExtra(CustomTabsIntent.EXTRA_SESSION), "$it opens a Custom Tab")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `feedback stays a button, not a link`() {
        val activity = about()
        assertTrue(roleOf(view(activity, "feedbackButton")!!)?.toString() != "Link")
    }
}

/** About says that SenseScan reads Data Matrix (GS1) codes on medicines and products. */
@RunWith(RobolectricTestRunner::class)
class AboutDataMatrixTest {

    private fun description(): String = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        .getString(R.string.about_description)

    @Test
    @Config(qualifiers = "en")
    fun `the English description mentions Data Matrix with expiration and batch`() {
        val text = description()
        assertTrue(text.contains("Data Matrix"), text)
        assertTrue(text.contains("GS1"), text)
        assertTrue(text.contains("expiration") && text.contains("batch"), text)
    }

    @Test
    @Config(qualifiers = "es")
    fun `the Spanish description mentions Data Matrix with expiry and batch`() {
        val text = description()
        assertTrue(text.contains("Data Matrix"), text)
        assertTrue(text.contains("GS1"), text)
        assertTrue(text.contains("vencimiento") && text.contains("lote"), text)
    }
}
