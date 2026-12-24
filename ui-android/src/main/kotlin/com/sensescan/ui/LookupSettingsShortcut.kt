package com.sensescan.ui

import android.content.Context
import android.content.Intent

/**
 * Intent extra that makes [ChannelSettingsActivity] open scrolled to its product lookup
 * section, with that section's heading given accessibility focus. Used by the result
 * screens' "Turn on in Settings" button; a host that opens Settings itself can set it too.
 */
internal const val EXTRA_SCROLL_TO_LOOKUP_SECTION = "com.sensescan.ui.EXTRA_SETTINGS_SCROLL_TO_LOOKUP"

/** The intent behind "Turn on in Settings": Settings, scrolled to the product lookup section. */
internal fun lookupSettingsIntent(context: Context): Intent =
    Intent(context, ChannelSettingsActivity::class.java).putExtra(EXTRA_SCROLL_TO_LOOKUP_SECTION, true)
