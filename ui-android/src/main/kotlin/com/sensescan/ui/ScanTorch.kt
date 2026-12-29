package com.sensescan.ui

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.Switch
import android.widget.TextView
import com.sensescan.guidance.torch.TorchMode
import com.sensescan.guidance.torch.TorchPolicy
import com.sensescan.guidance.wording.NoticeKeys

/**
 * The flashlight of [ScanActivity]: whether it is lit, its switch, the "Battery low: N%" line below
 * it, and the choice the person made by hand. The screen tells it when a scan starts, a frame
 * arrives or the camera stops; [setLight] asks the camera, and [readBattery] is where the battery
 * state comes from (never logged).
 */
internal class ScanTorch(
    private val switch: Switch,
    private val batteryLine: TextView,
    private val readBattery: () -> BatteryReading?,
    private val setLight: (Boolean) -> Unit,
) {
    /** Rebuilt by [useMode] on every resume and [TorchPolicy.reset] each time [onScanStart] (re)starts a scan; see T10f. */
    private var policy = TorchPolicy(TorchMode.AUTOMATIC)

    /**
     * The state the person chose with the switch during this visit, or null when they have not
     * touched it. Stopping the camera at a result turns the torch off, so "Scan again" (and coming
     * back from another screen, and a rotation) re-requests it on the new camera binding. It is
     * dropped when the torch mode changes in Settings.
     */
    private var userChoice: Boolean? = null

    /** The torch mode [policy] was last built from, to notice a change made in Settings. */
    private var modeInUse: TorchMode? = null

    /** Mirrors whether the torch is currently lit, for [switch]. */
    private var lit = false

    /** True from [onScanStart] to the first [onCameraStopped]: a later stop, with the light already out, says nothing about the scan. */
    private var scanning = false

    /** Whether the torch was lit when the last scan ended, so the package text screen can start the same way. */
    var litAtStop = false
        private set

    /** Set once per scan after the switch's visibility has been decided; see [showSwitchIfAvailable]. */
    private var availabilityKnown = false

    /** True while a result has the switch hidden; see [hideForResult]. */
    private var hiddenForResult = false

    /** Whether the switch was shown when the result replaced the live screen, so "Scan again" restores it. */
    private var shownBeforeResult = false

    private var batteryLineReadAt = 0L

    /** The battery level [policy] last read, so the low-battery dialog can name it. */
    var lastBatteryLevel: Int? = null
        private set

    /** The policy withheld a light in the dark, so the low-battery dialog says so. */
    val withheldInDark: Boolean get() = policy.withheldInDark

    init {
        switch.setOnCheckedChangeListener { _, checked -> if (checked != lit) toggle() }
    }

    fun restore(saved: Bundle) {
        if (saved.getBoolean(STATE_CHOSEN)) userChoice = saved.getBoolean(STATE_CHOICE)
        litAtStop = saved.getBoolean(STATE_LIT_AT_STOP)
        modeInUse = saved.getString(STATE_MODE_IN_USE)?.let { name -> runCatching { TorchMode.valueOf(name) }.getOrNull() }
    }

    fun save(out: Bundle) {
        out.putBoolean(STATE_CHOSEN, userChoice != null)
        out.putBoolean(STATE_CHOICE, userChoice == true)
        out.putBoolean(STATE_LIT_AT_STOP, litAtStop)
        // The mode the choice was made under, so a mode changed in Settings while the screen
        // is recreated still drops the choice on the next resume.
        out.putString(STATE_MODE_IN_USE, modeInUse?.name)
    }

    /**
     * A fresh [TorchPolicy] per resume: the user may have just changed the torch mode on the
     * settings screen and come back. It is reset in [onScanStart], not here, since a scan may
     * already be running (the resume did not necessarily follow a restart of it).
     */
    fun useMode(mode: TorchMode) {
        if (modeInUse != null && modeInUse != mode) userChoice = null
        modeInUse = mode
        policy = TorchPolicy(mode, lowBattery = ::isBatteryLow)
    }

    /** What the person chose by hand wins, in every mode; without a choice, only "Always on" lights a new scan by itself. */
    fun onScanStart() {
        scanning = true
        policy.reset()
        availabilityKnown = false
        val choice = userChoice
        if (choice != null) policy.onUserToggle()
        lit = choice ?: policy.startsLit()
        request(lit, "scan_start")
        updateSwitch()
        // A hand-lit torch restored for this scan: the line follows the real torch and battery.
        if (lit) updateBatteryLine()
    }

    /**
     * [hasTorch] is only known once the camera has actually bound (see `CodeScanner.hasTorch`); by
     * the time the first frame arrives, binding has completed. A late first frame after a result
     * must not bring the switch back: the camera is off.
     */
    fun showSwitchIfAvailable(hasTorch: () -> Boolean) {
        if (availabilityKnown) return
        availabilityKnown = true
        if (hiddenForResult) shownBeforeResult = hasTorch() else switch.visibility = if (hasTorch()) View.VISIBLE else View.GONE
    }

    /** Lights the torch when the policy finds this frame's [luma] dark enough; returns whether it did. */
    fun lightIfDark(luma: Int, now: Long): Boolean {
        if (!policy.onFrame(luma, now)) return false
        lit = true
        request(true, "auto_dark")
        updateSwitch()
        return true
    }

    /** The next battery read for the line, at most every few seconds; only while the line is on screen. */
    fun refreshBatteryLine(now: Long) {
        if (batteryLine.visibility != View.VISIBLE) return
        if (now - batteryLineReadAt < BATTERY_LINE_REFRESH_MILLIS) return
        updateBatteryLine()
    }

    /** Stopping the camera already turned the torch off; mirrored here so the switch is not left saying it is lit. */
    fun onCameraStopped() {
        if (scanning) litAtStop = lit
        scanning = false
        lit = false
        Log.d(LOG_TAG, "requested=false reason=camera_stopped")
        updateSwitch()
    }

    /** With a result on screen the camera is off, so the switch means nothing; [showAfterResult] undoes it. */
    fun hideForResult() {
        if (!hiddenForResult) shownBeforeResult = switch.visibility == View.VISIBLE
        hiddenForResult = true
        switch.visibility = View.GONE
    }

    fun showAfterResult() {
        hiddenForResult = false
        switch.visibility = if (shownBeforeResult) View.VISIBLE else View.GONE
    }

    /** True once when the policy withheld a light for a low battery. */
    fun takeWithheldNotice(): Boolean = policy.takeWithheldNotice()

    /**
     * The darkness rule in Automatic may still withhold a light: the battery is low, and no frame
     * came yet or dark frames are counting.
     */
    fun mayStillWithhold(): Boolean =
        modeInUse == TorchMode.AUTOMATIC && isBatteryLow() && (!availabilityKnown || policy.darknessPending)

    /** The user flipped [switch]: applies it and stops automatic control for the rest of this session (see [TorchPolicy.onUserToggle]). */
    private fun toggle() {
        policy.onUserToggle()
        lit = !lit
        userChoice = lit
        request(lit, "user")
        updateSwitch()
        if (lit) updateBatteryLine()
    }

    private fun isBatteryLow(): Boolean {
        val reading = readBattery()
        lastBatteryLevel = reading?.levelPercent
        return reading?.isLow == true
    }

    /**
     * The torch is on by the person's own choice: while the battery is low, a plain line below
     * the switch says so. It is announced once, when it appears (it is not a live region, so
     * nothing reads it twice), and hidden as soon as a read finds the battery fine.
     */
    private fun updateBatteryLine() {
        batteryLineReadAt = SystemClock.elapsedRealtime()
        val reading = readBattery()
        if (!lit || reading?.isLow != true) {
            batteryLine.visibility = View.GONE
            return
        }
        val wasShown = batteryLine.visibility == View.VISIBLE
        batteryLine.text = batteryLine.resources.wordingText(NoticeKeys.torchBattery, reading.levelPercent)
        batteryLine.visibility = View.VISIBLE
        if (!wasShown) batteryLine.announceForAccessibility(batteryLine.text)
    }

    /**
     * The single place the camera is asked for a torch state, logged under `SenseScanTorch`
     * so it can be compared with `adb shell dumpsys media.camera` on a device. It carries
     * the requested state and a fixed reason only, never anything that was scanned.
     */
    private fun request(on: Boolean, reason: String) {
        Log.d(LOG_TAG, "requested=$on reason=$reason")
        setLight(on)
    }

    /**
     * Mirrors [lit] on [switch]. The switch's listener only acts when the checked state differs
     * from [lit], so setting it here, after [lit] has already been updated, cannot loop back into [toggle].
     */
    private fun updateSwitch() {
        switch.isChecked = lit
        // Torch off (by hand, or the scan ended): the battery line has nothing left to say.
        if (!lit) batteryLine.visibility = View.GONE
    }

    private companion object {
        /** How often the battery is read again while the battery line is shown. */
        const val BATTERY_LINE_REFRESH_MILLIS = 5_000L
        const val STATE_CHOSEN = "torchChosen"
        const val STATE_CHOICE = "torchChoice"
        const val STATE_LIT_AT_STOP = "torchLitAtStop"
        const val STATE_MODE_IN_USE = "torchModeInUse"
        const val LOG_TAG = "SenseScanTorch"
    }
}
