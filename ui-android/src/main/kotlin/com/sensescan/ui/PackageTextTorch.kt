package com.sensescan.ui

import android.os.Bundle
import android.view.View
import android.widget.Switch

/**
 * The flashlight of [PackageTextActivity], as on the iPhone: its [switch] is there while a camera
 * that has one looks for text, starts as the scan left it ([litByScan]) and then follows the person.
 * The camera puts the light out each time it stops, so each start asks for it again with [setLight].
 */
internal class PackageTextTorch(
    private val switch: Switch,
    litByScan: Boolean,
    saved: Bundle?,
    private val setLight: (Boolean) -> Unit,
) {
    /** What the scan left, then what the person chose; kept for "Scan text again", a return and a rotation. */
    private var wanted = saved?.getBoolean(STATE_WANTED) ?: litByScan

    init {
        // The view would restore its own state after onCreate, against the one kept here.
        switch.isSaveEnabled = false
        switch.isChecked = wanted
        switch.setOnCheckedChangeListener { _, checked ->
            wanted = checked
            setLight(checked)
        }
    }

    fun onCameraRuns(hasTorch: Boolean) {
        switch.visibility = if (hasTorch) View.VISIBLE else View.GONE
        if (hasTorch && wanted) setLight(true)
    }

    /** The camera has nothing left to look for: the text was read, or it failed. */
    fun hide() {
        switch.visibility = View.GONE
    }

    fun save(out: Bundle) = out.putBoolean(STATE_WANTED, wanted)

    private companion object {
        const val STATE_WANTED = "packageTextTorchWanted"
    }
}
