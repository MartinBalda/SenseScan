package com.sensescan.ui

import com.sensescan.guidance.result.resultLinkOf
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.net.toUri
import com.sensescan.guidance.content.LinkWarning
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.WifiAddOutcome
import com.sensescan.guidance.content.WifiJoinPlan
import com.sensescan.guidance.content.epochMillisOf
import com.sensescan.guidance.content.linkWarningDetailsOf
import com.sensescan.guidance.content.passkeySignInAddressOf
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.guidance.content.whatsAppDigitsOf
import com.sensescan.guidance.content.wifiAddOutcomeOf
import com.sensescan.guidance.content.wifiJoinPlan
import com.sensescan.guidance.content.wifiPasswordOf
import com.sensescan.guidance.result.linkWarningSentences as coreLinkWarningSentences
import com.sensescan.guidance.result.linkWarningsWithSentences as coreLinkWarningsWithSentences
import com.sensescan.guidance.result.warningMessage as coreWarningMessage
import com.sensescan.guidance.result.warningMessageKey as coreWarningMessageKey
import com.sensescan.guidance.wording.OutcomeKeys
import com.sensescan.guidance.wording.PhraseKey

/**
 * The system-mediated intents behind T11's tester-approved actions -- shared by
 * [ScanActivity] and [ImageScanActivity] so both screens act identically on the same
 * [ScannedContent]. Everything here only builds an [Intent] (or picks which of two to
 * build, for Wi-Fi); nothing starts an activity by itself. Each screen stays the one
 * place that actually calls `startActivity`, catches
 * [android.content.ActivityNotFoundException] and announces the outcome through its
 * own existing speech path -- see [ScanActivity.performContentAction] and
 * [ImageScanActivity.performContentAction].
 *
 * Per the feature's scope: **Payment, ProductNumber, PlainText, Email, Sms and
 * GeoPoint have no action here at all** -- the actionable kinds are a link, Wi-Fi, a
 * contact, an event, a phone and a passkey sign-in code, and payment in particular is
 * never acted on, announced only.
 *
 * This file touches two sensitive values. A passkey sign-in code is good for one sign-in:
 * [passkeySignInIntent] puts it in the intent opened at the tap, and it is never shown,
 * spoken or logged here. The other is the Wi-Fi password: [wifiAddNetworkIntent]
 * is the only call site in this feature that calls [wifiPasswordOf], reading it
 * straight out of the raw scanned text and handing it directly to
 * [WifiNetworkSuggestion.Builder] -- never assigned to a field, shown, spoken or
 * logged. See [ScannedContent.Wifi]'s own KDoc for the rest of that rule.
 */
internal object ContentActions {

    /** [webLinkIntent] on [url] (a Custom Tab), restricted to a browser via [Intent.CATEGORY_BROWSABLE]. */
    fun openInBrowserIntent(url: String): Intent =
        webLinkIntent(url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)

    /** The intent Android would resolve to find what opens [url]: a browsable view, with no Custom Tab extras. */
    fun linkViewIntent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)

    /**
     * The name of the one installed app that opens [url] when it is not a browser (wa.me in
     * WhatsApp), or null: no handler, the system chooser (several apps could open it), or a
     * browser. A browser is any app that also handles a generic `https` address. Needs the
     * `<queries>` entry in the manifest for package visibility on API 30+.
     */
    fun appOpeningLink(packageManager: PackageManager, url: String): String? =
        namedAppFor(packageManager, url)?.first

    /**
     * The (label, package) of the app [appOpeningLink] names. When the system reports its chooser
     * (a verified app and a browser both match, Samsung A21s), the app is looked for among all
     * the handlers: browsers and the chooser dropped, exactly one app left names it.
     */
    private fun namedAppFor(packageManager: PackageManager, url: String): Pair<String, String>? {
        val intent = linkViewIntent(url)
        val handler = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.takeIf { it.activityInfo != null }
            ?: return null
        val browsers = packageManager.queryIntentActivities(linkViewIntent(GENERIC_WEB_ADDRESS), PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
        val app = if (isNamedApp(handler.activityInfo.packageName, handler.activityInfo.name, browsers)) {
            handler
        } else if (!isChooser(handler.activityInfo.packageName, handler.activityInfo.name)) {
            // A browser opens it, so no app is named, even when another app also matches.
            return null
        } else {
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .filter { candidate -> candidate.activityInfo?.let { isNamedApp(it.packageName, it.name, browsers) } == true }
                .distinctBy { it.activityInfo.packageName }
                .singleOrNull()
                ?: return null
        }
        val label = app.loadLabel(packageManager).toString().takeIf { it.isNotBlank() } ?: return null
        return label to app.activityInfo.packageName
    }

    /**
     * The web link [content] offers to open, or null: a web link itself, a GS1 Digital Link, or
     * the official page of an ARCA or Spanish invoice. The one place that says which kinds have a link.
     */
    fun linkOf(content: ScannedContent): ScannedContent.WebLink? = resultLinkOf(content)

    /**
     * [appOpeningLink] for the link [content] offers, resolved once when the result is shown and
     * kept with it: the sentence, details, button, confirmation and launch all read this one answer.
     */
    fun resolveLinkApp(packageManager: PackageManager, content: ScannedContent): LinkApp? {
        val link = linkOf(content) ?: return null
        return namedAppFor(packageManager, link.url)?.let { (name, packageName) -> LinkApp(link.url, name, packageName) }
    }

    /**
     * The intent "Open" launches for [url]: the plain view intent, restricted to [packageName],
     * when [opensIn] names the app that opens it, so that app is the one that starts (no Custom
     * Tab options for it to ignore, no chooser); a Custom Tab ([openInBrowserIntent]) otherwise.
     */
    fun openLinkIntent(url: String, opensIn: String?, packageName: String? = null): Intent =
        if (opensIn == null) openInBrowserIntent(url) else linkViewIntent(url).apply { packageName?.let(::setPackage) }

    /** True when [packageName] is a single app worth naming: neither the system chooser nor one of [browsers]. */
    internal fun isNamedApp(packageName: String, activityName: String, browsers: Set<String>): Boolean =
        !isChooser(packageName, activityName) && packageName !in browsers

    /** True for the system chooser Android reports when several apps could open a link. */
    private fun isChooser(packageName: String, activityName: String): Boolean =
        packageName == "android" || activityName.endsWith("ResolverActivity")

    private const val GENERIC_WEB_ADDRESS = "https://example.com"

    /** "Open link", or "Open in <app>" when [opensIn] names the app that opens it. */
    fun openLinkLabel(resources: Resources, opensIn: String?): String =
        if (opensIn == null) {
            resources.getString(R.string.sensescan_action_open_link)
        } else {
            resources.getString(R.string.sensescan_action_open_link_in_app, opensIn)
        }

    /**
     * [product]'s original GS1 Digital Link address, as a [ScannedContent.WebLink]
     * so it reuses [openLinkDialogMessage] and [openInBrowserIntent] exactly like any
     * other link -- same host-naming and same warnings. Always non-null when
     * [ScannedContent.Gs1Product.link] itself is set: `parseGs1DigitalLink` only ever
     * assigns it from an already-validated `http`/`https` URL. Null (no action at all)
     * for a GS1 element string, which carries no link to open.
     */
    fun gs1LinkAsWebLink(product: ScannedContent.Gs1Product): ScannedContent.WebLink? =
        product.link?.let { webLinkOf(it) as? ScannedContent.WebLink }

    /** The address of an ARCA invoice QR as a [ScannedContent.WebLink], so "Open link" works as for any link. */
    fun invoiceLinkAsWebLink(invoice: ScannedContent.ArcaInvoice): ScannedContent.WebLink? =
        webLinkOf(invoice.url) as? ScannedContent.WebLink

    /** The AEAT verification address of a Spanish invoice QR as a [ScannedContent.WebLink], for "Open link". */
    fun invoiceLinkAsWebLink(invoice: ScannedContent.SpainInvoice): ScannedContent.WebLink? =
        webLinkOf(invoice.url) as? ScannedContent.WebLink

    /**
     * The confirmation message for "Open link": the registrable domain first (falling
     * back to the real host when none is known -- never the raw url, which is exactly
     * what a look-alike user-info prefix would otherwise let hide the real
     * destination), then one plain sentence per [linkWarningDetailsOf] warning, in the
     * fixed order it produces them -- [LinkWarning.EMBEDDED_DOMAIN] naming the domain
     * it found and [LinkWarning.LOOKALIKE_BRAND] naming the brand it found, both
     * through [warningMessage].
     */
    fun openLinkDialogMessage(resources: Resources, link: ScannedContent.WebLink, opensIn: String? = null): String {
        val message = StringBuilder(
            resources.getString(R.string.sensescan_open_link_message, link.registrableDomain ?: link.host),
        )
        opensIn?.let { message.append(' ').append(resources.getString(R.string.sensescan_open_link_in_app, it)) }
        linkWarningSentences(resources, link.url).forEach { message.append(' ').append(it) }
        return message.toString()
    }

    /**
     * Every [linkWarningDetailsOf] warning for [url] with its sentence, in the fixed
     * order it produces them. The single source of these sentences: the "Open link"
     * confirmation, the result details, the spoken result sentence and
     * [ScanResult.warnings] all read them from here, so the wording can never drift
     * between what is heard, shown and handed to a host.
     */
    fun linkWarningsWithSentences(resources: Resources, url: String): List<Pair<LinkWarning, String>> =
        coreLinkWarningsWithSentences(resources.wordingLanguage(), url)

    /** [linkWarningsWithSentences]'s sentences alone. */
    fun linkWarningSentences(resources: Resources, url: String): List<String> =
        coreLinkWarningSentences(resources.wordingLanguage(), url)

    /**
     * The catalog key of [warning]'s sentence, shared by the open-link confirmation and the
     * result details. [LinkWarning.EMBEDDED_DOMAIN] and [LinkWarning.LOOKALIKE_BRAND]'s
     * sentences each take a `%1$s` argument (the domain name, the brand display name),
     * unlike every other warning here -- use [warningMessage] instead of calling
     * `resources.wordingText(warningMessageKey(warning))` directly for either of them.
     */
    fun warningMessageKey(warning: LinkWarning): PhraseKey = coreWarningMessageKey(warning)

    /**
     * [warningMessageKey]'s sentence for [warning], formatted with [embeddedDomain] for
     * [LinkWarning.EMBEDDED_DOMAIN] or [lookalikeBrand] for [LinkWarning.LOOKALIKE_BRAND]
     * -- the only two warnings whose sentence names anything; every other warning
     * ignores both arguments entirely. Shared by [openLinkDialogMessage] and
     * [com.sensescan.ui.linkWarningLines] so the "Open link" confirmation and the
     * result details never word either warning differently. The sentences come from the
     * shared core `warningMessage` in `:guidance-core`.
     */
    fun warningMessage(resources: Resources, warning: LinkWarning, embeddedDomain: String?, lookalikeBrand: String? = null): String =
        coreWarningMessage(resources.wordingLanguage(), warning, embeddedDomain, lookalikeBrand)

    /**
     * True from Android 11 (API 30, when [Settings.ACTION_WIFI_ADD_NETWORKS] itself was
     * introduced) for a security type [WifiNetworkSuggestion] can actually express.
     * WEP has no suggestion support at all, and an unrecognised type is never guessed
     * at as WPA -- both fall back to plain Wi-Fi settings instead (see
     * [wifiSettingsIntent]).
     */
    fun canSuggestWifiNetwork(security: ScannedContent.WifiSecurity): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            security != ScannedContent.WifiSecurity.WEP &&
            security != ScannedContent.WifiSecurity.UNKNOWN

    /**
     * The system's own add-network confirmation for [wifi] (API 30+ only; see
     * [canSuggestWifiNetwork]) -- Android's own dialog is what actually joins the
     * network, never this app. [rawValue] (the original scanned `WIFI:` text) is read
     * through [wifiPasswordOf] only here, only for a secured network's `Builder` call
     * that needs it, and only for as long as it takes to pass it along; it is never
     * kept in a field.
     *
     * Null whenever the pure [wifiJoinPlan] decides [WifiJoinPlan.OPEN_SETTINGS] --
     * critically, a [ScannedContent.WifiSecurity.WPA] network whose password
     * [wifiPasswordOf] could not actually extract from [rawValue] never reaches
     * [WifiNetworkSuggestion.Builder] at all, so it is never offered to the system as an
     * open network with no password. Also null when [WifiNetworkSuggestion.Builder]
     * itself refuses [wifi] -- an SSID longer than the 32 bytes Wi-Fi allows is the
     * realistic case, since a scanned `WIFI:` code is attacker-controlled and
     * [ScannedContent.Wifi.ssid] is only capped at 500 characters, far more than a real
     * SSID could ever be. Either way the caller falls back to [wifiSettingsIntent]
     * exactly as it already does for WEP or an unsupported API level, rather than
     * letting the confirmation crash on a hostile code or lie about a network's
     * security.
     *
     * Guards its own API level (rather than trusting every caller to have already
     * checked [canSuggestWifiNetwork]) so the [WifiNetworkSuggestion] API below 30 is
     * never reached from this function at all, satisfied within this one method for
     * lint's own new-API check.
     */
    fun wifiAddNetworkIntent(wifi: ScannedContent.Wifi, rawValue: String): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val password = wifiPasswordOf(rawValue)
        val plan = wifiJoinPlan(wifi.security, hasPassword = wifi.hasPassword, passwordPresent = password != null)
        if (plan == WifiJoinPlan.OPEN_SETTINGS) return null
        return try {
            val builder = WifiNetworkSuggestion.Builder().setSsid(wifi.ssid)
            if (plan == WifiJoinPlan.SUGGEST_WPA) {
                builder.setWpa2Passphrase(requireNotNull(password) { "SUGGEST_WPA implies passwordPresent" })
            }
            val suggestion = builder.build()
            Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
                .putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(suggestion))
        } catch (error: IllegalArgumentException) {
            null
        }
    }

    /**
     * What to tell the user once Android's add-network screen returns, or null to say
     * nothing. Only an already-saved network and a failed add are spoken: for those
     * Android shows no dialog at all (an already-saved network makes it finish at once),
     * so without this a blind user hears nothing after tapping "Connect". An added
     * network or a cancelled dialog stays silent, since Android's own dialog already
     * said it. Shared by both screens so their wording cannot drift apart.
     */
    fun wifiAddResultMessage(resources: Resources, resultCode: Int, data: Intent?): String? {
        val codes = data?.getIntegerArrayListExtra(Settings.EXTRA_WIFI_NETWORK_RESULT_LIST)
        return when (wifiAddOutcomeOf(resultCode, codes)) {
            WifiAddOutcome.ALREADY_SAVED -> resources.wordingText(OutcomeKeys.wifiAlreadySaved)
            WifiAddOutcome.FAILED -> resources.wordingText(OutcomeKeys.wifiAddFailed)
            WifiAddOutcome.ADDED, WifiAddOutcome.CANCELLED -> null
        }
    }

    /** Plain Wi-Fi settings: API 26-29, or a security type [canSuggestWifiNetwork] refuses (WEP, unknown). */
    fun wifiSettingsIntent(): Intent = Intent(Settings.ACTION_WIFI_SETTINGS)

    /** [Intent.ACTION_DIAL]: the dialer opens with [number] prefilled, this app never dials by itself. */
    fun dialIntent(number: String): Intent = Intent(Intent.ACTION_DIAL, "tel:$number".toUri())

    /**
     * Hands the passkey sign-in code [rawValue] to the system's own passkey screen (Google Play
     * services on most phones), which asks the person to confirm; null when [rawValue] is not
     * such a code. [Intent.CATEGORY_BROWSABLE] because a scanned code is as untrusted as a web page.
     */
    fun passkeySignInIntent(rawValue: String): Intent? =
        passkeySignInAddressOf(rawValue)?.let { Intent(Intent.ACTION_VIEW, it.toUri()).addCategory(Intent.CATEGORY_BROWSABLE) }

    /** `https://wa.me/<digits>`, or null when [phone] has too few digits to plausibly be a real number. */
    fun whatsAppIntent(phone: String): Intent? {
        val digits = whatsAppDigitsOf(phone) ?: return null
        return Intent(Intent.ACTION_VIEW, "https://wa.me/$digits".toUri())
    }

    /**
     * [whatsAppIntent] for the first of [contact]'s phones that actually has enough
     * digits to build one, or null when none does -- so a phone list starting with a
     * landline or a too-short number still finds a genuine mobile number further down
     * the list, rather than giving up after the first phone alone. Shared by both
     * screens so "Message on WhatsApp" is offered under the same rule everywhere.
     */
    fun whatsAppIntentFor(contact: ScannedContent.Contact): Intent? =
        contact.phones.firstNotNullOfOrNull(::whatsAppIntent)

    /**
     * [Intent.ACTION_INSERT] on the system contacts editor, prefilled from [contact].
     * Only the first three phones/emails have a direct extra to carry them
     * ([ContactsContract.Intents.Insert] itself offers no more); any beyond that are
     * left out rather than silently dropping the first ones. Websites and a simple
     * `YYYYMMDD`/ISO birthday go through [ContactsContract.Intents.Insert.DATA], the
     * editor's own way of carrying fields it has no dedicated extra for.
     */
    fun contactInsertIntent(contact: ScannedContent.Contact): Intent =
        Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            contact.name?.let { putExtra(ContactsContract.Intents.Insert.NAME, it) }
            contact.phones.getOrNull(0)?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
            contact.phones.getOrNull(1)?.let { putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, it) }
            contact.phones.getOrNull(2)?.let { putExtra(ContactsContract.Intents.Insert.TERTIARY_PHONE, it) }
            contact.emails.getOrNull(0)?.let { putExtra(ContactsContract.Intents.Insert.EMAIL, it) }
            contact.emails.getOrNull(1)?.let { putExtra(ContactsContract.Intents.Insert.SECONDARY_EMAIL, it) }
            contact.emails.getOrNull(2)?.let { putExtra(ContactsContract.Intents.Insert.TERTIARY_EMAIL, it) }
            contact.organization?.let { putExtra(ContactsContract.Intents.Insert.COMPANY, it) }
            contact.title?.let { putExtra(ContactsContract.Intents.Insert.JOB_TITLE, it) }
            contact.addresses.getOrNull(0)?.let { putExtra(ContactsContract.Intents.Insert.POSTAL, it) }
            contact.note?.let { putExtra(ContactsContract.Intents.Insert.NOTES, it) }
            val dataRows = contactDataRows(contact)
            if (dataRows.isNotEmpty()) putParcelableArrayListExtra(ContactsContract.Intents.Insert.DATA, dataRows)
        }

    private fun contactDataRows(contact: ScannedContent.Contact): ArrayList<ContentValues> {
        val rows = ArrayList<ContentValues>()
        contact.urls.forEach { url ->
            rows.add(
                ContentValues().apply {
                    put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                    put(ContactsContract.CommonDataKinds.Website.URL, url)
                },
            )
        }
        contact.birthday?.let { birthday ->
            isoBirthdayOf(birthday)?.let { isoDate ->
                rows.add(
                    ContentValues().apply {
                        put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                        put(ContactsContract.CommonDataKinds.Event.START_DATE, isoDate)
                        put(ContactsContract.CommonDataKinds.Event.TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY)
                    },
                )
            }
        }
        return rows
    }

    /** `YYYYMMDD` or `YYYY-MM-DD` (the two shapes [ScannedContent.Contact.birthday] ever carries,
     *  see `formatBirthday`) as `YYYY-MM-DD`, the form the contacts provider expects; anything
     *  else is left out rather than guessed at. */
    private val BIRTHDAY_VALUE = Regex("""^(\d{4})-?(\d{2})-?(\d{2})$""")

    private fun isoBirthdayOf(raw: String): String? {
        val match = BIRTHDAY_VALUE.find(raw.trim()) ?: return null
        val (year, month, day) = match.destructured
        return "$year-$month-$day"
    }

    /**
     * [Intent.ACTION_INSERT] on the system calendar editor, prefilled from [event].
     * [ScannedContent.EventTime.hour] null on [ScannedContent.CalendarEvent.start]
     * marks the event all-day; [epochMillisOf] supplies the begin/end extras in
     * milliseconds, already computed in the right zone (UTC for a UTC or all-day
     * time, the device zone otherwise -- see its own KDoc), and is left out entirely
     * for a start/end that does not form a real date or time.
     */
    fun calendarInsertIntent(event: ScannedContent.CalendarEvent): Intent =
        Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
            event.summary?.let { putExtra(CalendarContract.Events.TITLE, it) }
            event.location?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
            event.description?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
            val start = event.start
            if (start != null && start.hour == null) putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            event.start?.let { start -> epochMillisOf(start)?.let { putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it) } }
            event.end?.let { end -> epochMillisOf(end)?.let { putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it) } }
        }
}

/**
 * 1.5.2: the app that opens [url], resolved once per result. Kept with the result state; only
 * its [name] survives a rotation, [url] comes back from the restored content ([restoredLinkApp]).
 */
internal data class LinkApp(val url: String, val name: String, val packageName: String) {
    /** [name] when this is the app for [link]; a result's other links (a leaflet) are not named. */
    fun nameFor(link: String): String? = name.takeIf { link == url }

    /** The intent "Open" launches for [link]: this app when it is the one for [link], a Custom Tab otherwise. */
    fun openIntentFor(link: String): Intent =
        if (link == url) ContentActions.openLinkIntent(link, name, packageName) else ContentActions.openLinkIntent(link, null)
}

/**
 * The [LinkApp] of [content]'s own link after a rotation, from the saved [name] and [packageName];
 * null without either or without a link.
 */
internal fun restoredLinkApp(content: ScannedContent?, name: String?, packageName: String?): LinkApp? {
    val url = content?.let(ContentActions::linkOf)?.url ?: return null
    if (name == null || packageName == null) return null
    return LinkApp(url, name, packageName)
}
