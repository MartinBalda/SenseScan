package com.sensescan.sample

import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * On a fresh install the home screen opens "First steps" once, on its own, in first launch mode.
 * It counts as shown as soon as it opens, so a rotation, a return to home, killing the app and the
 * next launch never open it again. An install that already saw the old first-use card or the old
 * spoken suggestion (the "card_dismissed" and "suggested" keys) never gets it. Home has neither
 * the card nor the spoken suggestion any more.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class FirstStepsOpensOnceTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun home() = Robolectric.buildActivity(MainActivity::class.java).setup()

    private fun savedByOlderVersion(key: String) {
        context.getSharedPreferences("guide_suggestion", Context.MODE_PRIVATE).edit().putBoolean(key, true).commit()
    }

    @Test
    fun `a fresh install opens first steps in first launch mode, once`() {
        val controller = home()

        val started = assertNotNull(shadowOf(controller.get()).nextStartedActivity, "something was opened")
        assertEquals(FirstStepsActivity::class.java.name, started.component?.className)
        assertEquals(true, started.getBooleanExtra(FirstStepsActivity.EXTRA_FIRST_LAUNCH, false))
        assertNull(shadowOf(controller.get()).nextStartedActivity, "only one screen")
    }

    @Test
    fun `it counts as shown as soon as it opens, so killing the app does not open it again`() {
        val controller = home()
        assertTrue(FirstStepsStore(context).isShown(), "remembered at once, before anything was finished")
        assertNotNull(shadowOf(controller.get()).nextStartedActivity, "it did open")

        controller.pause().stop().destroy()

        assertNull(shadowOf(home().get()).nextStartedActivity, "the next launch opens nothing")
    }

    @Test
    fun `an install that saw the spoken suggestion never gets it`() {
        savedByOlderVersion("suggested")

        assertNull(shadowOf(home().get()).nextStartedActivity)
    }

    @Test
    fun `an install that dismissed the first use card never gets it`() {
        savedByOlderVersion("card_dismissed")

        assertNull(shadowOf(home().get()).nextStartedActivity)
    }

    @Test
    fun `a rotation does not open it again`() {
        val controller = home()
        shadowOf(controller.get()).nextStartedActivity

        controller.recreate()

        assertNull(shadowOf(controller.get()).nextStartedActivity)
    }

    @Test
    fun `coming back to home does not open it again`() {
        val controller = home()
        shadowOf(controller.get()).nextStartedActivity

        controller.pause().stop().restart().start().resume()

        assertNull(shadowOf(controller.get()).nextStartedActivity)
    }

    @Test
    fun `home has no first use card and says nothing on its own`() {
        val controller = home()

        assertEquals(0, controller.get().resources.getIdentifier("firstLaunchCard", "id", controller.get().packageName))
        assertNull(ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { shadowOf(it).lastSpokenText }, "no spoken suggestion")
        ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { shadowOf(it).onInitListener?.onInit(TextToSpeech.SUCCESS) }
        assertNull(ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { shadowOf(it).lastSpokenText }, "still nothing")
    }

    @Test
    fun `with TalkBack on home announces nothing on its own`() {
        val manager = shadowOf(context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)

        home().visible()
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)

        val announcements = manager.sentAccessibilityEvents.filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
        assertEquals(emptyList(), announcements.flatMap { it.text.map(CharSequence::toString) })
    }
}
