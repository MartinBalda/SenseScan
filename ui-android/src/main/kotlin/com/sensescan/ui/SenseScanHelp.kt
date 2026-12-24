package com.sensescan.ui

import android.content.Context
import android.content.Intent

/**
 * How a host app supplies a help screen for SenseScan's camera and image screens.
 *
 * Those screens show a "Help" icon in their toolbar only when the host's own package can
 * answer [ACTION_HELP]. To supply one, declare the action on a help activity of the host:
 *
 * ```xml
 * <activity android:name=".MyHelpActivity" android:exported="false">
 *     <intent-filter>
 *         <action android:name="io.github.martinbalda.sensescan.action.HELP" />
 *         <category android:name="android.intent.category.DEFAULT" />
 *     </intent-filter>
 * </activity>
 * ```
 *
 * The intent is restricted to the host's own package, so no other app can answer it and the
 * activity can stay unexported. With no such activity the icon is hidden and only "Settings"
 * shows. This adds no API to the result contracts.
 */
object SenseScanHelp {
    /** The implicit intent action a host declares on its help activity. */
    const val ACTION_HELP: String = "io.github.martinbalda.sensescan.action.HELP"

    /** The intent the toolbar's Help icon starts: [ACTION_HELP], inside [context]'s own package. */
    internal fun intent(context: Context): Intent =
        Intent(ACTION_HELP).setPackage(context.packageName)

    /** True when the host's own package declares an activity for [ACTION_HELP]. */
    internal fun isAvailable(context: Context): Boolean =
        intent(context).resolveActivity(context.packageManager) != null
}
