package com.sensescan.ui

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

/**
 * Installs the `sensescan_up_toolbar` toolbar (id `toolbar`) as this screen's action bar,
 * with the up arrow, the host app's icon and name, and without a title: the screen's in-content heading is its visible
 * title, so a toolbar title would be read twice by a screen reader.
 *
 * The arrow is always labelled with this library's own string, "Navigate up" / "Navegar hacia
 * arriba", set after the up indicator is on so AppCompat's default (which reads "Desplazarse
 * hacia arriba" in Spanish) never wins and the label is the same in every host.
 *
 * [withActions] also adds the Help and Settings icons at the end (camera and image screens only).
 *
 * The screen should override `onSupportNavigateUp` with [navigateUpLikeBack].
 */
internal fun AppCompatActivity.installUpToolbar(withActions: Boolean = false) {
    val toolbar: Toolbar = findViewById(R.id.toolbar)
    setSupportActionBar(toolbar)
    supportActionBar?.setDisplayShowTitleEnabled(false)
    supportActionBar?.setDisplayHomeAsUpEnabled(true)
    toolbar.navigationContentDescription = getString(R.string.sensescan_navigate_up_description)
    bindToolbarBrand(toolbar)
    if (withActions) installToolbarActions(toolbar)
}

/**
 * Adds the Help and Settings icons at the end of [toolbar]. Opt-in: only the camera and
 * image screens ask for them. Help shows only when the host supplies a help screen (see
 * [SenseScanHelp]); Settings always opens [ChannelSettingsActivity]. Added last, after the up
 * arrow and the brand, so the reading order is up, Help, Settings.
 */
private fun AppCompatActivity.installToolbarActions(toolbar: Toolbar) {
    val actions = layoutInflater.inflate(R.layout.sensescan_toolbar_actions, toolbar, false)
    actions.layoutParams = Toolbar.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        Gravity.END or Gravity.CENTER_VERTICAL,
    )
    toolbar.addView(actions)
    val help: View = actions.findViewById(R.id.toolbarHelpButton)
    if (SenseScanHelp.isAvailable(this)) {
        help.visibility = View.VISIBLE
        help.setOnClickListener { startActivity(SenseScanHelp.intent(this)) }
    }
    actions.findViewById<View>(R.id.toolbarSettingsButton).setOnClickListener {
        startActivity(Intent(this, ChannelSettingsActivity::class.java))
    }
}

/**
 * Fills the brand included in the toolbar with the host app's own icon and label, so the
 * library shows whichever app embeds it instead of hardcoding SenseScan. The brand is
 * hidden from screen readers in its layout.
 */
private fun AppCompatActivity.bindToolbarBrand(toolbar: Toolbar) {
    val icon: ImageView = toolbar.findViewById(R.id.sensescanBrandIcon)
    val name: TextView = toolbar.findViewById(R.id.sensescanBrandName)
    icon.setImageDrawable(applicationInfo.loadIcon(packageManager))
    name.text = applicationInfo.loadLabel(packageManager)
}

/**
 * Up behaves exactly like the system back: it goes through the back dispatcher, so the
 * result the screen already set for "back out now" (cancelled, an error, or read but not
 * used) reaches the caller unchanged.
 */
internal fun AppCompatActivity.navigateUpLikeBack(): Boolean {
    onBackPressedDispatcher.onBackPressed()
    return true
}
