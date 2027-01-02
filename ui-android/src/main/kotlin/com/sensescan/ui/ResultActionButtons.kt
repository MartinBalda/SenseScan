package com.sensescan.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.ResultActionKind
import com.sensescan.guidance.result.contentActionKindsFor
import com.sensescan.guidance.result.resultLinkOf
import kotlin.math.roundToInt

/**
 * The two levels a result button can have: one [PRIMARY]
 * action per result, large and filled, and every other action [SECONDARY], outlined. Both come
 * from the theme, so a result button looks like the home screen's.
 */
internal enum class ActionLevel(val styleRes: Int) {
    PRIMARY(R.style.Widget_SenseScan_Button_Primary),
    SECONDARY(R.style.Widget_SenseScan_Button_Secondary),
}

/**
 * Builds one full-width action button, not yet attached: [label], the [level]'s style, an optional
 * decorative [icon] (tinted by the style, never described) and the 48dp touch target and spacing
 * both result screens use. A button, not a link: each one acts inside the app (see the UI rules);
 * [newLinkButton] is for a control that opens a web page.
 */
internal fun Context.newActionButton(
    label: String,
    level: ActionLevel = ActionLevel.SECONDARY,
    @DrawableRes icon: Int = 0,
    onClick: () -> Unit,
): Button {
    val density = resources.displayMetrics.density
    val button = Button(this, null, 0, level.styleRes).apply {
        text = label
        minWidth = (MIN_TOUCH_TARGET_DP * density).roundToInt()
        minHeight = maxOf(minHeight, (MIN_TOUCH_TARGET_DP * density).roundToInt())
        if (icon != 0) setActionIcon(icon)
        setOnClickListener { onClick() }
    }
    button.layoutParams = actionLayoutParams(density)
    return button
}

/** Gives a button that already exists (one of the layout's static ones) the same decorative, label-coloured [icon] a built one gets. */
internal fun Button.setActionIcon(@DrawableRes icon: Int) {
    setCompoundDrawablesRelative(context.enabledLabelColouredIcon(icon, textColors), null, null, null)
}

/**
 * Keeps [card] shown exactly while it has something to hold: a non-empty [sentence] or at least one
 * child in [actions]. The two screens fill both from many places, so this watches them instead of
 * every place that does, and an empty card is never seen while scanning or before a choice.
 */
internal fun bindResultCard(card: View, sentence: TextView, actions: ViewGroup) {
    fun sync(removed: View? = null) {
        val hasAction = (0 until actions.childCount).any { index -> actions.getChildAt(index).let { it != null && it !== removed } }
        card.visibility = if (sentence.text.isNotEmpty() || hasAction) View.VISIBLE else View.GONE
    }
    sentence.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

        override fun afterTextChanged(s: Editable?) = sync()
    })
    actions.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
        override fun onChildViewAdded(parent: View?, child: View?) = sync()

        override fun onChildViewRemoved(parent: View?, child: View?) = sync(removed = child)
    })
    sync()
}

/**
 * The decorative [icon] painted in the label's enabled colour with a colour filter, which the
 * style's state-based drawableTint cannot override. On a Moto G9 Plus icons set on a
 * button built in code drew in the style's disabled colour (dark on the Primary fill, pale on
 * Secondary) while the label was right; Robolectric did not reproduce it. Result buttons are never
 * disabled, so the enabled colour is the only one they need.
 */
private fun Context.enabledLabelColouredIcon(@DrawableRes icon: Int, labelColours: ColorStateList): Drawable {
    val colour = labelColours.getColorForState(intArrayOf(android.R.attr.state_enabled), labelColours.defaultColor)
    val drawable = checkNotNull(AppCompatResources.getDrawable(this, icon)).mutate()
    drawable.colorFilter = PorterDuffColorFilter(colour, PorterDuff.Mode.SRC_IN)
    drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
    return drawable
}

/**
 * Adds one full-width action button labelled [label] to this vertical container. Shared by
 * [ScanActivity], [ImageScanActivity] and the personal-label buttons so the buttons of a result
 * (Copy, the content actions, and one per code when several were read) look and behave the same.
 */
internal fun LinearLayout.addActionButton(
    label: String,
    level: ActionLevel = ActionLevel.SECONDARY,
    @DrawableRes icon: Int = 0,
    onClick: () -> Unit,
): Button = context.newActionButton(label, level, icon, onClick).also { addView(it) }

/**
 * Like [addActionButton], but for a control whose purpose is to open a web page (the UI rule:
 * those are links, actions are buttons). It stays a real, focusable [Button] with the same
 * 48dp touch target, is underlined, and TalkBack announces it as "Link" ("Enlace" in Spanish)
 * instead of "Button". Returns the control so a caller or a test can reach it.
 */
internal fun LinearLayout.addLinkButton(label: String, onClick: () -> Unit): Button =
    context.newLinkButton(label, onClick).also { addView(it) }

/** A link button not yet attached, for callers that place it themselves. See [addLinkButton]. */
internal fun Context.newLinkButton(label: String, onClick: () -> Unit): Button {
    val density = resources.displayMetrics.density
    val button = Button(this, null, 0, R.style.Widget_SenseScan_Button_Link).apply {
        text = label
        minWidth = (MIN_TOUCH_TARGET_DP * density).roundToInt()
        minHeight = (MIN_TOUCH_TARGET_DP * density).roundToInt()
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setTextColor(ContextCompat.getColorStateList(context, R.color.sensescan_button_text_blue))
        paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
        setOnClickListener { onClick() }
    }
    button.layoutParams = actionLayoutParams(density)
    val role = getString(R.string.sensescan_pdf_link_role)
    ViewCompat.setAccessibilityDelegate(
        button,
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.roleDescription = role
            }
        }
    )
    return button
}

private fun actionLayoutParams(density: Float) = LinearLayout.LayoutParams(
    LinearLayout.LayoutParams.MATCH_PARENT,
    LinearLayout.LayoutParams.WRAP_CONTENT,
).apply { topMargin = (ACTION_SPACING_DP * density).roundToInt() }

/**
 * Replaces everything in this container by [views], in that order. The result's own static
 * views (Read details, the name buttons, Accept, Scan again) are passed back in too, so the
 * container is the one place that says what comes first; a view that sits elsewhere is moved.
 */
internal fun LinearLayout.placeInOrder(views: List<View>) {
    removeAllViews()
    views.forEach { view ->
        (view.parent as? ViewGroup)?.removeView(view)
        addView(view)
    }
}

/** One button of a result's content actions, before it is built. */
internal class ResultActionSpec(
    val kind: ResultActionKind,
    val label: String,
    val onClick: () -> Unit,
)

/** What a result screen does for each content action; the two screens differ only in these. */
internal class ContentActionHandlers(
    val openLink: (ScannedContent.WebLink) -> Unit,
    val connectWifi: (ScannedContent.Wifi) -> Unit,
    val showWifiPassword: (ScannedContent.Wifi, String) -> Unit,
    val showTwoFactorSecret: (ScannedContent.TwoFactorSetup, String) -> Unit,
    val perform: (Intent) -> Unit,
)

/** The icon each content action wears at [level]: 28dp on the Primary button, 22dp on a Secondary one. */
@DrawableRes
internal fun iconFor(kind: ResultActionKind, level: ActionLevel): Int {
    val primary = level == ActionLevel.PRIMARY
    return when (kind) {
        ResultActionKind.OPEN_LINK -> if (primary) R.drawable.sensescan_ic_open_in_28 else R.drawable.sensescan_ic_open_in_22
        ResultActionKind.CONNECT_WIFI -> if (primary) R.drawable.sensescan_ic_wifi_28 else R.drawable.sensescan_ic_wifi_22
        ResultActionKind.SHOW_WIFI_PASSWORD, ResultActionKind.SHOW_TWO_FACTOR_SECRET -> R.drawable.sensescan_ic_eye_22
        ResultActionKind.ADD_CONTACT -> if (primary) R.drawable.sensescan_ic_user_plus_28 else R.drawable.sensescan_ic_user_plus_22
        ResultActionKind.MESSAGE_WHATSAPP -> R.drawable.sensescan_ic_message_22
        ResultActionKind.ADD_CALENDAR -> if (primary) R.drawable.sensescan_ic_calendar_28 else R.drawable.sensescan_ic_calendar_22
        ResultActionKind.CALL -> if (primary) R.drawable.sensescan_ic_phone_28 else R.drawable.sensescan_ic_phone_22
        ResultActionKind.SIGN_IN_WITH_PASSKEY -> if (primary) R.drawable.sensescan_ic_key_28 else R.drawable.sensescan_ic_key_22
    }
}

/**
 * The buttons [content] gets, in the order of [contentActionKindsFor]. The one place that maps a
 * kind to its label and effect, so the two result screens cannot drift. [opensIn] names the app a
 * link opens in, or null for a browser; [rawValue] is read only for a Wi-Fi password, a two-step
 * verification secret key or a passkey sign-in code, when its button is tapped.
 */
internal fun Context.contentActionSpecs(
    content: ScannedContent,
    rawValue: String,
    opensIn: (ScannedContent.WebLink) -> String?,
    handlers: ContentActionHandlers,
): List<ResultActionSpec> {
    val whatsApp = (content as? ScannedContent.Contact)?.let(ContentActions::whatsAppIntentFor)
    val link = resultLinkOf(content)
    val kinds = contentActionKindsFor(
        content,
        wifiPasswordAvailable = wifiPasswordToShow(content, rawValue) != null,
        whatsAppAvailable = whatsApp != null,
        twoFactorSecretAvailable = twoFactorSecretToShow(content, rawValue) != null,
    )
    return kinds.map { kind ->
        when (kind) {
            ResultActionKind.OPEN_LINK -> {
                val webLink = checkNotNull(link)
                ResultActionSpec(kind, ContentActions.openLinkLabel(resources, opensIn(webLink))) { handlers.openLink(webLink) }
            }

            ResultActionKind.CONNECT_WIFI -> ResultActionSpec(kind, getString(R.string.sensescan_action_connect_wifi)) {
                handlers.connectWifi(content as ScannedContent.Wifi)
            }

            ResultActionKind.SHOW_WIFI_PASSWORD -> ResultActionSpec(kind, getString(R.string.sensescan_action_show_wifi_password)) {
                // Read only now, at the tap: the password is never kept.
                wifiPasswordToShow(content, rawValue)?.let { handlers.showWifiPassword(content as ScannedContent.Wifi, it) }
            }

            ResultActionKind.SHOW_TWO_FACTOR_SECRET -> ResultActionSpec(kind, getString(R.string.sensescan_action_show_two_factor_secret)) {
                // Read only now, at the tap: the secret key is never kept.
                twoFactorSecretToShow(content, rawValue)?.let { handlers.showTwoFactorSecret(content as ScannedContent.TwoFactorSetup, it) }
            }

            ResultActionKind.ADD_CONTACT -> ResultActionSpec(kind, getString(R.string.sensescan_action_add_contact)) {
                handlers.perform(ContentActions.contactInsertIntent(content as ScannedContent.Contact))
            }

            ResultActionKind.MESSAGE_WHATSAPP -> ResultActionSpec(kind, getString(R.string.sensescan_action_message_whatsapp)) {
                handlers.perform(checkNotNull(whatsApp))
            }

            ResultActionKind.ADD_CALENDAR -> ResultActionSpec(kind, getString(R.string.sensescan_action_add_calendar)) {
                handlers.perform(ContentActions.calendarInsertIntent(content as ScannedContent.CalendarEvent))
            }

            ResultActionKind.CALL -> ResultActionSpec(kind, getString(R.string.sensescan_action_call)) {
                handlers.perform(ContentActions.dialIntent((content as ScannedContent.Phone).number))
            }

            ResultActionKind.SIGN_IN_WITH_PASSKEY -> ResultActionSpec(kind, getString(R.string.sensescan_action_sign_in_with_passkey)) {
                // Handed over only now, at the tap.
                ContentActions.passkeySignInIntent(rawValue)?.let(handlers.perform)
            }
        }
    }
}

/** Builds [specs] as buttons: the first Primary when [firstIsPrimary], every other Secondary. */
internal fun Context.buildContentButtons(specs: List<ResultActionSpec>, firstIsPrimary: Boolean): List<Button> =
    specs.mapIndexed { index, spec ->
        val level = if (index == 0 && firstIsPrimary) ActionLevel.PRIMARY else ActionLevel.SECONDARY
        newActionButton(spec.label, level, iconFor(spec.kind, level), spec.onClick)
    }

private const val MIN_TOUCH_TARGET_DP = 48
private const val ACTION_SPACING_DP = 8
