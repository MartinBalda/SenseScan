package com.sensescan.sample

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.junit.runner.RunWith
import com.sensescan.ui.R as UiR
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Coming back from a scan with a code read but not used. Before any result was accepted, home
 * must not say "nothing scanned yet" next to "you went back without using the code": that pair
 * contradicts itself. It says one sentence instead. Once a result was accepted, that result
 * stays and the status line goes under it, as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeReadNotUsedTest {

    @Test
    fun `reading a code without using it on a fresh home shows one sentence, not the empty result`() {
        val activity = home()

        returnFromScan(activity, Activity.RESULT_CANCELED, readNotUsed())

        assertEquals(View.GONE, activity.lastResult().visibility, "lastResultText")
        assertEquals(View.VISIBLE, activity.status().visibility, "scanStatusText")
        assertEquals("You read a code but went back without accepting it.", activity.status().text.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the read but not used sentence reads in Spanish`() {
        val activity = home()

        returnFromScan(activity, Activity.RESULT_CANCELED, readNotUsed())

        assertEquals(View.GONE, activity.lastResult().visibility, "lastResultText")
        assertEquals("Leíste un código, pero volviste sin aceptarlo.", activity.status().text.toString())
    }

    @Test
    fun `an accepted result stays on screen when a later code is read and not used`() {
        val activity = home()
        returnFromScan(activity, Activity.RESULT_OK, used("7790001234567", "EAN_13", "Yerba mate 500 g"))

        returnFromScan(activity, Activity.RESULT_CANCELED, readNotUsed())

        assertEquals(View.VISIBLE, activity.lastResult().visibility, "lastResultText")
        assertEquals("Last result: Yerba mate 500 g.", activity.lastResult().text.toString())
        assertEquals("You read a code but went back without accepting it.", activity.status().text.toString())
    }

    @Test
    fun `a cancelled scan on a fresh home still keeps the empty result above it`() {
        val activity = home()

        returnFromScan(activity, Activity.RESULT_CANCELED, Intent())

        assertEquals(View.VISIBLE, activity.lastResult().visibility, "lastResultText")
        assertEquals("You have not scanned a code yet.", activity.lastResult().text.toString())
        assertEquals("Scan canceled.", activity.status().text.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `the cancelled sentence reads in Spanish, ending with a period like the line above it`() {
        val activity = home()

        returnFromScan(activity, Activity.RESULT_CANCELED, Intent())

        assertEquals("Escaneo cancelado.", activity.status().text.toString())
    }

    @Test
    fun `the scan card leaves a bottom margin under its last line, in portrait`() {
        assertCardBottomPadding()
    }

    @Test
    @Config(qualifiers = "land")
    fun `the scan card leaves a bottom margin under its last line, in landscape`() {
        assertCardBottomPadding()
    }

    @Test
    fun `the result lines sit 12dp below the buttons and line up with their outlines, in portrait`() {
        assertResultLines()
    }

    @Test
    @Config(qualifiers = "land")
    fun `the result lines sit 12dp below the buttons and line up with their outlines, in landscape`() {
        assertResultLines()
    }

    /** The status sat too close to the button above it, and further left than
     * the buttons. The two lines share one block: 12dp below the last button whichever lines
     * are shown, inset like the button outlines, with 4dp between the lines only when both show.
     */
    private fun assertResultLines() {
        val activity = home()
        val density = activity.resources.displayMetrics.density
        val lines = activity.findViewById<LinearLayout>(R.id.homeResultLines)
        assertEquals((12 * density).toInt(), (lines.layoutParams as ViewGroup.MarginLayoutParams).topMargin, "block topMargin")
        val inset = activity.resources.getDimensionPixelSize(UiR.dimen.sensescan_button_inset_horizontal)
        assertEquals(inset, lines.paddingStart, "block paddingStart")
        assertEquals(inset, lines.paddingEnd, "block paddingEnd")
        assertEquals(LinearLayout.SHOW_DIVIDER_MIDDLE, lines.showDividers)
        assertEquals((4 * density).toInt(), assertNotNull(lines.dividerDrawable).intrinsicHeight, "gap between the lines")
        for (line in listOf(activity.lastResult(), activity.status())) {
            assertEquals(lines, line.parent)
            assertEquals(0, (line.layoutParams as ViewGroup.MarginLayoutParams).topMargin, "line topMargin")
        }
    }

    private fun assertCardBottomPadding() {
        val activity = home()
        val card = activity.findViewById<ViewGroup>(R.id.homeScanCard)
        val density = activity.resources.displayMetrics.density
        assertEquals((16 * density).toInt(), card.paddingBottom, "card paddingBottom")
        assertEquals((12 * density).toInt(), card.paddingTop, "card paddingTop")
    }

    private fun home(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun MainActivity.lastResult(): TextView = findViewById(R.id.lastResultText)

    private fun MainActivity.status(): TextView = findViewById(R.id.scanStatusText)

    /** Opens the image scan screen from home and hands its result back, as the system would. */
    private fun returnFromScan(activity: MainActivity, resultCode: Int, data: Intent) {
        activity.findViewById<Button>(R.id.imageScanButton).performClick()
        val started = assertNotNull(shadowOf(activity).nextStartedActivityForResult, "scan screen started")
        shadowOf(activity).receiveResult(started.intent, resultCode, data)
    }

    // The wire format of :ui-android's ScanContract (internal there, so spelled out here).
    private fun readNotUsed() = Intent().putExtra("com.sensescan.ui.EXTRA_SCAN_READ_NOT_USED", true)

    private fun used(value: String, format: String, description: String) = Intent()
        .putExtra("com.sensescan.ui.EXTRA_SCAN_VALUE", value)
        .putExtra("com.sensescan.ui.EXTRA_SCAN_FORMAT_NAME", format)
        .putExtra("com.sensescan.ui.EXTRA_SCAN_DESCRIPTION", description)
}
