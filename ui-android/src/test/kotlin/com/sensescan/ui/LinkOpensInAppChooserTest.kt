package com.sensescan.ui

import android.Manifest
import android.app.Application
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.scanner.BarcodeFormatName
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * 1.5.2 phone-check follow-up (Samsung A21s): the system reports its chooser as the handler
 * even though one app is the verified owner of the link. The app is then found among all the
 * handlers (browsers and the chooser dropped), and the launch goes straight to it by package.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LinkOpensInAppChooserTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val packageManager get() = shadowOf(context.packageManager)
    private val waUrl = "https://wa.me/5491112345678"
    private val waLink = webLinkOf(waUrl) as ScannedContent.WebLink

    @Before
    fun setUp() {
        LookupSettingsStore(context).setEnabled(false)
    }

    @After
    fun drain() {
        runCatching { shadowOf(Looper.getMainLooper()).idle() }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    private fun handler(packageName: String, activityName: String = "$packageName.Main", label: String = packageName): ResolveInfo =
        ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                this.packageName = packageName
                name = activityName
                applicationInfo = ApplicationInfo().apply { this.packageName = packageName }
            }
            nonLocalizedLabel = label
        }

    private fun add(url: String, info: ResolveInfo) =
        packageManager.addResolveInfoForIntent(ContentActions.linkViewIntent(url), info)

    private val chooser get() = handler("android", "com.android.internal.app.ResolverActivity", "Android System")
    private val samsungInternet get() = handler("com.sec.android.app.sbrowser", label = "Samsung Internet")

    /** The A21s: the chooser first, then WhatsApp and Samsung Internet, which is the only browser. */
    private fun chooserWithWhatsAppAndBrowser() {
        add(waUrl, chooser)
        add(waUrl, handler("com.whatsapp", "com.whatsapp.TextAndDirectChatDeepLink", "WhatsApp"))
        add(waUrl, samsungInternet)
        add("https://example.com", samsungInternet)
    }

    @Test
    fun `behind a chooser the one app that is not a browser is named with its package`() {
        chooserWithWhatsAppAndBrowser()

        val app = ContentActions.resolveLinkApp(context.packageManager, waLink)

        assertEquals(LinkApp(waUrl, "WhatsApp", "com.whatsapp"), app)
        assertEquals("WhatsApp", ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `behind a chooser several apps name nothing`() {
        chooserWithWhatsAppAndBrowser()
        add(waUrl, handler("org.telegram.messenger", label = "Telegram"))

        assertNull(ContentActions.resolveLinkApp(context.packageManager, waLink))
    }

    @Test
    fun `behind a chooser only browsers name nothing`() {
        add(waUrl, chooser)
        add(waUrl, samsungInternet)
        add("https://example.com", samsungInternet)

        assertNull(ContentActions.resolveLinkApp(context.packageManager, waLink))
    }

    @Test
    fun `when a browser is the handler no other app is named`() {
        add(waUrl, samsungInternet)
        add(waUrl, handler("com.whatsapp", "com.whatsapp.TextAndDirectChatDeepLink", "WhatsApp"))
        add("https://example.com", samsungInternet)

        assertNull(ContentActions.resolveLinkApp(context.packageManager, waLink))
        assertNull(ContentActions.appOpeningLink(context.packageManager, waUrl))
    }

    @Test
    fun `a named app is launched by its package`() {
        val intent = ContentActions.openLinkIntent(waUrl, opensIn = "WhatsApp", packageName = "com.whatsapp")

        assertEquals("com.whatsapp", intent.`package`)
        assertNull(intent.extras, "no Custom Tab options for an app")
    }

    @Test
    fun `without a named app the launch has no package`() {
        assertNull(ContentActions.openLinkIntent(waUrl, opensIn = null).`package`)
    }

    @Test
    fun `the camera result opens the named app directly`() {
        chooserWithWhatsAppAndBrowser()
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        activity.simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)

        activity.openLinkInBrowser(waUrl)

        val launched = shadowOf(activity).nextStartedActivity
        assertNotNull(launched)
        assertEquals("com.whatsapp", launched.`package`)
    }

    @Test
    fun `a rotation keeps the package of the named app`() {
        chooserWithWhatsAppAndBrowser()
        val controller = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().visible()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        controller.get().simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val recreated = Robolectric.buildActivity(ScanActivity::class.java).create(saved).start().resume().visible().get()
        recreated.openLinkInBrowser(waUrl)

        assertEquals("com.whatsapp", shadowOf(recreated).nextStartedActivity.`package`)
    }

    @Test
    fun `the image result opens the named app directly and keeps it across a rotation`() {
        chooserWithWhatsAppAndBrowser()
        MlKitContext.initializeIfNeeded(context)
        val controller = Robolectric.buildActivity(ImageScanActivity::class.java).create().start()
        controller.get().simulateDecodedForTest(waLink, waUrl, BarcodeFormatName.QR_CODE)
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val recreated = Robolectric.buildActivity(ImageScanActivity::class.java).create(saved).start().resume().visible().get()
        recreated.openLinkInBrowser(waUrl)

        assertEquals("com.whatsapp", shadowOf(recreated).nextStartedActivity.`package`)
    }
}
