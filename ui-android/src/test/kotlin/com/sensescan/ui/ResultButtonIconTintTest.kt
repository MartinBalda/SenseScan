package com.sensescan.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A result button's icon is painted in its label's enabled colour: white on the filled Primary,
 * the outline blue on Secondary. Seen on a Moto G9 Plus: icons set on buttons built
 * in code drew in the style's disabled colour (dark on the Primary fill, pale on Secondary) while
 * the labels were right. Robolectric does not reproduce the state problem, so the device check was
 * the RED; this pins the fix, a colour filter the style's drawableTint cannot override.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ResultButtonIconTintTest {

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).create().get().apply {
        setTheme(R.style.Theme_SenseScan)
    }

    /** The sized icons are layer-list wrappers; the filter lands on the vector inside. */
    private val Drawable?.paintFilter: ColorFilter?
        get() = when (this) {
            is LayerDrawable -> getDrawable(0).colorFilter
            else -> this?.colorFilter
        }

    @Test
    fun `every level paints its icon in the enabled label colour`() {
        val activity = activity()
        for (level in ActionLevel.values()) {
            val button = activity.newActionButton("Copy", level, R.drawable.sensescan_ic_copy_22) {}
            val icon = checkNotNull(button.compoundDrawablesRelative[0]) { "$level has an icon" }
            val enabledLabel = button.textColors.getColorForState(intArrayOf(android.R.attr.state_enabled), Color.MAGENTA)

            assertEquals(PorterDuffColorFilter(enabledLabel, PorterDuff.Mode.SRC_IN), icon.paintFilter, "$level icon colour")
        }
    }

    @Test
    fun `the primary icon is white and the secondary icon is the outline blue`() {
        val activity = activity()
        val primary = activity.newActionButton("Choose another image", ActionLevel.PRIMARY, R.drawable.sensescan_ic_image_28) {}
        val secondary = activity.newActionButton("Copy", ActionLevel.SECONDARY, R.drawable.sensescan_ic_copy_22) {}

        assertEquals(PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN), primary.compoundDrawablesRelative[0].paintFilter)
        assertEquals(
            PorterDuffColorFilter(activity.getColor(R.color.sensescan_color_outline), PorterDuff.Mode.SRC_IN),
            secondary.compoundDrawablesRelative[0].paintFilter,
        )
    }
}
