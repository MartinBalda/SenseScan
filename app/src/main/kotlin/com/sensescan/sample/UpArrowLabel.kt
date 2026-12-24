package com.sensescan.sample

import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

/**
 * Names this screen's up arrow "Navigate up" / "Navegar hacia arriba", the same words the
 * `:ui-android` screens use. Call it after the up indicator is on: AppCompat sets its own
 * description then ("Desplazarse hacia arriba" in Spanish) and would otherwise win.
 */
internal fun AppCompatActivity.labelUpArrow() {
    findViewById<Toolbar>(R.id.toolbar).navigationContentDescription = getString(R.string.navigate_up_description)
}
