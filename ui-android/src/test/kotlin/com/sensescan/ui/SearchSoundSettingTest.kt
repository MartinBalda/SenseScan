package com.sensescan.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.feedback.audio.ToneRenderer
import com.sensescan.guidance.audio.SearchSound
import com.sensescan.guidance.channels.GuidanceChannels
import com.sensescan.guidance.state.DetectionFrame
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * «Sonido de búsqueda»: one choice in Configuración
 * in place of the search ping switch. «Sonido agudo» is today's ping and the default, «Sonido grave»
 * the low wood block, «Sin sonido» turns the search sound off.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es")
class SearchSoundSettingTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val store get() = SearchSoundSettingsStore(context)
    private fun channels() = ChannelSettingsStore(context).load()

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        MlKitContext.initializeIfNeeded(context)
        ChannelSettingsStore(context).save(GuidanceChannels())
        context.getSharedPreferences("search_sound_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        // Robolectric has no camera: a scan screen's posted bind throws; drain it here, not in the next test.
        repeat(10) {
            runCatching { shadowOf(android.os.Looper.getMainLooper()).idle() }
            Thread.sleep(50)
        }
        shadowOf(context).denyPermissions(Manifest.permission.CAMERA)
    }

    // -- The store and the host settings ---------------------------------------------------------

    @Test
    fun `the search sound is high until one is chosen`() {
        assertEquals(SearchSound.HIGH, store.load())
    }

    @Test
    fun `a chosen search sound is kept and an unknown one falls back to high`() {
        store.save(SearchSound.LOW)
        assertEquals(SearchSound.LOW, SearchSoundSettingsStore(context).load())

        context.getSharedPreferences("search_sound_settings", Context.MODE_PRIVATE).edit()
            .putString("search_sound", "BELL").commit()
        assertEquals(SearchSound.HIGH, store.load())
    }

    @Test
    fun `a host reads and sets the search sound through SenseScanSettings`() {
        val settings = SenseScanSettings(context)
        assertEquals(SearchSound.HIGH, settings.searchSound)

        settings.searchSound = SearchSound.LOW

        assertEquals(SearchSound.LOW, store.load())
    }

    // -- Configuración ---------------------------------------------------------------------------

    private fun settingsScreen() = Robolectric.buildActivity(ChannelSettingsActivity::class.java).setup().get()

    private fun Activity.radio(id: Int) = findViewById<RadioButton>(id)

    @Test
    fun `the search sound has a heading that names its three choices`() {
        val activity = settingsScreen()

        val heading = activity.findViewById<TextView>(R.id.searchSoundHeading)
        assertEquals("Sonido de búsqueda", heading.text.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        assertEquals("Sonido de búsqueda", activity.findViewById<RadioGroup>(R.id.searchSoundRadioGroup).contentDescription)
        // Each choice names the sound by itself, and the paragraph does not call it soft.
        assertEquals("Sonido agudo", activity.radio(R.id.searchSoundHighRadio).text.toString())
        assertEquals("Sonido grave", activity.radio(R.id.searchSoundLowRadio).text.toString())
        assertEquals("Sin sonido", activity.radio(R.id.searchSoundOffRadio).text.toString())
        assertEquals(
            "Lo que escuchas mientras buscas un código.",
            activity.findViewById<TextView>(R.id.searchSoundDescription).text.toString(),
        )
        assertEquals(
            null,
            activity.resources.getIdentifier("searchPingSwitch", "id", activity.packageName).takeIf { it != 0 },
            "the old switch is gone",
        )
    }

    @Test
    fun `the search sound is its own section before the guidance switches`() {
        // Inside «Guía» the switches sounded like part of the search sound.
        val activity = settingsScreen()
        val parent = activity.findViewById<TextView>(R.id.guidanceSectionHeading).parent as ViewGroup
        fun at(id: Int) = parent.indexOfChild(activity.findViewById(id))

        assertEquals(0, at(R.id.searchSoundHeading), "the search sound opens the screen")
        assertTrue(at(R.id.searchSoundRadioGroup) < at(R.id.guidanceSectionHeading))
        assertEquals(at(R.id.guidanceSectionHeading) + 1, at(R.id.guidanceTonesSwitch), "«Guía» goes straight to its switches")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the search sound reads in American English`() {
        // RDD R3-002: "high" alone could mean loud, so the pitch is said.
        val activity = settingsScreen()

        assertEquals("Search sound", activity.findViewById<TextView>(R.id.searchSoundHeading).text.toString())
        assertEquals("What you hear while you look for a code.", activity.findViewById<TextView>(R.id.searchSoundDescription).text.toString())
        assertEquals("High-pitched sound", activity.radio(R.id.searchSoundHighRadio).text.toString())
        assertEquals("Low-pitched sound", activity.radio(R.id.searchSoundLowRadio).text.toString())
        assertEquals("No sound", activity.radio(R.id.searchSoundOffRadio).text.toString())
    }

    @Test
    fun `high is chosen by default`() {
        assertTrue(settingsScreen().radio(R.id.searchSoundHighRadio).isChecked)
    }

    @Test
    fun `choosing low keeps the search sound on and saves low`() {
        settingsScreen().radio(R.id.searchSoundLowRadio).performClick()

        assertEquals(SearchSound.LOW, store.load())
        assertTrue(channels().searchPing)
    }

    @Test
    fun `choosing no sound turns the search sound off and keeps the pitch`() {
        store.save(SearchSound.LOW)
        settingsScreen().radio(R.id.searchSoundOffRadio).performClick()

        assertFalse(channels().searchPing)
        assertEquals(SearchSound.LOW, store.load())
    }

    @Test
    fun `a search ping switched off before shows no sound and high turns it on again`() {
        ChannelSettingsStore(context).save(GuidanceChannels(searchPing = false))
        val activity = settingsScreen()
        assertTrue(activity.radio(R.id.searchSoundOffRadio).isChecked)

        activity.radio(R.id.searchSoundHighRadio).performClick()

        assertTrue(channels().searchPing)
        assertEquals(SearchSound.HIGH, store.load())
    }

    // -- «Escuchar sonido» -----------------------------------------------------------------------

    private fun Activity.preview() =
        javaClass.getDeclaredField("searchSoundPreview").apply { isAccessible = true }.get(this) as ToneRenderer

    /** Runs «Escuchar sonido», the screen reader action on the radio button [id]. */
    private fun Activity.listen(id: Int) {
        val radio = radio(id)
        val action = radio.createAccessibilityNodeInfo().actionList.first { it.label == "Escuchar sonido" }
        radio.performAccessibilityAction(action.id, null)
    }

    @Test
    fun `the listen action plays the low sound for a moment without choosing it`() {
        val activity = settingsScreen()

        activity.listen(R.id.searchSoundLowRadio)

        assertTrue(activity.preview().isRunning, "the sound plays")
        assertTrue(activity.preview().isLoopingSample, "it is the wood block")
        assertTrue(activity.radio(R.id.searchSoundHighRadio).isChecked, "listening does not choose it")
        assertEquals(SearchSound.HIGH, store.load())
        // At least 3 seconds, since the screen reader can lower the start.
        idle(3_000)
        assertTrue(activity.preview().isRunning, "it outlasts the screen reader's voice")
        idle(1_000)
        assertFalse(activity.preview().isRunning, "the preview stops by itself")
    }

    @Test
    fun `the listen action plays the high ping`() {
        val activity = settingsScreen()

        activity.listen(R.id.searchSoundHighRadio)

        assertTrue(activity.preview().isRunning)
        assertFalse(activity.preview().isLoopingSample, "it is the synthesized ping")
        assertFalse(activity.preview().isSilent)
    }

    @Test
    fun `no sound has nothing to listen to`() {
        val radio = settingsScreen().radio(R.id.searchSoundOffRadio)

        assertFalse(radio.createAccessibilityNodeInfo().actionList.any { it.label == "Escuchar sonido" })
    }

    // -- Marking a sound plays it ----------------------------------------------------------------

    private fun idle(millis: Long) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(millis))

    @Test
    fun `marking low plays the wood block after the screen reader`() {
        val activity = settingsScreen()

        activity.radio(R.id.searchSoundLowRadio).performClick()

        assertFalse(activity.preview().isRunning, "it waits for the screen reader's «marcado»")
        idle(1_000)
        assertTrue(activity.preview().isRunning, "the sound plays once the screen reader is quiet")
        assertTrue(activity.preview().isLoopingSample, "it is the wood block")
        assertEquals(SearchSound.LOW, store.load(), "marking still chooses it")
        idle(4_000)
        assertFalse(activity.preview().isRunning, "the preview stops by itself")
    }

    @Test
    fun `marking high plays the ping`() {
        store.save(SearchSound.LOW)
        val activity = settingsScreen()

        activity.radio(R.id.searchSoundHighRadio).performClick()
        idle(1_000)

        assertTrue(activity.preview().isRunning)
        assertFalse(activity.preview().isLoopingSample, "it is the synthesized ping")
    }

    @Test
    fun `marking the sound already chosen plays it again`() {
        val activity = settingsScreen()

        activity.radio(R.id.searchSoundHighRadio).performClick()
        idle(1_000)

        assertTrue(activity.preview().isRunning)
    }

    @Test
    fun `marking no sound plays nothing`() {
        val activity = settingsScreen()

        activity.radio(R.id.searchSoundOffRadio).performClick()
        idle(1_000)

        assertFalse(activity.preview().isRunning)
    }

    @Test
    fun `marking no sound right after low keeps the low sound from playing`() {
        val activity = settingsScreen()

        activity.radio(R.id.searchSoundLowRadio).performClick()
        activity.radio(R.id.searchSoundOffRadio).performClick()
        idle(1_000)

        assertFalse(activity.preview().isRunning)
    }

    // -- The scan screen -------------------------------------------------------------------------

    private fun Activity.tones() =
        javaClass.getDeclaredField("toneRenderer").apply { isAccessible = true }.get(this) as ToneRenderer

    private fun scanningWithNothingInView(): ScanActivity {
        val activity = Robolectric.buildActivity(ScanActivity::class.java).create().start().resume().get()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        activity.simulateFrameForTest(DetectionFrame(box = null, decoded = false, timestampMillis = 0L))
        return activity
    }

    @Test
    fun `high searches with the ping`() {
        val tones = scanningWithNothingInView().tones()

        assertFalse(tones.isSilent)
        assertFalse(tones.isLoopingSample)
    }

    @Test
    fun `low searches with the wood block`() {
        store.save(SearchSound.LOW)

        val tones = scanningWithNothingInView().tones()

        assertFalse(tones.isSilent)
        assertTrue(tones.isLoopingSample)
    }

    @Test
    fun `no sound searches in silence`() {
        ChannelSettingsStore(context).save(GuidanceChannels(searchPing = false))
        store.save(SearchSound.LOW)

        assertTrue(scanningWithNothingInView().tones().isSilent)
    }

    // -- The low sample --------------------------------------------------------------------------

    @Test
    fun `the low sample is the bundled wood block at the matched level`() {
        val samples = assertNotNull(loadSearchSample(context, R.raw.search_sound_low))

        // 6.3 s of 16-bit mono at 44.1 kHz; the file's peak 16365 times 0.86.
        assertEquals(277_830, samples.size)
        assertEquals(14_073, samples.maxOf { kotlin.math.abs(it.toInt()) })
    }

    @Test
    fun `bytes that are not 16-bit mono PCM give no sample`() {
        assertEquals(null, decodeSearchSample(ByteArray(100) { 7 }))
    }
}
