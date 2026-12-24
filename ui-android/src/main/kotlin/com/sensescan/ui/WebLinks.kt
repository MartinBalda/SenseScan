package com.sensescan.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

/**
 * The intent that opens [uri]: for an `http` or `https` address, a Custom Tab (the page
 * opens inside the app, with a close button and the page title, and "Open in browser" in
 * its menu); for anything else, a plain [Intent.ACTION_VIEW], unchanged.
 *
 * A Custom Tabs intent is an ordinary `ACTION_VIEW` carrying extra options, so a browser
 * without Custom Tabs support still opens it as a normal page: the fallback to the default
 * browser needs no extra code. Only web links should come through here; WhatsApp, the
 * dialer, mail, Wi-Fi, contact and calendar keep building their own intents.
 */
fun webLinkIntent(uri: Uri): Intent {
    if (uri.scheme?.lowercase() !in WEB_SCHEMES) return Intent(Intent.ACTION_VIEW, uri)
    return CustomTabsIntent.Builder()
        .setShowTitle(true)
        .build()
        .intent
        .setData(uri)
}

/**
 * Starts [webLinkIntent] for [uri] from [context]. An activity is the normal case. For any
 * other context (an application or service context) the intent gets
 * [Intent.FLAG_ACTIVITY_NEW_TASK], which the system requires there; activities are unchanged.
 *
 * @throws ActivityNotFoundException when no browser can open it; each screen already
 * catches that and shows its own "no browser" message.
 */
fun openWebLink(context: Context, uri: Uri) {
    val intent = webLinkIntent(uri)
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private val WEB_SCHEMES = setOf("http", "https")
